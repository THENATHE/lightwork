package com.thenathe.lightwork.api;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * What the sun and moon have beyond Lightwork's kept sun map, offered to {@link SunLight}: the light they add to what they reach,
 * and rays that find out where that is. Core asks the one the lighting mode names before each level is drawn. It has the light added
 * as the world is drawn, and gives the rays to every shader that wants to know whether a point is in the sun: they all go through
 * {@code lightwork_shadow_visibility} in {@code lightwork:shadow.glsl} and never see what answered. Past the reach of rays, and wherever
 * there are none, the kept sun map does.
 */
public interface SunShadows extends ShadowProvider {
    /**
     * The light that this sun adds in this frame, or null while there is none. On the render thread outside of render passes,
     * before the level is drawn.
     */
    @Nullable AddedLight addedLight(Placement placement);

    /**
     * Whether its rays answer for everything as far as shadows reach, those of mobs included. Core then neither draws nor keeps
     * shadow maps of its own, not even for a frame in which {@link #addedLight} has no rays yet.
     */
    default boolean replacesMaps() {
        return false;
    }

    /** From core when it can't draw with the rays of {@link #addedLight}: their shaders didn't compile. */
    default void failed(Throwable problem) {
    }

    /**
     * What the light is for.
     *
     * @param sunAngle  radians, as the sky renderer uses them, 0 at noon
     * @param isMoon    whether it is the moon that lights the world
     * @param x         where the camera is
     * @param reach     how far from the camera shadows are wanted, in blocks
     * @param glides    whether shadows are to move evenly with the light, instead of in steps
     */
    record Placement(float sunAngle, boolean isMoon, double x, double y, double z, int reach, boolean glides) {
    }

    /**
     * @param color     how much light it adds to a white surface that faces it, black when nothing is added
     * @param onMobs    whether mobs and other things that move get it
     * @param onGlass   whether glass, water and other surfaces that can be looked through get it
     * @param rays      what shaders send rays with instead of asking the kept map, or null when there is only the map
     */
    record AddedLight(Vector3fc color, boolean onMobs, boolean onGlass, @Nullable Rays rays) {
        public AddedLight withRays(Rays rays) {
            return new AddedLight(color, onMobs, onGlass, rays);
        }
    }

    /**
     * What the shaders need for rays. Unless they {@linkplain #replacesMaps replace} it, the kept map is still there beside it:
     * it takes over where the ray traced scene ends, and for all of a frame in which it isn't ready.
     *
     * @param address     where the {@code TracedSun} of {@code lightwork:traced_sun.glsl} is on the graphics card. What is in it
     *                    may be written after this was given out, up to when the level's first pass begins
     * @param blockAtlas  how much light each texel of the block textures lets through
     * @param toLight     the direction that they are sent in, which everything in the world is then lit from
     */
    record Rays(long address, GpuTextureView blockAtlas, Vector3fc toLight) {
    }
}
