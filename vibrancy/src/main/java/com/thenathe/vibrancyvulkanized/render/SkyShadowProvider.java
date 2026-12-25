package com.thenathe.vibrancyvulkanized.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.thenathe.litelights.api.ShadowProvider;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/** The sky light counterpart of {@link LightShadowProvider}, see {@code sky_shadow_term.glsl}. */
public interface SkyShadowProvider extends ShadowProvider {
    String getShaderDefine();

    /** What {@link #bind} binds. */
    BindGroupLayout getBindGroupLayout();

    /** What {@link #bindTints} binds. */
    BindGroupLayout getTintLayout();

    /** Whether entities near the camera are among what casts shadows, so that the game's round ones can give way. */
    default boolean hasEntityShadows() {
        return false;
    }

    /**
     * Settles where this frame's shadows are, outside of render passes. {@code skyMatrix} turns directions so that the
     * light comes from -Z and scales the lit area to [-1, 1], the position is the camera's.
     */
    void place(Matrix4fc skyMatrix, double x, double y, double z);

    /**
     * The same for a light whose shadows are to move along with it in every frame. Returns what shaders need for that, or null
     * if this provider only has shadows that jump.
     *
     * @param isTurning whether the light is on the move, rather than where it has been for a while
     */
    default @Nullable Glide placeGliding(LightPath path, float angle, boolean isTurning, double x, double y, double z) {
        place(path.skyMatrix(angle), x, y, z);
        return null;
    }

    /**
     * For a light on the move: what stands still is on two maps side by side, a small step of the light apart, that shadows are
     * blended between.
     *
     * @param toRightMap from positions relative to the camera's block to where they are in the right one of them
     * @param rightShare how much of a shadow comes from that one, 0 while nothing moves
     */
    record Glide(Matrix4fc toRightMap, float rightShare) {
    }

    /** The way that the light takes over the sky. */
    interface LightPath {
        /** The matrix for {@link #place} with the light at an angle, in radians from where it rises. */
        Matrix4fc skyMatrix(float angle);
    }

    /**
     * Settles before the next {@link #place} whether only what colours the light is needed, for when something else has the
     * shadows. Returns whether this provider has that at all.
     */
    default boolean useOnlyTints(boolean onlyTints) {
        return false;
    }

    /** Whether there is anything on the maps that colours the light, once they are drawn. */
    default boolean hasTints() {
        return false;
    }

    /** Draws what was last placed. Before sky light is drawn, outside of render passes. */
    void update(LightFrame frame);

    /** From positions relative to the camera's block to where they are in the map that was last placed. */
    Matrix4fc getShadowMatrix();

    /** Returns the flags that the shader needs. */
    int bind(RenderPass pass);

    /** Binds only what still objects colour the light with, see {@link #useOnlyTints}. */
    void bindTints(RenderPass pass);
}
