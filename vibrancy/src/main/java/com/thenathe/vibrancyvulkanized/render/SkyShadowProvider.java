package com.thenathe.vibrancyvulkanized.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.ShadowProvider;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/** The sky light counterpart of {@link LightShadowProvider}, see {@code sky_shadow_term.glsl}. */
public interface SkyShadowProvider extends ShadowProvider {
    String getShaderDefine();

    /**
     * What {@link #bind} binds. With {@code isShared} the world has these shadows already, see
     * {@link com.thenathe.litelights.api.SunShadows}, and only what colours the light is left.
     */
    BindGroupLayout getBindGroupLayout(boolean isShared);

    /** Whether entities near the camera are among what casts shadows, so that the game's round ones can give way. */
    default boolean hasEntityShadows() {
        return false;
    }

    /**
     * Settles where this frame's shadows are, outside of render passes. {@code skyMatrix} turns directions so that the
     * light comes from -Z and scales the lit area to [-1, 1], the position is the camera's.
     */
    void place(Matrix4fc skyMatrix, double x, double y, double z);

    /** Draws what was last placed. Before sky light is drawn, outside of render passes. */
    void update(LightFrame frame);

    /** From positions relative to the camera's block to where they are in the map that was last placed. */
    Matrix4fc getShadowMatrix();

    /** The map of what stands still. Exists once it was placed. */
    GpuTextureView getSolidDepth();

    /** The map of entities, or null if they cast no shadows. */
    @Nullable GpuTextureView getEntityDepth();

    /** Returns the flags that the shader needs. */
    int bind(RenderPass pass, boolean isShared);
}
