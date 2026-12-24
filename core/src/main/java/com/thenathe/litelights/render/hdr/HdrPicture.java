package com.thenathe.litelights.render.hdr;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.lwjgl.system.MemoryStack;

/**
 * The finished picture, HUD and menus included, from the half floats it is drawn in: as HDR10's
 * signal for the screen, or as an ordinary 8-bit picture for screenshots.
 */
public final class HdrPicture {
    private static final int PUSH_BYTES = 16;
    private static final RenderPipeline PIPELINE = PostPipelines.fullScreen("hdr_encode", "hdr_encode",
        PostPipelines.samplers("PictureSampler"), PostPipelines.MAIN_TARGET, PUSH_BYTES).build();

    private static final PostTexture SIGNAL = new PostTexture("HDR10 signal", GpuFormat.RGB10A2_UNORM, 1);
    private static final PostTexture ORDINARY = new PostTexture("picture without HDR", GpuFormat.RGBA8_UNORM, 1);

    private HdrPicture() {
    }

    /** What to show in the window: {@code picture} itself, or its HDR10 signal while HDR is on. */
    public static GpuTextureView forScreen(GpuTextureView picture) {
        if (!HdrOutput.active() || picture.texture().getFormat() != GpuFormat.RGBA16_FLOAT) {
            return picture;
        }
        return draw(picture, SIGNAL, true);
    }

    /** {@code picture} itself, or for a half-float one a copy that readers of 8-bit colours understand. */
    public static GpuTexture forReading(GpuTexture picture) {
        if (picture.getFormat() != GpuFormat.RGBA16_FLOAT) {
            return picture;
        }
        try (GpuTextureView view = RenderSystem.getDevice().createTextureView(picture)) {
            draw(view, ORDINARY, false);
        }
        return ORDINARY.texture();
    }

    /** The last signal sent to the screen; for tests. */
    public static GpuTexture signal() {
        return SIGNAL.texture();
    }

    private static GpuTextureView draw(GpuTextureView picture, PostTexture into, boolean signal) {
        GpuTextureView target = into.ensure(picture.getWidth(0), picture.getHeight(0));
        HdrLevels levels = HdrOutput.levels();
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights HDR output", target, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
            LiteLightsRenderer.get().bindDefaultAndWorldUniforms(pass);
            pass.setUniform("PictureSampler", picture, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(PUSH_BYTES);
            push.putFloat(0, levels.paperWhite()).putFloat(4, levels.peak()).putFloat(8, HdrLevels.KNEE).putFloat(12, signal ? 1.0f : 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
        return target;
    }
}
