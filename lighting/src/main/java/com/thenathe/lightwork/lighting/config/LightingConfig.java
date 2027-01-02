package com.thenathe.lightwork.lighting.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.lightwork.api.LightSettings;
import com.thenathe.lightwork.api.LightSettings.Part;
import com.thenathe.lightwork.api.LightSettings.PartState;
import com.thenathe.lightwork.api.LightworkApi;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.ambient.TerrainShader;
import com.thenathe.lightwork.lighting.compat.SodiumGate;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Follows the settings, and opens their page with the key that the lighting module had for its own screen. */
public final class LightingConfig {
    private static final SettingsStore store = new SettingsStore(LightworkApi.light(), LightingOptions.ALL);

    private static final KeyMapping openScreen = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.lightwork.config",
            InputConstants.KEY_F7,
            // not Lighting.id, as that class needs Sodium
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Lighting.MOD_ID, "keys"))
    ));

    private LightingConfig() {
    }

    public static SettingsStore getStore() {
        return store;
    }

    public static void init() {
        store.follow();

        // core knows by itself when Sodium is missing
        if (SodiumGate.getState() == SodiumGate.State.OTHER_SODIUM) {
            LightworkApi.light().cannotRun("lightwork.lighting.unavailable.other_sodium");
        }

        // there is no graphics device before this, which all of these ask about
        ClientLifecycleEvents.CLIENT_STARTED.register(minecraft -> {
            if (SodiumGate.isOpen() && !VulkanOnly.switchedOff()) {
                reportStates(LightworkApi.light());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (openScreen.consumeClick()) {
                minecraft.gui.setScreen(LightworkApi.light().screen(null));
            }
        });
    }

    /** Only where the renderer runs, as what is asked here names Sodium's classes. */
    private static void reportStates(LightSettings settings) {
        settings.report(Part.RAY_TRACING, HardwareRayTracing::forShadows);
        settings.report(Part.RAY_TRACED_SUN, HardwareRayTracing::forSun);
        settings.report(Part.RAY_TRACED_MOBS, HardwareRayTracing::forMobs);
        settings.report(Part.RAY_TRACED_BOUNCED_LIGHT, HardwareRayTracing::forBouncedLight);
        settings.report(Part.BOUNCED_LIGHT, LightingConfig::terrainShaderState);
        settings.report(Part.SMOOTH_LIGHT, LightingConfig::terrainShaderState);
        settings.report(Part.HELD_LIGHTS, LightingConfig::heldLightsState);
        settings.report(Part.SHINE, SurfaceShading::shineState);
        settings.report(Part.RELIEF, SurfaceShading::reliefState);
        settings.report(Part.RELIEF_EDGES, SurfaceShading::edgesState);
    }

    private static PartState heldLightsState() {
        return DynamicLights.isHeldBack() ? new PartState.NotWorking("lightwork.held_lights.waiting") : PartState.READY;
    }

    private static PartState terrainShaderState() {
        Component reason = TerrainShader.unavailableReason();
        return reason == null ? PartState.READY : new PartState.Unavailable(reason.getString());
    }
}
