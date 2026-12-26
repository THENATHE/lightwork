package com.thenathe.vibrancyvulkanized.render;

import com.thenathe.litelights.api.LightReport;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.ambient.AmbientLight;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLights;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import net.typho.vibrancy.SkyLight;
import net.typho.vibrancy.storage.RaytracedLight;

/** Puts together what core shows on the debug screen, from what each part goes by when it draws. */
public final class LightReports {
    private LightReports() {
    }

    public static LightReport read() {
        LightReport.Rays rays = new LightReport.Rays(RayTracing.sceneState(), RayTracing.sunAddress() != 0L, RayTracing.sunReach(),
                RayTracing.getSunFailure() != null, RayTracing.getMobFailure() != null);
        return new LightReport(rays, lamps(), mobsByLamps(), RayTracing.hasAllMobsInSun(), DynamicLights.report(),
                AmbientLight.report(), SurfaceShading.report(), SkyLight.isRendered());
    }

    private static boolean lampsCastShadows() {
        return VibrancySettings.enabled && VibrancySettings.raytracedLightsEnabled;
    }

    private static LightReport.Lamps lamps() {
        int traced = 0;
        int mapped = 0;

        for (RaytracedLight light : BlockLightRenderer.getVisible()) {
            if (BlockLightRenderer.isTraced(light)) {
                traced++;
            }

            if (BlockLightRenderer.getShadowMaps().isReady(light)) {
                mapped++;
            }
        }

        boolean areByRays = BlockLightRenderer.getShadows().method() == ShadowMethod.RAYS;
        return new LightReport.Lamps(lampsCastShadows(), areByRays, BlockLightRenderer.getVisible().size(), traced, mapped,
                VibrancySettings.raysPerShadow, VibrancySettings.smoothRays);
    }

    private static LightReport.MobsByLamps mobsByLamps() {
        boolean castShadows = lampsCastShadows() && VibrancySettings.entityShadowsEnabled && VibrancySettings.entityShadowsInBlockLight;
        return new LightReport.MobsByLamps(castShadows, RayTracing.hasMobsByLamps(), EntityShadowMaps.getCount(), VibrancySettings.entityShadowDistance);
    }
}
