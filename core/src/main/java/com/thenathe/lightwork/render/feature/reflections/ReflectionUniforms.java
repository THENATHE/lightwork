package com.thenathe.lightwork.render.feature.reflections;

import com.mojang.blaze3d.buffers.Std140Builder;
import org.joml.Vector4f;
import org.joml.Vector4i;

/**
 * The end of the LightworkWater block, for the kinds of reflections other than Current. The order must match
 * shaders/include/water/uniforms.glsl. While the kind is Current nothing reads it.
 */
public final class ReflectionUniforms {
    /** Mirrors in puddles, glass and smooth blocks as well. */
    static final int ON_SMOOTH = 1;

    /** x the switches above, y the steps over the screen, z the width of a tile in pixels, w unused. */
    final Vector4i flags = new Vector4i();
    /** x the clouds' height over the camera, y their opacity, zw unused. */
    final Vector4f clouds = new Vector4f();
    final Vector4f cloudColour = new Vector4f();
    /** xy an address, zw unused. */
    final Vector4i rays = new Vector4i();

    public void write(Std140Builder builder) {
        builder.putIVec4(flags).putVec4(clouds).putVec4(cloudColour).putIVec4(rays);
    }

    void clear() {
        flags.zero();
        clouds.zero();
        cloudColour.zero();
        rays.zero();
    }
}
