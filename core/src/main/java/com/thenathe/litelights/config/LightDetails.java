package com.thenathe.litelights.config;

import com.thenathe.litelights.config.LightOptions.BouncedLight;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The lines under the rows of light and shadows: what a shared slider comes to in the mode that is chosen. */
final class LightDetails {
    /** Rays for each block with On, and for each spot of a surface with Ray Traced, at 100%. */
    private static final int RAYS_FOR_A_BLOCK = 96;
    private static final int RAYS_FOR_A_SPOT = 192;
    private static final int BOUNCES_ON = 2;
    private static final int BOUNCES_RAY_TRACED = 3;
    private static final int MOST_BOUNCES_ON = 4;

    private LightDetails() {
    }

    static @Nullable Component bounce() {
        boolean isOn = LightOptions.BOUNCE.get() != BouncedLight.OFF;
        boolean anyLamp = LightingPlan.anyLamp(OptionValues.LIVE) || LightingPlan.smallGlow(OptionValues.LIVE);
        return isOn && !anyLamp ? Component.translatable("litelights.detail.bounce.no_lamps") : null;
    }

    static Component bounceRays() {
        float share = LightOptions.BOUNCE_RAYS.value();
        return isRayTracedBounce()
                ? Component.translatable("litelights.detail.bounce_rays.spot", Math.round(RAYS_FOR_A_SPOT * share))
                : Component.translatable("litelights.detail.bounce_rays.block", Math.round(RAYS_FOR_A_BLOCK * share));
    }

    static @Nullable Component bounces() {
        int chosen = LightOptions.BOUNCES.value();
        if (LightOptions.BOUNCES.isNamed(chosen)) {
            return Component.translatable("litelights.detail.bounces", isRayTracedBounce() ? BOUNCES_RAY_TRACED : BOUNCES_ON);
        }
        return !isRayTracedBounce() && chosen > MOST_BOUNCES_ON
                ? Component.translatable("litelights.detail.bounces.most", MOST_BOUNCES_ON) : null;
    }

    private static boolean isRayTracedBounce() {
        return LightOptions.BOUNCE.get() == BouncedLight.RAY_TRACED;
    }

    static @Nullable Component mobDistance() {
        boolean isLite = LightingPlan.liteSun(OptionValues.LIVE) && LightingPlan.mobsInSun(OptionValues.LIVE);
        return isLite ? Component.translatable("litelights.detail.mob_distance.lite", LightingPlan.liteMobDistance(OptionValues.LIVE)) : null;
    }

    static @Nullable Component sunbeamQuality() {
        boolean lacksRays = LiteLightsOptions.SUNBEAM_QUALITY.get() == SunbeamQuality.RAY_TRACED
                && LiteLightsOptions.LIGHTING_MODE.get() != LightingMode.RAY_TRACED;
        return lacksRays ? Component.translatable("litelights.detail.sunbeams.needs_ray_traced") : null;
    }

    static @Nullable Component mobShadows() {
        boolean lacksTorches = LiteLightsOptions.MOB_SHADOWS.get() == MobShadows.ALL && !RequiredMod.SODIUM.installed();
        return lacksTorches ? Component.translatable("litelights.detail.mobs.no_torches") : null;
    }
}
