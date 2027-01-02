package com.thenathe.lightwork.render.modules;

import com.google.common.base.Suppliers;
import com.thenathe.lightwork.api.CoreServices;
import com.thenathe.lightwork.api.LightworkApi;
import com.thenathe.lightwork.api.LightworkModule;
import com.thenathe.lightwork.api.ModuleEvents;
import com.thenathe.lightwork.config.LightingSwitches;
import com.thenathe.lightwork.render.api.RenderEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Core's side of the internal API (docs/ARCHITECTURE.md, "Modules"): installs core's services for
 * the modules, then starts every module listed under {@code lightwork:module} in fabric.mod.json.
 */
public final class ModuleHost {
    private static final CoreFrameAccess FRAME = new CoreFrameAccess();
    private static final CoreSettingsAccess SETTINGS = new CoreSettingsAccess();

    private ModuleHost() {
    }

    /** First thing as the client starts, so the API is there before anything could ask for it. */
    public static void installApi() {
        LightworkApi.install(new CoreServices(FRAME, SETTINGS, new CoreFeatureStates(), new CoreRenderPasses(), new CoreClimateAccess(),
            new CoreModuleSettings(), new CoreWorldAccess(), new CoreNearTerrain(),
            Suppliers.memoize(LightingSwitches::new)));
    }

    /**
     * Places the modules' frame update among core's streams. Called where far terrain used to
     * register itself, so it runs where far terrain's always did: after every core stream's, before
     * the per-dimension switches clear their bits. Modules that start later still update there.
     */
    public static void placeFrameUpdate() {
        RenderEvents.FRAME_UPDATE.register((frame, settings) ->
            ModuleEvents.FRAME_UPDATE.invoker().onFrameUpdate(FRAME, SETTINGS.farTerrain(settings)));
    }

    /**
     * Starts the modules, once the game's graphics device exists and only on the backend Lightwork
     * draws on (LightworkClient.deviceCreated): before the first resource load and the first frame.
     */
    public static void startModules() {
        for (LightworkModule module : FabricLoader.getInstance().getEntrypoints(LightworkModule.ENTRYPOINT, LightworkModule.class)) {
            module.initialize();
        }
    }
}
