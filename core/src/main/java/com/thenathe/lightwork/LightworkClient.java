package com.thenathe.lightwork;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.thenathe.lightwork.engine.EngineClient;
import com.thenathe.lightwork.engine.client.WorldOpening;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.api.ModuleEvents;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.config.Feature;
import com.thenathe.lightwork.config.FormerOptions;
import com.thenathe.lightwork.config.EngineSettings;
import com.thenathe.lightwork.config.LightworkConfig;
import com.thenathe.lightwork.config.MatchingMods;
import com.thenathe.lightwork.gui.SettingsClient;
import com.thenathe.lightwork.gui.VulkanOnlyNotice;
import com.thenathe.lightwork.gui.debug.EffectsDebugEntry;
import com.thenathe.lightwork.overlays.OverlaysModule;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.RenderSettingsFeed;
import com.thenathe.lightwork.render.feature.clouds.LayeredClouds;
import com.thenathe.lightwork.render.feature.clouds.SharedCloudChoice;
import com.thenathe.lightwork.render.api.RenderEvents;
import com.thenathe.lightwork.render.feature.lightning.CloudLightning;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.particles.ParticleSystem;
import com.thenathe.lightwork.render.feature.climate.LocalClimate;
import com.thenathe.lightwork.render.feature.shapes.LayerShapes;
import com.thenathe.lightwork.render.feature.shapes.MaceModel;
import com.thenathe.lightwork.render.feature.shapes.ThickBlocks;
import com.thenathe.lightwork.render.feature.skyfog.LightworkClouds;
import com.thenathe.lightwork.render.feature.skyfog.SkyFogFeature;
import com.thenathe.lightwork.render.feature.vegetation.VegetationModule;
import com.thenathe.lightwork.render.feature.upscale.Upscaler;
import com.thenathe.lightwork.render.feature.upscale.WorldScale;
import com.thenathe.lightwork.render.feature.water.WaterRenderer;
import com.thenathe.lightwork.render.feature.weather.GlassWeather;
import com.thenathe.lightwork.render.feature.weather.Puddles;
import com.thenathe.lightwork.render.feature.weather.SnowyLeaves;
import com.thenathe.lightwork.render.feature.weather.snow.VisualSnow;
import com.thenathe.lightwork.render.frame.DimensionGate;
import com.thenathe.lightwork.render.frame.FrameClock;
import com.thenathe.lightwork.render.gridrays.BlockGrid;
import com.thenathe.lightwork.render.hdr.HdrOutput;
import com.thenathe.lightwork.render.pipeline.ReloadDefines;
import com.thenathe.lightwork.render.modules.ModuleHost;
import com.thenathe.lightwork.render.post.PostPassChain;
import com.thenathe.lightwork.render.post.PostTexture;
import com.thenathe.lightwork.render.pipeline.EarlyPipelines;
import com.thenathe.lightwork.render.pipeline.LandShading;
import com.thenathe.lightwork.render.pipeline.MenuReload;
import com.thenathe.lightwork.render.pipeline.ShaderLoopCaps;
import com.thenathe.lightwork.render.pipeline.TerrainParts;
import com.thenathe.lightwork.render.startup.StartupTrace;
import com.thenathe.lightwork.render.startup.WorldEntryLog;
import com.thenathe.lightwork.render.timing.AbTiming;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class LightworkClient implements ClientModInitializer {
    public static final String MOD_ID = LightworkMod.MOD_ID;
    public static final String NAMESPACE = LightworkMod.NAMESPACE;
    public static final Logger LOG = LightworkMod.LOG;

    private static boolean wasInWorld;
    private static @Nullable ClientLevel lastLevel;

    /** An id in Lightwork's namespace. */
    public static Identifier id(String path) {
        return LightworkMod.id(path);
    }

    @Override
    public void onInitializeClient() {
        LOG.info("Starting");
        // the game reads its options and its debug profile after this
        FormerOptions.rename(FabricLoader.getInstance().getGameDir());
        ModuleHost.installApi();
        // Frames of a world do this too, but what is worked out for a world before its first frame needs
        // the saved settings as well, or it is worked out again for them.
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (!VulkanOnly.switchedOff()) {
                RenderSettingsFeed.refresh();
            }
        });
        // The order the streams' own entrypoints used to run in, so listeners keep their order.
        LightworkRenderer.get().registerEvents();
        LocalClimate.register();
        OverlaysModule.initialize();
        ParticleSystem.get().register();
        VegetationModule.initialize();
        SettingsClient.initialize();
        EffectsDebugEntry.register();
        MatchingMods.findInstalled();
        EngineSettings.connect();
        ShaderLoopCaps.register();
        TerrainParts.register();
        MenuReload.registerEvents();
        EarlyPipelines.register();
        WorldOpening.expect("even frames", WorldEntryLog::isRunningEvenly);
        PostPassChain.install();
        LightPost.get().register();
        Upscaler.get().register();
        HdrOutput.register();
        BlockGrid.register();
        WorldOpening.expect("shadows", () -> LightworkRenderer.get().isGridReady());
        ReloadDefines.register(id("grid_rays.glsl"), "LIGHTWORK_GRID_RAYS", BlockGrid::isAvailable);
        LandShading.register();
        WaterRenderer.get().register();
        GlassWeather.get().register();
        Puddles.get().register();
        SnowyLeaves.get().register();
        ThickBlocks.register();
        VisualSnow.register();
        LayerShapes.register();
        MaceModel.register();
        SkyFogFeature.register();
        // After sky-fog: the in-cloud fog joins the storm fog sky-fog has just worked out.
        LayeredClouds.register();
        // Joining a world and changing dimension both bring a new level object. Checked at the start
        // of the tick and before each frame (a frame can come first), so a module hears of the new
        // level before it draws.
        ClientTickEvents.START_CLIENT_TICK.register(client -> noticeLevel(client.level));
        RenderEvents.FRAME_UPDATE.register((frame, settings) -> noticeLevel(Minecraft.getInstance().level));
        // The modules' frame update goes last among the streams', where far terrain's always was;
        // the modules themselves start once the graphics backend is known (deviceCreated).
        ModuleHost.placeFrameUpdate();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (!VulkanOnly.switchedOff() && !CoarseShading.isAvailable()) {
                LOG.info("Torch light stays at full resolution: {}", CoarseShading.unavailableReason());
                Feature.of("torch_light_resolution").markUnavailable("lightwork.unavailable.needs_coarse_shading");
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> StartupTrace.stopWatching());
        // A developer's A/B timing run puts its option back, so nothing saved later keeps side B.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> AbTiming.stop());
        // Not Fabric's DISCONNECT event: leaving a singleplayer world fires it on the network thread,
        // and a task handed to the render thread from there is dropped by Minecraft.disconnect.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }
            boolean inWorld = client.level != null;
            if (wasInWorld && !inWorld) {
                onWorldLeft();
            }
            wasInWorld = inWorld;
        });
    }

    /**
     * The game's graphics device was just created (RenderSystem.initRenderer), before the window and
     * the first resource load: decides whether Lightwork runs this session. On Vulkan it starts what
     * waited for that answer; on any other backend Lightwork stays switched off (VulkanOnly).
     */
    public static void deviceCreated(GpuDevice device) {
        String backend = device.getDeviceInfo().backendName();
        boolean runs = VulkanOnly.decide(backend);
        LightworkConfig.deviceCreated(device.getDeviceInfo());
        if (!runs) {
            VulkanOnlyNotice.logSwitchedOff(backend);
            return;
        }
        // Almanac draws the clouds itself unless a mod above it in Layered Clouds' registry has
        // claimed them, so Lightwork only claims them where it draws: above Almanac's own choice.
        SharedCloudChoice.register();
        // Far terrain keeps its stores and threads to itself until it starts, so it starts only here.
        ModuleHost.startModules();
    }

    /**
     * The game is about to close its graphics device (RenderSystem.shutdownRenderer): lets go of everything
     * Lightwork still has on it, which must be gone before the device. Closing the game from inside a world
     * comes here without a client tick after it, so the world is left here first.
     */
    public static void deviceClosing() {
        if (wasInWorld) {
            wasInWorld = false;
            onWorldLeft();
        }
        try {
            ModuleEvents.DEVICE_CLOSING.invoker().onDeviceClosing();
        } catch (RuntimeException failure) {
            LOG.error("A module couldn't let go of everything on the graphics device", failure);
        }
        try {
            LayeredClouds.get().deviceClosing();
            LightworkClouds.get().releaseBuffers();
            ParticleSystem.get().closeDeviceResources();
            LightPost.get().closeDeviceResources();
            WaterRenderer.get().closeDeviceResources();
            WorldScale.get().release();
            PostTexture.closeAll();
            HdrOutput.deviceClosing();
            LightworkRenderer.get().closeDeviceResources();
            EngineClient.deviceClosing();
        } catch (RuntimeException failure) {
            LOG.error("Couldn't let go of everything on the graphics device", failure);
        }
    }

    private static void noticeLevel(@Nullable ClientLevel level) {
        if (VulkanOnly.switchedOff() || level == lastLevel) {
            return;
        }
        lastLevel = level;
        if (level != null) {
            try {
                ModuleEvents.LEVEL_CHANGED.invoker().onLevelChanged(level);
            } catch (RuntimeException failure) {
                LOG.error("A module couldn't follow the change of level", failure);
            }
        }
    }

    /** Lets go of the world the player left, and of the GPU memory that only mattered there. */
    private static void onWorldLeft() {
        StartupTrace.stopWatching();
        EarlyPipelines.onWorldLeft();
        try {
            DimensionGate.onWorldLeft();
            FrameClock.onWorldLeft();
            SkyFogFeature.get().onWorldLeft();
            LightworkClouds.get().releaseBuffers();
            CloudLightning.get().onWorldLeft();
            WaterRenderer.get().onWorldLeft();
            GlassWeather.get().onWorldLeft();
            Puddles.get().onWorldLeft();
            SnowyLeaves.get().onWorldLeft();
            VisualSnow.onWorldLeft();
            LightPost.get().onWorldLeft();
            Upscaler.get().onWorldLeft();
            ModuleEvents.WORLD_LEFT.invoker().onWorldLeft();
            ParticleSystem.get().onWorldLeft();
            LightworkRenderer.get().onWorldLeft();
        } catch (RuntimeException failure) {
            LOG.error("Couldn't release the world that was left", failure);
        }
    }
}
