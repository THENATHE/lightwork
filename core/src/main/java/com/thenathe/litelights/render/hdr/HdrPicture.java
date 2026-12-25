package com.thenathe.litelights.render.hdr;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

/**
 * The finished picture, HUD and menus included, from the half floats it is drawn in: as HDR10's
 * signal for the screen, or as an ordinary 8-bit picture for screenshots.
 */
public final class HdrPicture {
    private static final int PUSH_BYTES = 16;
    private static final RenderPipeline PIPELINE = PostPipelines.fullScreen("hdr_encode", "hdr_encode",
        PostPipelines.samplers("PictureSampler"), PostPipelines.MAIN_TARGET, PUSH_BYTES).build();

    private static final GpuFormat SIGNAL_FORMAT = GpuFormat.RGB10A2_UNORM;
    private static final GpuFormat ORDINARY_FORMAT = GpuFormat.RGBA8_UNORM;
    private static final PostTexture SIGNAL = new PostTexture("HDR10 signal", SIGNAL_FORMAT, 1);
    private static final PostTexture ORDINARY = new PostTexture("picture without HDR", ORDINARY_FORMAT, 1);
    private static final Vector4fc BLACK = new Vector4f(0.0f, 0.0f, 0.0f, 1.0f);

    private HdrPicture() {
    }

    /** Compiles the shader for the window's signal, and says whether that worked. No pass may be open. */
    static boolean encoderCompiles() {
        return encoder(SIGNAL_FORMAT) != null;
    }

    /** The pipeline into a texture of {@code format}, or null if its shader doesn't compile. */
    private static @Nullable CompiledRenderPipeline encoder(GpuFormat format) {
        try {
            return RenderSystem.getCompiledPipelineNullable(PIPELINE, PassLayouts.only(PassLayouts.color(format)));
        } catch (RuntimeException failure) {
            LiteLightsClient.LOG.error("Couldn't compile the HDR shader", failure);
            return null;
        }
    }

    /**
     * What to show in the window: {@code picture} itself, or its HDR10 signal while HDR is on. Should there be no
     * shader to make the signal with, one black frame: read as HDR10, the plain picture would be blinding.
     */
    public static GpuTextureView forScreen(GpuTextureView picture) {
        if (!HdrOutput.active() || picture.texture().getFormat() != GpuFormat.RGBA16_FLOAT) {
            return picture;
        }
        GpuTextureView target = SIGNAL.ensure(picture.getWidth(0), picture.getHeight(0));
        CompiledRenderPipeline encoder = encoder(SIGNAL_FORMAT);
        if (encoder == null) {
            HdrOutput.encoderFailed();
            GuardedRenderPass.open(() -> "LiteLights HDR output", target, Optional.of(BLACK)).close();
        } else {
            draw(encoder, picture, target, true);
        }
        return target;
    }

    /** {@code picture} itself, or for a half-float one a copy that readers of 8-bit colours understand. */
    public static GpuTexture forReading(GpuTexture picture) {
        if (picture.getFormat() != GpuFormat.RGBA16_FLOAT) {
            return picture;
        }
        int width = picture.getWidth(0);
        int height = picture.getHeight(0);
        GpuTextureView target = ORDINARY.ensure(width, height);
        CompiledRenderPipeline encoder = encoder(ORDINARY_FORMAT);
        if (encoder == null) {
            // VulkanCommandEncoderMixin converts it, with light over white cut off.
            CommandEncoder commands = RenderSystem.getDevice().createCommandEncoder();
            commands.copyTextureToTexture(picture, ORDINARY.texture(), 0, 0, 0, 0, 0, width, height);
        } else {
            try (GpuTextureView view = RenderSystem.getDevice().createTextureView(picture)) {
                draw(encoder, view, target, false);
            }
        }
        return ORDINARY.texture();
    }

    /** The last signal sent to the screen; for tests. */
    public static GpuTexture signal() {
        return SIGNAL.texture();
    }

    private static void draw(CompiledRenderPipeline encoder, GpuTextureView picture, GpuTextureView target, boolean signal) {
        HdrLevels levels = HdrOutput.levels();
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights HDR output", target, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(encoder);
            LiteLightsRenderer.get().bindDefaultAndWorldUniforms(pass);
            pass.setUniform("PictureSampler", picture, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(PUSH_BYTES);
            push.putFloat(0, levels.paperWhite()).putFloat(4, levels.peak()).putFloat(8, HdrLevels.KNEE).putFloat(12, signal ? 1.0f : 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }
}
