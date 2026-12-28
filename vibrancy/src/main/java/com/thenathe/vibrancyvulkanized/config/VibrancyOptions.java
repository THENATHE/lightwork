package com.thenathe.vibrancyvulkanized.config;

import static com.thenathe.vibrancyvulkanized.config.SettingCategory.BLOCK_LIGHTS;
import static com.thenathe.vibrancyvulkanized.config.SettingCategory.ENTITY_SHADOWS;
import static com.thenathe.vibrancyvulkanized.config.SettingCategory.GENERAL;
import static com.thenathe.vibrancyvulkanized.config.SettingCategory.RAY_TRACING;
import static com.thenathe.vibrancyvulkanized.config.SettingCategory.SKY_LIGHTS;

import com.google.gson.JsonPrimitive;
import com.thenathe.vibrancyvulkanized.EntityShadowMethod;
import com.thenathe.vibrancyvulkanized.GlobalIllumination;
import com.thenathe.vibrancyvulkanized.SurfaceDepth;
import com.thenathe.vibrancyvulkanized.SurfaceKind;
import com.thenathe.vibrancyvulkanized.VanillaLightMode;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.resources.ShadowGroup;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Every setting of this renderer. A new one needs a field in {@link VibrancySettings}, an entry here, and a row with its texts
 * in core's list of settings (docs/SETTINGS-API.md).
 */
