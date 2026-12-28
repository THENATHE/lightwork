package com.thenathe.litelights.config;

import com.thenathe.headroom.vulkan.SafeStart;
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
 * <p>The four old switches are LiteLights' Shadows (the Lite sun, which only shades), Vibrancy's Sky
 * Light (the Realtime sun, which adds light of its own), its Hardware Ray Tracing and its Lights with
 * Shadows. Without Sodium, which Vibrancy's part draws through, Realtime and Ray Traced draw as Lite.
 *
 * <p>Lite and Realtime are one mode to players, Grid, with the row "Sunlight and moonlight" between them.
 * In here they keep their names, as they say which sun is drawn.
 *
 * <p>Every shadow is found by a ray through the block grid (render.gridrays). Hardware rays have a part
 * in them only in Ray Traced, as far as its three rows say.
 */
public final class LightingPlan {
    /** The switches of before: LiteLights' sun shadows, Vibrancy's sky light, ray tracing and torch shadows. */
    public record Switches(boolean liteSun, boolean realtimeSun, boolean rayTracing, boolean torchShadows) {
    }

    /** The rows that hold what {@link Switches} were, except for torch shadows, which have a row of their own. */
    public record Choices(LightingMode mode, TracedSun tracedSun) {
        /** The mode as its row has it: Realtime is Grid, which is stored as Lite, with {@link #gridSunlight}. */
        public LightingMode storedMode() {
            return mode == LightingMode.REALTIME ? LightingMode.LITE : mode;
        }

        public boolean gridSunlight() {
            return mode == LightingMode.REALTIME;
        }
    }

    private LightingPlan() {
    }

    /** The choices that draw the same, but for both suns at once: the Realtime one is left. Torch shadows are always on with ray tracing. */
    public static Choices choicesFor(boolean liteSun, boolean realtimeSun, boolean rayTracing) {
        if (rayTracing) {
            TracedSun sun = realtimeSun ? TracedSun.REALTIME : liteSun ? TracedSun.LITE : TracedSun.OFF;
            return new Choices(LightingMode.RAY_TRACED, sun);
        }
        if (realtimeSun) {
            return new Choices(LightingMode.REALTIME, TracedSun.REALTIME);
        }
        return new Choices(liteSun ? LightingMode.LITE : LightingMode.VANILLA, TracedSun.REALTIME);
    }

    /** The switches to draw with. */
    public static Switches switches(OptionValues values) {
        return new Switches(liteSun(values), realtimeSun(values), mode(values) == LightingMode.RAY_TRACED, torchShadows(values));
    }

    /** The mode the settings ask for. Grid is Lite, and Realtime with the sun's and the moon's own light. */
    public static LightingMode chosenMode(OptionValues values) {
        LightingMode chosen = values.get(LiteLightsOptions.LIGHTING_MODE);
        boolean withSunlight = chosen == LightingMode.LITE && values.on(LiteLightsOptions.GRID_SUNLIGHT);
        return withSunlight ? LightingMode.REALTIME : chosen;
    }

    /** The mode that is drawn. A safe start is always Vanilla, whatever the settings say. */
    public static LightingMode mode(OptionValues values) {
        if (SafeStart.isOn()) {
            return LightingMode.VANILLA;
        }
        LightingMode chosen = chosenMode(values);
        boolean needsSodium = chosen == LightingMode.REALTIME || chosen == LightingMode.RAY_TRACED;
        return needsSodium && !RequiredMod.SODIUM.installed() ? LightingMode.LITE : chosen;
    }

    /** Whether the sun and moon add light of their own, which is the same with shadows from grid rays and from hardware rays. */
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

    /** Whether the sun and moon only shade the world and add no light to it. */
    public static boolean liteSun(OptionValues values) {
        return switch (mode(values)) {
            case VANILLA, REALTIME -> false;
            case LITE -> true;
            case RAY_TRACED -> values.get(LightOptions.TRACED_SUN) == TracedSun.LITE;
        };
    }

    /**
     * How the sun and moon find out what is in their shadow near the camera, when there is one: with hardware rays where
     * Ray Traced has them for shadows, and with grid rays otherwise, which both other answers stand for.
     */
    public static ShadowMethod sunMethod(OptionValues values) {
        if (!realtimeSun(values)) {
            return ShadowMethod.CACHED_MAP;
        }
        boolean isRayTraced = LightOptions.tracesShadows(values) && values.get(LightOptions.TRACED_SUN) == TracedSun.RAY_TRACED;
        return isRayTraced ? ShadowMethod.RAYS : ShadowMethod.REALTIME_MAP;
    }

    /** Whether a grid ray is asked before any hardware ray, which then only goes where the box of a mob is in the way. */
    public static boolean gridFirst(OptionValues values) {
        return LightOptions.tracesShadows(values) && values.on(LightOptions.GRID_FIRST);
    }

    /** Whether hardware rays find every shadow of the sun, the moon, lamps and mobs as far as shadows reach, with no grid ray beyond them. */
    public static boolean tracesEverything(OptionValues values) {
        return sunMethod(values) == ShadowMethod.RAYS && !values.on(LightOptions.GRID_FIRST) && !values.on(LightOptions.GRID_BEYOND_RAYS);
    }

    public static boolean anySun(OptionValues values) {
        return liteSun(values) || realtimeSun(values);
    }

    /** Whether grid rays find shadows of the sun or moon, near the camera or beyond the reach of hardware rays. */
    public static boolean gridSunShadows(OptionValues values) {
        return anySun(values) && !tracesEverything(values);
    }

    /** Whether torches, lanterns and other lamps cast shadows. */
    public static boolean torchShadows(OptionValues values) {
        return !SafeStart.isOn() && RequiredMod.SODIUM.installed() && LightOptions.TORCH_SHADOWS.effective(values);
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

    /** How far from the camera, in blocks, mobs cast shadows. */
    public static int mobDistance(OptionValues values) {
        return values.get(LightOptions.MOB_DISTANCE);
    }

    /** How far from the camera hardware rays know of mobs near lamps: half of that, but never less than 8 blocks. */
    public static int torchMobDistance(OptionValues values) {
        return Math.max(8, mobDistance(values) / 2);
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
}
