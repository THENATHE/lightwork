package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.LightReport;
import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.ambient.AmbientLight;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;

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
        return LightingSettings.enabled && LightingSettings.raytracedLightsEnabled;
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
                LightingSettings.raysPerShadow, LightingSettings.smoothRays);
    }

    private static LightReport.MobsByLamps mobsByLamps() {
        boolean castShadows = lampsCastShadows() && LightingSettings.entityShadowsEnabled && LightingSettings.entityShadowsInBlockLight;
        return new LightReport.MobsByLamps(castShadows, RayTracing.hasMobsByLamps(), EntityShadowMaps.getCount(), LightingSettings.entityShadowDistance);
    }
}