public final class VibrancyOptions {
    private static final List<Setting<?>> SINGLE = List.of(
            new BooleanSetting("general.modEnabled", GENERAL,
                    () -> VibrancySettings.enabled, value -> VibrancySettings.enabled = value),
            new BooleanSetting("general.translucentLight", GENERAL,
                    () -> VibrancySettings.translucentLightEnabled, value -> VibrancySettings.translucentLightEnabled = value),
            new FactorSetting("general.flickerStrength", GENERAL, 0f, 2f,
                    () -> VibrancySettings.flickerStrength, value -> VibrancySettings.flickerStrength = value),

            ChoiceSetting.ofEnum("appearance.vanillaLight", GENERAL, VanillaLightMode.class,
                    () -> VibrancySettings.vanillaLight, value -> VibrancySettings.vanillaLight = value),
            new BooleanSetting("appearance.removeFaceShading", GENERAL,
                    () -> VibrancySettings.removeFaceShading, value -> VibrancySettings.removeFaceShading = value),
            new BooleanSetting("appearance.hideEndFlash", GENERAL,
                    () -> VibrancySettings.hideEndFlash, value -> VibrancySettings.hideEndFlash = value),

            ChoiceSetting.ofEnum("globalIllumination.mode", GENERAL, GlobalIllumination.class,
                    () -> VibrancySettings.globalIllumination, value -> VibrancySettings.globalIllumination = value),
            new FactorSetting("globalIllumination.strength", GENERAL, 0.25f, 2f,
                    () -> VibrancySettings.globalIlluminationStrength, value -> VibrancySettings.globalIlluminationStrength = value),

            new FactorSetting("lighting.bounce_rays", GENERAL, 0.25f, 4f, 0.25f,
                    () -> VibrancySettings.bounceRays, value -> VibrancySettings.bounceRays = value),
            new ChoiceSetting<>("lighting.bounces", GENERAL, List.of(VibrancySettings.AUTOMATIC, 1, 2, 3, 4, 5, 6),
                    JsonPrimitive::new,
                    () -> VibrancySettings.bounces, value -> VibrancySettings.bounces = value),

            new BooleanSetting("fauxPbr.enabled", GENERAL,
                    () -> VibrancySettings.fauxPbrEnabled, value -> VibrancySettings.fauxPbrEnabled = value),
            new FactorSetting("fauxPbr.strength", GENERAL, 0f, 2f,
                    () -> VibrancySettings.fauxPbrStrength, value -> VibrancySettings.fauxPbrStrength = value),
            new BooleanSetting("rakingLight.enabled", GENERAL,
                    () -> VibrancySettings.rakingLightEnabled, value -> VibrancySettings.rakingLightEnabled = value),
            new FactorSetting("rakingLight.strength", GENERAL, 0f, 2f,
                    () -> VibrancySettings.rakingLightStrength, value -> VibrancySettings.rakingLightStrength = value),
            new FactorSetting("rakingLight.softness", GENERAL, 0f, 1f, 0.1f,
                    () -> VibrancySettings.rakingLightSoftness, value -> VibrancySettings.rakingLightSoftness = value),
            ChoiceSetting.ofEnum("surfaceDepth.mode", GENERAL, SurfaceDepth.class,
                    () -> VibrancySettings.surfaceDepth, value -> VibrancySettings.surfaceDepth = value),
            new FactorSetting("surfaceDepth.strength", GENERAL, 0f, 2f,
                    () -> VibrancySettings.surfaceDepthStrength, value -> VibrancySettings.surfaceDepthStrength = value),
            new IntSetting("surfaceDepth.distance", GENERAL, 8, 48, 2,
                    () -> VibrancySettings.surfaceDepthDistance, value -> VibrancySettings.surfaceDepthDistance = value),
            new BooleanSetting("surfaceDepth.shadows", GENERAL,
                    () -> VibrancySettings.surfaceDepthShadows, value -> VibrancySettings.surfaceDepthShadows = value),
            new BooleanSetting("surfaces.relief_edges", GENERAL,
                    () -> VibrancySettings.surfaceDepthEdges, value -> VibrancySettings.surfaceDepthEdges = value),

            new BooleanSetting("blockLights.raytraced.enabled", BLOCK_LIGHTS,
                    () -> VibrancySettings.raytracedLightsEnabled, value -> VibrancySettings.raytracedLightsEnabled = value),
            new FactorSetting("blockLights.raytraced.brightness", BLOCK_LIGHTS, 0.1f, 2f,
                    () -> VibrancySettings.raytracedLightBrightness, value -> VibrancySettings.raytracedLightBrightness = value),
            new IntSetting("blockLights.raytraced.maxRendered", BLOCK_LIGHTS, 25, 1000, 25,
                    () -> VibrancySettings.maxRaytracedLights, value -> VibrancySettings.maxRaytracedLights = value)
                    .withLowEndDefault(200),
            new IntSetting("blockLights.raytraced.updatesPerFrame", BLOCK_LIGHTS, 1, 32, 1,
                    () -> VibrancySettings.shadowMapUpdatesPerFrame, value -> VibrancySettings.shadowMapUpdatesPerFrame = value)
                    .withLowEndDefault(4),
            new IntSetting("blockLights.raytraced.animatedUpdatesPerFrame", BLOCK_LIGHTS, 0, 32, 1,
                    () -> VibrancySettings.animatedShadowMapUpdatesPerFrame, value -> VibrancySettings.animatedShadowMapUpdatesPerFrame = value)
                    .withLowEndDefault(2),
            new BooleanSetting("lights.dynamic_shadows", BLOCK_LIGHTS,
                    () -> VibrancySettings.dynamicLightShadows, value -> VibrancySettings.dynamicLightShadows = value),
            new BooleanSetting("lights.hide_own_shadow", BLOCK_LIGHTS,
                    () -> VibrancySettings.hideOwnShadow, value -> VibrancySettings.hideOwnShadow = value),
            new BooleanSetting("lights.draw_held", BLOCK_LIGHTS,
                    () -> VibrancySettings.drawHeldLights, value -> VibrancySettings.drawHeldLights = value),
            new BooleanSetting("blockLights.subtle.enabled", BLOCK_LIGHTS,
                    () -> VibrancySettings.subtleLightsEnabled, value -> VibrancySettings.subtleLightsEnabled = value),
            new FactorSetting("blockLights.subtle.brightness", BLOCK_LIGHTS, 0.1f, 2f,
                    () -> VibrancySettings.subtleLightBrightness, value -> VibrancySettings.subtleLightBrightness = value),
            new BooleanSetting("specularReflections.enabled", BLOCK_LIGHTS,
                    () -> VibrancySettings.specularEnabled, value -> VibrancySettings.specularEnabled = value),
            new FactorSetting("specularReflections.strength", BLOCK_LIGHTS, 0f, 2f,
                    () -> VibrancySettings.specularStrength, value -> VibrancySettings.specularStrength = value),
            new FactorSetting("specularReflections.exponent", BLOCK_LIGHTS, 0.25f, 4f, 0.25f,
                    () -> VibrancySettings.specularExponent, value -> VibrancySettings.specularExponent = value),

            new BooleanSetting("skyLights.enabled", SKY_LIGHTS,
                    () -> VibrancySettings.skyLightEnabled, value -> VibrancySettings.skyLightEnabled = value),
            new FactorSetting("skyLights.brightness", SKY_LIGHTS, 0f, 2f,
                    () -> VibrancySettings.skyLightBrightness, value -> VibrancySettings.skyLightBrightness = value),
            new IntSetting("skyLights.resolution", SKY_LIGHTS, 512, 16384, 512,
                    () -> VibrancySettings.skyLightResolution, value -> VibrancySettings.skyLightResolution = value)
                    .withLowEndDefault(2048),
            new BooleanSetting("skyLights.translucentEnabled", SKY_LIGHTS,
                    () -> VibrancySettings.skyLightTranslucentEnabled, value -> VibrancySettings.skyLightTranslucentEnabled = value),
            new BooleanSetting("skyLights.onEntities", SKY_LIGHTS,
                    () -> VibrancySettings.skyLightOnEntities, value -> VibrancySettings.skyLightOnEntities = value),
            new IntSetting("skyLights.entityShadowDistance", SKY_LIGHTS, 8, 192, 8,
                    () -> VibrancySettings.skyLightEntityShadowDistance, value -> VibrancySettings.skyLightEntityShadowDistance = value)
                    .withLowEndDefault(32),

            new BooleanSetting("entityShadows.enabled", ENTITY_SHADOWS,
                    () -> VibrancySettings.entityShadowsEnabled, value -> VibrancySettings.entityShadowsEnabled = value),
            new BooleanSetting("entityShadows.blockEntityShadows", ENTITY_SHADOWS,
                    () -> VibrancySettings.blockEntityShadowsEnabled, value -> VibrancySettings.blockEntityShadowsEnabled = value)
                    .withLowEndDefault(false),
            new BooleanSetting("entityShadows.hideVanillaShadows", ENTITY_SHADOWS,
                    () -> VibrancySettings.hideVanillaEntityShadows, value -> VibrancySettings.hideVanillaEntityShadows = value),
            new IntSetting("entityShadows.distance", ENTITY_SHADOWS, 8, 128, 8,
                    () -> VibrancySettings.entityShadowDistance, value -> VibrancySettings.entityShadowDistance = value)
                    .withLowEndDefault(24),
            new IntSetting("entityShadows.maxLights", ENTITY_SHADOWS, 1, 100, 1,
                    () -> VibrancySettings.maxEntityShadowLights, value -> VibrancySettings.maxEntityShadowLights = value)
                    .withLowEndDefault(8),

            new BooleanSetting("rayTracing.enabled", RAY_TRACING,
                    () -> VibrancySettings.hardwareRayTracing, value -> VibrancySettings.hardwareRayTracing = value),
            new IntSetting("rayTracing.maxLights", RAY_TRACING, 8, 400, 8,
                    () -> VibrancySettings.maxRayTracedLights, value -> VibrancySettings.maxRayTracedLights = value)
                    .withLowEndDefault(8),
            new IntSetting("rayTracing.distance", RAY_TRACING, 8, 256, 8,
                    () -> VibrancySettings.rayTracedLightDistance, value -> VibrancySettings.rayTracedLightDistance = value)
                    .withLowEndDefault(24),
            new BooleanSetting("rayTracing.onlyShadowEdges", RAY_TRACING,
                    () -> VibrancySettings.raysOnlyAtShadowEdges, value -> VibrancySettings.raysOnlyAtShadowEdges = value),
            new BooleanSetting("shadows.sun_rays_at_edges", RAY_TRACING,
                    () -> VibrancySettings.sunRaysOnlyAtShadowEdges, value -> VibrancySettings.sunRaysOnlyAtShadowEdges = value),
            new BooleanSetting("shadows.sun_traced_everywhere", RAY_TRACING,
                    () -> VibrancySettings.sunTracedEverywhere, value -> VibrancySettings.sunTracedEverywhere = value),
            new BooleanSetting("shadows.grid_only", RAY_TRACING,
                    () -> VibrancySettings.gridRaysOnly, value -> VibrancySettings.gridRaysOnly = value),
            ChoiceSetting.ofEnum("rayTracing.entityShadowMethod", RAY_TRACING, EntityShadowMethod.class,
                    () -> VibrancySettings.entityShadowMethod, value -> VibrancySettings.entityShadowMethod = value),
            new ChoiceSetting<>("shadows.rays", RAY_TRACING, List.of(1, 2, 4, 8, 16),
                    JsonPrimitive::new,
                    () -> VibrancySettings.raysPerShadow, value -> VibrancySettings.raysPerShadow = value),
            new BooleanSetting("shadows.smooth_rays", RAY_TRACING,
                    () -> VibrancySettings.smoothRays, value -> VibrancySettings.smoothRays = value),
            new FactorSetting("shadows.light_size", RAY_TRACING, 0.05f, 0.5f, 0.05f,
                    () -> VibrancySettings.shadowLightSize, value -> VibrancySettings.shadowLightSize = value)
    );

    public static final List<Setting<?>> ALL = Stream.of(
            SINGLE.stream(),
            ofKinds("surfaces.relief_of.", VibrancySettings.reliefOfKind),
            ofKinds("surfaces.roughness_of.", VibrancySettings.roughnessOfKind),
            castingGroups()
    ).<Setting<?>>flatMap(settings -> settings).toList();

    private VibrancyOptions() {
    }

    private static Stream<Setting<?>> castingGroups() {
        return Stream.of(ShadowGroup.values()).map(group -> new BooleanSetting("lights.casts." + group.id, BLOCK_LIGHTS,
                () -> VibrancySettings.castingGroups.get(group), value -> VibrancySettings.castingGroups.put(group, value)));
    }

    private static Stream<Setting<?>> ofKinds(String prefix, Map<SurfaceKind, Float> values) {
        return SurfaceKind.WITH_SLIDER.stream().map(kind -> new FactorSetting(prefix + kind.id(), GENERAL, 0f, 2f, 0.1f,
                () -> values.get(kind), value -> values.put(kind, value)));
    }
}
