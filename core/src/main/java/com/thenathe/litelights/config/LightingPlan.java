package com.thenathe.litelights.config;

import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LightOptions.TracedSun;

/**
 * What the combined choices about light and shadows come to, in one place: which sun is drawn, which
 * lamps cast shadows, and the switches the two renderers had of their own before one list of settings
 * replaced them. Everything reads the options through {@link OptionValues}, so a screen can ask about
 * changes it holds back.
 *
 * <p>The four old switches are LiteLights' Shadows (the Lite sun, from a kept map), Vibrancy's Sky
 * Light (the Realtime sun), its Hardware Ray Tracing and its Lights with Shadows. Without Sodium,
 * which Vibrancy's part draws through, Realtime and Ray Traced draw as Lite.
 */
public final class LightingPlan {
    /** The switches of before: LiteLights' sun shadows, Vibrancy's sky light, ray tracing and torch shadows. */
    public record Switches(boolean liteSun, boolean realtimeSun, boolean rayTracing, boolean torchShadows) {
    }

    /** The rows that hold what {@link Switches} were, except for torch shadows, which have a row of their own. */
    public record Choices(LightingMode mode, TracedSun tracedSun, boolean liteShade) {
    }

    private LightingPlan() {
    }

    /** The choices that draw the same. Torch shadows are always on with ray tracing. */
    public static Choices choicesFor(boolean liteSun, boolean realtimeSun, boolean rayTracing) {
        boolean both = liteSun && realtimeSun;
        if (rayTracing) {
            TracedSun sun = realtimeSun ? TracedSun.REALTIME : liteSun ? TracedSun.LITE : TracedSun.OFF;
            return new Choices(LightingMode.RAY_TRACED, sun, both);
        }
        if (realtimeSun) {
            return new Choices(LightingMode.REALTIME, TracedSun.REALTIME, both);
        }
        return new Choices(liteSun ? LightingMode.LITE : LightingMode.VANILLA, TracedSun.REALTIME, false);
    }

    /** The switches to draw with. */
    public static Switches switches(OptionValues values) {
        return new Switches(liteSun(values), realtimeSun(values), mode(values) == LightingMode.RAY_TRACED, torchShadows(values));
    }

    /** The mode that is drawn. */
    public static LightingMode mode(OptionValues values) {
        LightingMode chosen = values.get(LiteLightsOptions.LIGHTING_MODE);
        boolean needsSodium = chosen == LightingMode.REALTIME || chosen == LightingMode.RAY_TRACED;
        return needsSodium && !RequiredMod.SODIUM.installed() ? LightingMode.LITE : chosen;
    }

    /** Whether Vibrancy's sun and moon light is drawn, which is the same with shadows from maps and from rays. */
    public static boolean realtimeSun(OptionValues values) {
        return switch (mode(values)) {
            case REALTIME -> true;
            case RAY_TRACED -> {
                TracedSun sun = values.get(LightOptions.TRACED_SUN);
                yield sun == TracedSun.REALTIME || sun == TracedSun.RAY_TRACED;
            }
            case VANILLA, LITE -> false;
        };
    }

    /** Whether LiteLights' kept sun map shades the world, by itself or underneath a Realtime sun. */
    public static boolean liteSun(OptionValues values) {
        return switch (mode(values)) {
            case VANILLA -> false;
            case LITE -> true;
            case REALTIME -> values.on(LightOptions.LITE_SHADE);
            case RAY_TRACED -> values.get(LightOptions.TRACED_SUN) == TracedSun.LITE
                    || realtimeSun(values) && values.on(LightOptions.LITE_SHADE);
        };
    }

    /**
     * How the sun and moon find out what is in their shadow near the camera, when there is one. The kept
     * map is always there behind it, for what lies further away. With Lite's shade underneath a
     * Realtime sun, each of the two keeps its own shadows as they were in two mods.
     */
    public static ShadowMethod sunMethod(OptionValues values) {
        if (!realtimeSun(values) || liteSun(values)) {
            return ShadowMethod.CACHED_MAP;
        }
        boolean isRayTraced = mode(values) == LightingMode.RAY_TRACED && values.get(LightOptions.TRACED_SUN) == TracedSun.RAY_TRACED;
        return isRayTraced ? ShadowMethod.RAYS : ShadowMethod.REALTIME_MAP;
    }

