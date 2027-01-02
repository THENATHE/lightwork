package com.thenathe.lightwork.render.pipeline;

import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.config.Feature;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/**
 * "Coarser land in the dark": faces of blocks that show next to nothing of their texture are worked out once for every two by
 * two pixels. The land's vertex shaders decide it, by how light it is there and how much the fog leaves (shading_rate.glsl).
 * Only for Sodium's land without holes, as the edge of a hole is where the texture is. Far land gained nothing by it.
 */
public final class LandShading {
    static final String SWITCH = "LIGHTWORK_SHADING_RATE";
    /** What a face shows less than counts as next to nothing, of 1 for full light in clear air. For tests, another number. */
    private static final float LEAST_SHOWN = Float.parseFloat(System.getProperty("lightwork.debug.coarseLand", "0.5"));

    private LandShading() {
    }

    public static void register() {
        ReloadDefines.register(LightworkMod.id("shading_rate.glsl"), SWITCH, CoarseShading::isAvailableByFace);
        CoarseShading.useByFace("sodium:pipeline/terrain_solid");
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (!CoarseShading.isAvailableByFace()) {
                LightworkClient.LOG.info("Land in the dark stays at full resolution: {}", CoarseShading.byFaceUnavailableReason());
                Feature.of("coarse_land").markUnavailable("lightwork.unavailable.needs_coarse_shading");
            }
        });
    }

    /** For LightworkFeatureValuesB.w. Nothing is below 0. */
    public static float leastShown() {
        return LightworkOptions.COARSE_LAND.get() ? LEAST_SHOWN : 0.0f;
    }
}
