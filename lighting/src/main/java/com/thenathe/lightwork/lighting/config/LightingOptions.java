package com.thenathe.lightwork.lighting.config;

import static com.thenathe.lightwork.lighting.config.SettingCategory.BLOCK_LIGHTS;
import static com.thenathe.lightwork.lighting.config.SettingCategory.ENTITY_SHADOWS;
import static com.thenathe.lightwork.lighting.config.SettingCategory.GENERAL;
import static com.thenathe.lightwork.lighting.config.SettingCategory.RAY_TRACING;
import static com.thenathe.lightwork.lighting.config.SettingCategory.SKY_LIGHTS;

import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.lighting.EntityShadowMethod;
import com.thenathe.lightwork.lighting.GlobalIllumination;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SurfaceDepth;
import com.thenathe.lightwork.lighting.SurfaceKind;
import com.thenathe.lightwork.lighting.VanillaLightMode;
import com.thenathe.lightwork.lighting.resources.ShadowGroup;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Every setting of this renderer. A new one needs a field in {@link LightingSettings}, an entry here, and a row with its texts
 * in core's list of settings (docs/SETTINGS-API.md).
 */
public final class LightingOptions {
    private static final List<Setting<?>> SINGLE = List.of(
            new BooleanSetting("general.modEnabled", GENERAL,
                    () -> LightingSettings.enabled, value -> LightingSettings.enabled = value),
            new BooleanSetting("general.translucentLight", GENERAL,
                    () -> LightingSettings.translucentLightEnabled, value -> LightingSettings.translucentLightEnabled = value),
            new FactorSetting("general.flickerStrength", GENERAL, 0f, 2f,
                    () -> LightingSettings.flickerStrength, value -> LightingSettings.flickerStrength = value),

            ChoiceSetting.ofEnum("appearance.vanillaLight", GENERAL, VanillaLightMode.class,
                    () -> LightingSettings.vanillaLight, value -> LightingSettings.vanillaLight = value),
            new BooleanSetting("appearance.removeFaceShading", GENERAL,
                    () -> LightingSettings.removeFaceShading, value -> LightingSettings.removeFaceShading = value),
            new BooleanSetting("appearance.hideEndFlash", GENERAL,
                    () -> LightingSettings.hideEndFlash, value -> LightingSettings.hideEndFlash = value),

            ChoiceSetting.ofEnum("globalIllumination.mode", GENERAL, GlobalIllumination.class,
                    () -> LightingSettings.globalIllumination, value -> LightingSettings.globalIllumination = value),
            new FactorSetting("globalIllumination.strength", GENERAL, 0.25f, 2f,
                    () -> LightingSettings.globalIlluminationStrength, value -> LightingSettings.globalIlluminationStrength = value),

            new FactorSetting("lighting.bounce_rays", GENERAL, 0.25f, 4f, 0.25f,
                    () -> LightingSettings.bounceRays, value -> LightingSettings.bounceRays = value),
            new ChoiceSetting<>("lighting.bounces", GENERAL, List.of(LightingSettings.AUTOMATIC, 1, 2, 3, 4, 5, 6),
                    JsonPrimitive::new,
                    () -> LightingSettings.bounces, value -> LightingSettings.bounces = value),

            new BooleanSetting("fauxPbr.enabled", GENERAL,
                    () -> LightingSettings.fauxPbrEnabled, value -> LightingSettings.fauxPbrEnabled = value),
            new FactorSetting("fauxPbr.strength", GENERAL, 0f, 2f,
                    () -> LightingSettings.fauxPbrStrength, value -> LightingSettings.fauxPbrStrength = value),
            new BooleanSetting("rakingLight.enabled", GENERAL,
                    () -> LightingSettings.rakingLightEnabled, value -> LightingSettings.rakingLightEnabled = value),
            new FactorSetting("rakingLight.strength", GENERAL, 0f, 2f,
                    () -> LightingSettings.rakingLightStrength, value -> LightingSettings.rakingLightStrength = value),
            new FactorSetting("rakingLight.softness", GENERAL, 0f, 1f, 0.1f,
                    () -> LightingSettings.rakingLightSoftness, value -> LightingSettings.rakingLightSoftness = value),
            ChoiceSetting.ofEnum("surfaceDepth.mode", GENERAL, SurfaceDepth.class,
                    () -> LightingSettings.surfaceDepth, value -> LightingSettings.surfaceDepth = value),
            new FactorSetting("surfaceDepth.strength", GENERAL, 0f, 2f,
                    () -> LightingSettings.surfaceDepthStrength, value -> LightingSettings.surfaceDepthStrength = value),
            new IntSetting("surfaceDepth.distance", GENERAL, 8, 48, 2,
                    () -> LightingSettings.surfaceDepthDistance, value -> LightingSettings.surfaceDepthDistance = value),
            new BooleanSetting("surfaceDepth.shadows", GENERAL,
                    () -> LightingSettings.surfaceDepthShadows, value -> LightingSettings.surfaceDepthShadows = value),
            new BooleanSetting("surfaces.relief_edges", GENERAL,
                    () -> LightingSettings.surfaceDepthEdges, value -> LightingSettings.surfaceDepthEdges = value),

            new BooleanSetting("blockLights.raytraced.enabled", BLOCK_LIGHTS,
                    () -> LightingSettings.raytracedLightsEnabled, value -> LightingSettings.raytracedLightsEnabled = value),
            new FactorSetting("blockLights.raytraced.brightness", BLOCK_LIGHTS, 0.1f, 2f,
                    () -> LightingSettings.raytracedLightBrightness, value -> LightingSettings.raytracedLightBrightness = value),
            new IntSetting("blockLights.raytraced.maxRendered", BLOCK_LIGHTS, 25, 1000, 25,
                    () -> LightingSettings.maxRaytracedLights, value -> LightingSettings.maxRaytracedLights = value)
                    .withLowEndDefault(200),
            new IntSetting("blockLights.raytraced.updatesPerFrame", BLOCK_LIGHTS, 1, 32, 1,
                    () -> LightingSettings.shadowMapUpdatesPerFrame, value -> LightingSettings.shadowMapUpdatesPerFrame = value)
                    .withLowEndDefault(4),
            new IntSetting("blockLights.raytraced.animatedUpdatesPerFrame", BLOCK_LIGHTS, 0, 32, 1,
                    () -> LightingSettings.animatedShadowMapUpdatesPerFrame, value -> LightingSettings.animatedShadowMapUpdatesPerFrame = value)
                    .withLowEndDefault(2),
            new BooleanSetting("lights.dynamic_shadows", BLOCK_LIGHTS,
                    () -> LightingSettings.dynamicLightShadows, value -> LightingSettings.dynamicLightShadows = value),
            new BooleanSetting("lights.hide_own_shadow", BLOCK_LIGHTS,
                    () -> LightingSettings.hideOwnShadow, value -> LightingSettings.hideOwnShadow = value),
            new BooleanSetting("lights.draw_held", BLOCK_LIGHTS,
                    () -> LightingSettings.drawHeldLights, value -> LightingSettings.drawHeldLights = value),
            new BooleanSetting("blockLights.subtle.enabled", BLOCK_LIGHTS,
                    () -> LightingSettings.subtleLightsEnabled, value -> LightingSettings.subtleLightsEnabled = value),
            new FactorSetting("blockLights.subtle.brightness", BLOCK_LIGHTS, 0.1f, 2f,
                    () -> LightingSettings.subtleLightBrightness, value -> LightingSettings.subtleLightBrightness = value),
            new BooleanSetting("specularReflections.enabled", BLOCK_LIGHTS,
                    () -> LightingSettings.specularEnabled, value -> LightingSettings.specularEnabled = value),
            new FactorSetting("specularReflections.strength", BLOCK_LIGHTS, 0f, 2f,
                    () -> LightingSettings.specularStrength, value -> LightingSettings.specularStrength = value),
            new FactorSetting("specularReflections.exponent", BLOCK_LIGHTS, 0.25f, 4f, 0.25f,
                    () -> LightingSettings.specularExponent, value -> LightingSettings.specularExponent = value),

            new BooleanSetting("skyLights.enabled", SKY_LIGHTS,
                    () -> LightingSettings.skyLightEnabled, value -> LightingSettings.skyLightEnabled = value),
            new FactorSetting("skyLights.brightness", SKY_LIGHTS, 0f, 2f,
                    () -> LightingSettings.skyLightBrightness, value -> LightingSettings.skyLightBrightness = value),
            new IntSetting("skyLights.resolution", SKY_LIGHTS, 512, 16384, 512,
                    () -> LightingSettings.skyLightResolution, value -> LightingSettings.skyLightResolution = value)
                    .withLowEndDefault(2048),
            new BooleanSetting("skyLights.translucentEnabled", SKY_LIGHTS,
                    () -> LightingSettings.skyLightTranslucentEnabled, value -> LightingSettings.skyLightTranslucentEnabled = value),
            new BooleanSetting("skyLights.onEntities", SKY_LIGHTS,
                    () -> LightingSettings.skyLightOnEntities, value -> LightingSettings.skyLightOnEntities = value),
            new IntSetting("skyLights.entityShadowDistance", SKY_LIGHTS, 8, 192, 8,
                    () -> LightingSettings.skyLightEntityShadowDistance, value -> LightingSettings.skyLightEntityShadowDistance = value)
                    .withLowEndDefault(32),

            new BooleanSetting("entityShadows.enabled", ENTITY_SHADOWS,
                    () -> LightingSettings.entityShadowsEnabled, value -> LightingSettings.entityShadowsEnabled = value),
            new BooleanSetting("entityShadows.blockEntityShadows", ENTITY_SHADOWS,
                    () -> LightingSettings.blockEntityShadowsEnabled, value -> LightingSettings.blockEntityShadowsEnabled = value)
                    .withLowEndDefault(false),
            new BooleanSetting("entityShadows.hideVanillaShadows", ENTITY_SHADOWS,
                    () -> LightingSettings.hideVanillaEntityShadows, value -> LightingSettings.hideVanillaEntityShadows = value),
            new IntSetting("entityShadows.distance", ENTITY_SHADOWS, 8, 128, 8,
                    () -> LightingSettings.entityShadowDistance, value -> LightingSettings.entityShadowDistance = value)
                    .withLowEndDefault(24),
            new IntSetting("entityShadows.maxLights", ENTITY_SHADOWS, 1, 100, 1,
                    () -> LightingSettings.maxEntityShadowLights, value -> LightingSettings.maxEntityShadowLights = value)
                    .withLowEndDefault(8),

            new BooleanSetting("rayTracing.enabled", RAY_TRACING,
                    () -> LightingSettings.hardwareRayTracing, value -> LightingSettings.hardwareRayTracing = value),
            new IntSetting("rayTracing.maxLights", RAY_TRACING, 8, 400, 8,
                    () -> LightingSettings.maxRayTracedLights, value -> LightingSettings.maxRayTracedLights = value)
                    .withLowEndDefault(8),
            new IntSetting("rayTracing.distance", RAY_TRACING, 8, 256, 8,
                    () -> LightingSettings.rayTracedLightDistance, value -> LightingSettings.rayTracedLightDistance = value)
                    .withLowEndDefault(24),
            new BooleanSetting("rayTracing.onlyShadowEdges", RAY_TRACING,
                    () -> LightingSettings.raysOnlyAtShadowEdges, value -> LightingSettings.raysOnlyAtShadowEdges = value),
            new BooleanSetting("shadows.sun_rays_at_edges", RAY_TRACING,
                    () -> LightingSettings.sunRaysOnlyAtShadowEdges, value -> LightingSettings.sunRaysOnlyAtShadowEdges = value),
            new BooleanSetting("shadows.sun_traced_everywhere", RAY_TRACING,
                    () -> LightingSettings.sunTracedEverywhere, value -> LightingSettings.sunTracedEverywhere = value),
            new BooleanSetting("shadows.grid_only", RAY_TRACING,
                    () -> LightingSettings.gridRaysOnly, value -> LightingSettings.gridRaysOnly = value),
            ChoiceSetting.ofEnum("rayTracing.entityShadowMethod", RAY_TRACING, EntityShadowMethod.class,
                    () -> LightingSettings.entityShadowMethod, value -> LightingSettings.entityShadowMethod = value),
            new ChoiceSetting<>("shadows.rays", RAY_TRACING, List.of(1, 2, 4, 8, 16),
                    JsonPrimitive::new,
                    () -> LightingSettings.raysPerShadow, value -> LightingSettings.raysPerShadow = value),
            new BooleanSetting("shadows.smooth_rays", RAY_TRACING,
                    () -> LightingSettings.smoothRays, value -> LightingSettings.smoothRays = value),
            new FactorSetting("shadows.light_size", RAY_TRACING, 0.05f, 0.5f, 0.05f,
                    () -> LightingSettings.shadowLightSize, value -> LightingSettings.shadowLightSize = value)
    );

    public static final List<Setting<?>> ALL = Stream.of(
            SINGLE.stream(),
            ofKinds("surfaces.relief_of.", LightingSettings.reliefOfKind),
            ofKinds("surfaces.roughness_of.", LightingSettings.roughnessOfKind),
            castingGroups()
    ).<Setting<?>>flatMap(settings -> settings).toList();

    private LightingOptions() {
    }

    private static Stream<Setting<?>> castingGroups() {
        return Stream.of(ShadowGroup.values()).map(group -> new BooleanSetting("lights.casts." + group.id, BLOCK_LIGHTS,
                () -> LightingSettings.castingGroups.get(group), value -> LightingSettings.castingGroups.put(group, value)));
    }

    private static Stream<Setting<?>> ofKinds(String prefix, Map<SurfaceKind, Float> values) {
        return SurfaceKind.WITH_SLIDER.stream().map(kind -> new FactorSetting(prefix + kind.id(), GENERAL, 0f, 2f, 0.1f,
                () -> values.get(kind), value -> values.put(kind, value)));
    }
}
