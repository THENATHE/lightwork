package com.thenathe.litelights.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A setting of Vibrancy: Vulkanized under the id it had in {@code vibrancy_vulkanized.json}, with the
 * default and the values it had there. {@link SettingsMerge} reads old files by these, and
 * {@link VibrancySwitches} hands the unified settings to the renderer by them. The ids and values
 * describe files that exist and never change.
 *
 * @param slowDefault the default on slow graphics devices
 * @param min         lowest value of a number
 * @param choices     the texts of a choice, empty for switches and numbers
 */
record OldVibrancySetting(String id, JsonPrimitive usualDefault, JsonPrimitive slowDefault, double min, double max,
                          List<String> choices) {
    /** The kinds of material with sliders of their own. Listed here because old files are read while {@link LightOptions} loads. */
    static final List<String> SURFACE_KINDS = List.of("wood", "stone", "ore", "brick", "metal", "soft", "plant", "other");
    /** The lights with a row for whether they cast shadows, and what that starts as. */
    static final Map<String, Boolean> CASTING_LIGHTS = castingLights();
    static final Map<String, OldVibrancySetting> ALL = new LinkedHashMap<>();

    static {
        onOff("general.modEnabled", true);
        onOff("general.translucentLight", true);
        factor("general.flickerStrength", 0, 2);
        choice("appearance.vanillaLight", "unchanged", "smooth");
        onOff("appearance.removeFaceShading", true);
        onOff("appearance.hideEndFlash", true);
        choice("globalIllumination.mode", "off", "on", "ray_traced");
        factor("globalIllumination.strength", 0.25, 2);
        factor("lighting.bounce_rays", 0.25, 4);
        number("lighting.bounces", 0, 0, 6);
        onOff("fauxPbr.enabled", false);
        factor("fauxPbr.strength", 0.25, 2);
        onOff("rakingLight.enabled", false);
        factor("rakingLight.strength", 0, 2);
        factor("rakingLight.softness", 0, 1);
        choice("surfaceDepth.mode", "off", "bumps", "parallax");
        factor("surfaceDepth.strength", 0, 2);
        number("surfaceDepth.distance", 22, 8, 48);
        onOff("surfaceDepth.shadows", true);
        onOff("surfaces.relief_edges", false);
        for (String kind : SURFACE_KINDS) {
            factor("surfaces.relief_of." + kind, 0, 2);
            factor("surfaces.roughness_of." + kind, 0, 2);
        }
        onOff("blockLights.raytraced.enabled", true);
        factor("blockLights.raytraced.brightness", 0.1, 2);
        number("blockLights.raytraced.maxRendered", 400, 200, 25, 1000);
        number("blockLights.raytraced.updatesPerFrame", 8, 4, 1, 32);
        number("blockLights.raytraced.animatedUpdatesPerFrame", 8, 2, 0, 32);
        onOff("lights.skip_hidden", true);
        onOff("shadows.sun_rays_at_edges", false);
        onOff("shadows.sun_traced_everywhere", false);
        onOff("shadows.grid_only", false);
        onOff("shadows.smooth_rays", true);
        onOff("lights.together", true);
        onOff("lights.dynamic_shadows", true);
        onOff("lights.draw_held", false);
        onOff("lights.hide_own_shadow", true);
        CASTING_LIGHTS.forEach((light, casts) -> onOff("lights.casts." + light, casts));
        onOff("blockLights.subtle.enabled", true);
        factor("blockLights.subtle.brightness", 0.1, 2);
        onOff("specularReflections.enabled", true);
        factor("specularReflections.strength", 0, 2);
        factor("specularReflections.exponent", 0.25, 4);
        onOff("skyLights.enabled", true);
        factor("skyLights.brightness", 0.1, 2);
        number("skyLights.resolution", 4096, 2048, 512, 16384);
        onOff("skyLights.translucentEnabled", true);
        onOff("skyLights.onEntities", true);
        number("skyLights.entityShadowDistance", 64, 32, 8, 192);
        onOff("entityShadows.enabled", true);
        add(new OldVibrancySetting("entityShadows.blockEntityShadows", new JsonPrimitive(true), new JsonPrimitive(false), 0, 0, List.of()));
        onOff("entityShadows.hideVanillaShadows", true);
        number("entityShadows.distance", 32, 24, 8, 128);
        number("entityShadows.maxLights", 24, 8, 1, 100);
        onOff("rayTracing.enabled", false);
        number("rayTracing.maxLights", 32, 8, 8, 400);
        number("rayTracing.distance", 48, 24, 8, 256);
        onOff("rayTracing.onlyShadowEdges", true);
        choice("rayTracing.entityShadowMethod", "shadow_maps", "ray_traced");
        number("shadows.rays", 1, 1, 16);
        add(new OldVibrancySetting("shadows.light_size", new JsonPrimitive(0.15F), new JsonPrimitive(0.15F), 0.05, 0.5, List.of()));
    }

    private static Map<String, Boolean> castingLights() {
        Map<String, Boolean> lights = new LinkedHashMap<>();
        lights.put("ender_chest_and_brewing_stand", true);
        lights.put("respawn_anchor", true);
        lights.put("vaults_and_trial_spawners", true);
        lights.put("amethyst", false);
        lights.put("end_rod", false);
        lights.put("lava", true);
        lights.put("lava_cauldron", false);
        lights.put("sea_pickles", false);
        return lights;
    }

    static OldVibrancySetting of(String id) {
        OldVibrancySetting setting = ALL.get(id);
        if (setting == null) {
            throw new IllegalArgumentException("Vibrancy never had a setting " + id);
        }
        return setting;
    }

    JsonPrimitive defaultFor(boolean slowDevice) {
        return slowDevice ? slowDefault : usualDefault;
    }

    /** The value as Vibrancy read it: numbers moved into their range, and null for one of another kind. */
    @Nullable JsonPrimitive read(@Nullable JsonElement element) {
        if (!(element instanceof JsonPrimitive value)) {
            return null;
        }
        if (usualDefault.isBoolean()) {
            return value.isBoolean() ? value : null;
        }
        if (usualDefault.isString()) {
            return value.isString() && choices.contains(value.getAsString()) ? value : null;
        }
        if (!value.isNumber() || !Double.isFinite(value.getAsDouble())) {
            return null;
        }
        double inRange = Math.clamp(value.getAsDouble(), min, max);
        return usualDefault.getAsNumber() instanceof Integer ? new JsonPrimitive((int) Math.round(inRange))
                : new JsonPrimitive(Math.round(inRange * 100) / 100F);
    }

    private static void onOff(String id, boolean usual) {
        JsonPrimitive value = new JsonPrimitive(usual);
        add(new OldVibrancySetting(id, value, value, 0, 0, List.of()));
    }

    /** The first choice is the default. */
    private static void choice(String id, String... choices) {
        JsonPrimitive value = new JsonPrimitive(choices[0]);
        add(new OldVibrancySetting(id, value, value, 0, 0, List.of(choices)));
    }

    private static void factor(String id, double min, double max) {
        JsonPrimitive value = new JsonPrimitive(1.0F);
        add(new OldVibrancySetting(id, value, value, min, max, List.of()));
    }

    private static void number(String id, int usual, int min, int max) {
        number(id, usual, usual, min, max);
    }

    private static void number(String id, int usual, int slow, int min, int max) {
        add(new OldVibrancySetting(id, new JsonPrimitive(usual), new JsonPrimitive(slow), min, max, List.of()));
    }

    private static void add(OldVibrancySetting setting) {
        ALL.put(setting.id(), setting);
    }
}
