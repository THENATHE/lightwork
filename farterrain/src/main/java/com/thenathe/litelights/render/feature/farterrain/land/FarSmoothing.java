package com.thenathe.litelights.render.feature.farterrain.land;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.LiteLightsApi;
import com.thenathe.litelights.api.LiteLightsMod;
import com.thenathe.litelights.api.RenderPasses;
import com.thenathe.litelights.api.ScreenTexture;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

/**
 * Smooths far land whose blocks are about as small as a pixel (shaders/farterrain/far_smooth.fsh), so it doesn't sparkle as the
 * view moves: one full-screen draw over a copy of the target, once the far water is in it. It goes by how large the blocks are on
 * the screen, so land seen through a spyglass stays as it is, and nothing is drawn where no block is small enough.
 */
final class FarSmoothing implements AutoCloseable {
    /** From this many pixels to a block up nothing is smoothed (far_smooth.fsh). */
    static final float LARGE_BLOCK = 3.0f;
    /**
     * Past the level distance blocks double in size each time the distance does, so they stay between the width they have
     * there and half of it. This share of it is taken for all of them.
     */
    private static final float SHARE_PAST_LEVEL_DISTANCE = 0.7f;
    private static final int CONSTANT_BYTES = 16;
    private static final String[] SAMPLERS = {"SceneColor", "SceneDepth"};
    private static final ColorTargetState COLOUR_AND_ALPHA = new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL);

    static final RenderPipeline PIPELINE = pipeline();

    private final ScreenTexture copy = LiteLightsApi.passes().pictureTexture("far smoothing copy");

    private static RenderPipeline pipeline() {
        RenderPasses passes = LiteLightsApi.passes();
        return passes.fullScreenPipeline("far_smooth", LiteLightsMod.id("farterrain/far_smooth"), passes.samplers(SAMPLERS), COLOUR_AND_ALPHA,
            CONSTANT_BYTES).build();
    }

    /** How many pixels a block spans one block away, in a picture this high. */
    static float pixelsOneBlockAway(Matrix4fc viewProjection, int height) {
        // The length of the matrix's second row is the projection's scale, as the view only turns things.
        return (float) Math.sqrt(viewProjection.m01() * viewProjection.m01() + viewProjection.m11() * viewProjection.m11()
            + viewProjection.m21() * viewProjection.m21()) * height * 0.5f;
    }

    /** The fewest pixels a block of far land spans, where single blocks reach out to the level distance. */
    static float fewestPixels(float pixelsOneBlockAway, float levelDistance) {
        return pixelsOneBlockAway * SHARE_PAST_LEVEL_DISTANCE / levelDistance;
    }

    /** Draws into the target. Call with no render pass open; far land starts landFrom blocks across from the camera and ends at farDistance. */
    void draw(RenderTarget target, Matrix4fc viewProjection, float landFrom, float levelDistance, float farDistance) {
        GpuTexture colorTexture = target.getColorTexture();
        GpuTextureView colorView = target.getColorTextureView();
        GpuTextureView depthView = target.getDepthTextureView();
        if (colorTexture == null || colorView == null || depthView == null || levelDistance <= 0.0f) {
            return;
        }
        int width = colorTexture.getWidth(0);
        int height = colorTexture.getHeight(0);
        float pixelsOneBlockAway = pixelsOneBlockAway(viewProjection, height);
        float fewestPixels = fewestPixels(pixelsOneBlockAway, levelDistance);
        if (Math.max(pixelsOneBlockAway / farDistance, fewestPixels) >= LARGE_BLOCK) {
            return;
        }
        GpuTextureView copyView = copy.ensure(width, height);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(colorTexture, copy.texture(), 0, 0, 0, 0, 0, width, height);
        RenderPasses passes = LiteLightsApi.passes();
        try (RenderPass pass = passes.open(() -> "LiteLights far terrain smoothing", colorView, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsApi.frame().bindWorldUniforms(pass);
            pass.setUniform("SceneColor", copyView, passes.nearestSampler());
            pass.setUniform("SceneDepth", depthView, passes.nearestSampler());
            ByteBuffer constants = stack.malloc(CONSTANT_BYTES);
            constants.putFloat(0, landFrom).putFloat(4, pixelsOneBlockAway).putFloat(8, fewestPixels).putFloat(12, 0.0f);
            pass.pushConstants(constants);
            pass.draw(3, 1, 0, 0);
        }
    }

    @Override
    public void close() {
        copy.close();
    }
}
