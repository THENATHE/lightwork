package com.thenathe.litelights.render.pipeline;

import com.thenathe.headroom.vulkan.CoarseShading;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.LiteLightsMod;
import com.thenathe.litelights.config.Feature;
import com.thenathe.litelights.config.LiteLightsOptions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/**
 * "Coarser land in the dark": faces of blocks that show next to nothing of their texture are worked out once for every two by
 * two pixels. The land's vertex shaders decide it, by how light it is there and how much the fog leaves (shading_rate.glsl).
 * Only for Sodium's land without holes, as the edge of a hole is where the texture is. Far land gained nothing by it.
 */
public final class LandShading {
    static final String SWITCH = "LITE_SHADING_RATE";
    /** What a face shows less than counts as next to nothing, of 1 for full light in clear air. For tests, another number. */
    private static final float LEAST_SHOWN = Float.parseFloat(System.getProperty("litelights.debug.coarseLand", "0.5"));

    private LandShading() {
    }

    public static void register() {
        ReloadDefines.register(LiteLightsMod.id("shading_rate.glsl"), SWITCH, CoarseShading::isAvailableByFace);
        CoarseShading.useByFace("sodium:pipeline/terrain_solid");
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (!CoarseShading.isAvailableByFace()) {
                LiteLightsClient.LOG.info("Land in the dark stays at full resolution: {}", CoarseShading.byFaceUnavailableReason());
                Feature.of("coarse_land").markUnavailable("litelights.unavailable.needs_coarse_shading");
            }
        });
    }

    /** For LiteFeatureValuesB.w. Nothing is below 0. */
    public static float leastShown() {
        return LiteLightsOptions.COARSE_LAND.get() ? LEAST_SHOWN : 0.0f;
    }
}
