package com.thenathe.lightwork.lighting.ambient;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.lighting.GlobalIllumination;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.config.HardwareRayTracing;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.rt.LightSources;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Global illumination with hardware ray tracing. The light on surfaces near the camera comes from rays through the real
 * terrain, see {@code TracedSurfaces}. Everything else, which is what is further away, plants and other shapes without
 * straight sides, and all that isn't ready yet, keeps the light of the volume. Where rays can't be used at all that is
 * everything, so that it looks like "On".
 */
public final class TracedIllumination {
    /** What the terrain shader needs. */
    record Light(GpuTextureView texture, long table) {
    }

    private static Light light;

    private TracedIllumination() {
    }

    /** Null while the light of the volume has to do. */
    static Light light() {
        return light;
    }

    /** Outside of render passes, after the structure for rays was brought up to date. {@code isVisible} is asked for sections. */
    static void update(LightFrame frame, LightSources sources, LongPredicate isVisible) {
        var scene = RayTracing.getIlluminationScene();

        if (scene == null) {
            stop();
            return;
        }

        try {
            var camera = new BlockPos(frame.camera.intX, frame.camera.intY, frame.camera.intZ);
            scene.updateSurfaces(camera, sources, isVisible, (tracer, isLightChanging) -> EntityIllumination.update(frame, tracer, isLightChanging));
            EntityIllumination.setTexture(scene.getEntityLight());

            GpuTextureView surfaceLight = scene.getSurfaceLight();
            light = surfaceLight == null ? null : new Light(surfaceLight, scene.getSurfaceTable());
        } catch (Throwable problem) {
            RayTracing.fail(problem);
            stop();
        }
    }

    static void stop() {
        light = null;
        EntityIllumination.setTexture(null);
    }
}
