package com.thenathe.litelights.api;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * A way of finding out what the sun and moon light near the camera, offered to {@link SunLight}. Core asks the one the
 * lighting mode names for its shadows before each level is drawn, and gives them to every shader that wants to know
 * whether a point is in the sun: they all go through {@code lite_shadow_visibility} in {@code litelights:shadow.glsl}
 * and never see which method answered. Past the reach of these shadows, and wherever there are none, the kept sun map
 * takes over.
 */
public interface SunShadows extends ShadowProvider {
    /**
     * This frame's shadows, or null when there are none. On the render thread outside of render passes, before the level
     * is drawn; the maps themselves may be drawn later, up to when the level's first pass begins.
     */
    @Nullable Placed place(Placement placement);

    /** From core when it can't draw with what {@link #place} gave it, which is only possible for rays: their shaders didn't compile. */
    default void failed(Throwable problem) {
    }

    /**
     * What the shadows are for.
     *
     * @param sunAngle  radians, as the sky renderer uses them, 0 at noon
     * @param isMoon    whether it is the moon that lights the world
     * @param x         where the camera is
     * @param reach     how far from the camera shadows are wanted, in blocks
     */
    record Placement(float sunAngle, boolean isMoon, double x, double y, double z, int reach) {
    }

    /**
     * Two maps around the camera with one matrix. Their depth is reversed, 1 being closest to the light, and both the
     * position on the map and the depth go through {@code litelights:sun_fisheye.glsl} after the matrix.
     *
     * @param solid       what stands still
     * @param moving      mobs and other things that move, or null when there are none
     * @param toMap       from positions relative to the camera to -1..1, before the fisheye
     * @param toLight     the direction of the light, normalised
     * @param light       the colour of the light that is added to what the sun reaches, black when nothing is added
     * @param halfWidth   how many blocks the maps reach from their centre
     * @param rays        what shaders send rays with instead of asking the maps, or null when there are only the maps
     */
    record Placed(GpuTextureView solid, @Nullable GpuTextureView moving, Matrix4fc toMap, Vector3fc toLight, Vector3fc light, float halfWidth,
                  @Nullable Rays rays) {
        public Placed(GpuTextureView solid, @Nullable GpuTextureView moving, Matrix4fc toMap, Vector3fc toLight, Vector3fc light, float halfWidth) {
            this(solid, moving, toMap, toLight, light, halfWidth, null);
        }

        public Placed withRays(@Nullable Rays rays) {
            return new Placed(solid, moving, toMap, toLight, light, halfWidth, rays);
        }
    }

    /**
     * What the shaders need for rays. The maps are still there beside it: they take over where the ray traced scene ends,
     * and for all of a frame in which it isn't ready.
     *
     * @param address     where the {@code TracedSun} of {@code vibrancy:traced_sun.glsl} is on the graphics card. What is in it
     *                    may be written after this was given out, up to when the level's first pass begins
     * @param blockAtlas  how much light each texel of the block textures lets through
     */
    record Rays(long address, GpuTextureView blockAtlas) {
    }
}
