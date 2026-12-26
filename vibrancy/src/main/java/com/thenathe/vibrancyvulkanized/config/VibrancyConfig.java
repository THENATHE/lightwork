package com.thenathe.vibrancyvulkanized.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.litelights.api.LightSettings;
import com.thenathe.litelights.api.LightSettings.Part;
import com.thenathe.litelights.api.LightSettings.PartState;
import com.thenathe.litelights.api.LiteLightsApi;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.vibrancyvulkanized.ambient.TerrainShader;
import com.thenathe.vibrancyvulkanized.compat.SodiumGate;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLights;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.typho.vibrancy.Vibrancy;

/** Follows the settings, and opens their page with the key that Vibrancy had for its own screen. */
public final class VibrancyConfig {
    private static final SettingsStore store = new SettingsStore(LiteLightsApi.light(), VibrancyOptions.ALL);

    private static final KeyMapping openScreen = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.vibrancy.config",
            InputConstants.KEY_F7,
            // not Vibrancy.id, as that class needs Sodium
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Vibrancy.MOD_ID, "keys"))
    ));

    private VibrancyConfig() {
    }

    public static SettingsStore getStore() {
        return store;
    }

    public static void init() {
        store.follow();

        // core knows by itself when Sodium is missing
        if (SodiumGate.getState() == SodiumGate.State.OTHER_SODIUM) {
            LiteLightsApi.light().cannotRun("config.vibrancy.unavailable.other_sodium");
        }

        // there is no graphics device before this, which all of these ask about
        ClientLifecycleEvents.CLIENT_STARTED.register(minecraft -> {
            if (SodiumGate.isOpen() && !VulkanOnly.switchedOff()) {
                reportStates(LiteLightsApi.light());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (openScreen.consumeClick()) {
                minecraft.gui.setScreen(LiteLightsApi.light().screen(null));
            }
        });
    }

    /** Only where the renderer runs, as what is asked here names Sodium's classes. */
    private static void reportStates(LightSettings settings) {
        settings.report(Part.RAY_TRACING, HardwareRayTracing::forShadows);
        settings.report(Part.RAY_TRACED_SUN, HardwareRayTracing::forSun);
        settings.report(Part.RAY_TRACED_MOBS, HardwareRayTracing::forMobs);
        settings.report(Part.RAY_TRACED_BOUNCED_LIGHT, HardwareRayTracing::forBouncedLight);
        settings.report(Part.BOUNCED_LIGHT, VibrancyConfig::terrainShaderState);
        settings.report(Part.SMOOTH_LIGHT, VibrancyConfig::terrainShaderState);
        settings.report(Part.HELD_LIGHTS, VibrancyConfig::heldLightsState);
        settings.report(Part.SHINE, SurfaceShading::shineState);
        settings.report(Part.RELIEF, SurfaceShading::reliefState);
        settings.report(Part.RELIEF_EDGES, SurfaceShading::edgesState);
    }

    private static PartState heldLightsState() {
        return DynamicLights.isHeldBack() ? new PartState.NotWorking("litelights.held_lights.waiting") : PartState.READY;
    }

    private static PartState terrainShaderState() {
        Component reason = TerrainShader.unavailableReason();
        return reason == null ? PartState.READY : new PartState.Unavailable(reason.getString());
    }
}