    public static boolean anySun(OptionValues values) {
        return liteSun(values) || realtimeSun(values);
    }

    /** Whether torches, lanterns and other lamps cast shadows. */
    public static boolean torchShadows(OptionValues values) {
        return RequiredMod.SODIUM.installed() && LightOptions.TORCH_SHADOWS.effective(values);
    }

    /** Held lights only cast shadows along with these, so they make no difference here. */
    public static boolean anyLamp(OptionValues values) {
        return torchShadows(values);
    }

    public static boolean smallGlow(OptionValues values) {
        return RequiredMod.SODIUM.installed() && values.on(LightOptions.SMALL_GLOW);
    }

    /** Whether mobs cast shadows from the sun and moon, when one is drawn. */
    public static boolean mobsInSun(OptionValues values) {
        MobShadows mobs = values.get(LiteLightsOptions.MOB_SHADOWS);
        return mobs == MobShadows.SUN_AND_MOON || mobs == MobShadows.ALL;
    }

    /** Whether mobs cast shadows from lamps. */
    public static boolean mobsByTorches(OptionValues values) {
        MobShadows mobs = values.get(LiteLightsOptions.MOB_SHADOWS);
        return mobs == MobShadows.TORCHES || mobs == MobShadows.ALL;
    }

    public static MobShadows mobShadows(boolean inSun, boolean byTorches) {
        if (inSun) {
            return byTorches ? MobShadows.ALL : MobShadows.SUN_AND_MOON;
        }
        return byTorches ? MobShadows.TORCHES : MobShadows.OFF;
    }

    /** How far from the camera, in blocks, mobs cast shadows in Lite: 24 up to a distance of 64, then in proportion. */
    public static int liteMobDistance(OptionValues values) {
        return Math.max(24, Math.round(values.get(LightOptions.MOB_DISTANCE) * 24 / 64f));
    }

    /** How far from the camera, in blocks, mobs cast shadows by lamps. */
    public static int torchMobDistance(OptionValues values) {
        int own = values.get(LightOptions.MOB_DISTANCE_TORCHES);
        return LightOptions.MOB_DISTANCE_TORCHES.isNamed(own) ? halfDistance(values.get(LightOptions.MOB_DISTANCE)) : own;
    }

    /** Half of the distance for the sun, but never less than the row for lamps can be set to. */
    static int halfDistance(int distance) {
        return Math.max(8, distance / 2);
    }

    public static float smallLightBrightness(OptionValues values) {
        float own = values.get(LightOptions.SMALL_BRIGHTNESS);
        return LightOptions.SMALL_BRIGHTNESS.isNamed(own) ? values.get(LightOptions.BRIGHTNESS) : own;
    }

    /** How strong highlights of lamps are on metal and other shiny blocks. */
    public static float metalStrength(OptionValues values) {
        float own = values.get(LightOptions.METAL_STRENGTH);
        return LightOptions.METAL_STRENGTH.isNamed(own) ? values.get(LightOptions.SHINE_STRENGTH) : own;
    }

    /** Width of the sun map in texels, which every sun uses. */
    public static int sunMapSize(OptionValues values) {
        return sunMapSize(values.get(LiteLightsOptions.SHADOW_DETAIL), values.get(LiteLightsOptions.SHADOW_CUSTOM_SIZE));
    }

    static int sunMapSize(LiteLightsOptions.ShadowDetail detail, int customSize) {
        return switch (detail) {
            case FASTEST -> 1024;
            case FAST -> 2048;
            case SHARP -> 3072;
            case SHARPEST -> 4096;
            case ULTRA -> 8192;
            case CUSTOM -> customSize;
        };
    }

    /** The detail with a map of this size, Custom where none of the named ones has it. */
    static LiteLightsOptions.ShadowDetail detailFor(int size) {
        for (LiteLightsOptions.ShadowDetail detail : LiteLightsOptions.ShadowDetail.values()) {
            if (detail != LiteLightsOptions.ShadowDetail.CUSTOM && sunMapSize(detail, 0) == size) {
                return detail;
            }
        }
        return LiteLightsOptions.ShadowDetail.CUSTOM;
    }
}
