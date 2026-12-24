package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.LightShafts;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.frame.FrameClock;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.LiteBindings;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import org.joml.Vector3d;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/**
 * The Ray traced quality of the sunbeams, and the shafts of light around ray traced lamps. At half the resolution
 * each pixel walks its line of sight in a few steps and sends a ray to the sun from each, and two to lamps
 * (post/light_shafts.fsh); the grain this leaves is smoothed over neighbours and frames
 * (post/light_shafts_smooth.fsh) and the result blended onto the level. The rays come from whoever offers
 * {@link LightShafts}. {@link LightRaysPass} draws in its place when there are none, or when this fails.
 */
final class LightShaftsPass {
    private static final int DIVISOR = 2;
    private static final int MARCH_PUSH_BYTES = 64;
    /** Only devices with ray tracing can compile it, so it isn't among {@link LightRaysPass#pipelines()}. */
    private static final RenderPipeline MARCH = PostPipelines.fullScreen("light_shafts", "light_shafts",
        PostPipelines.samplers("DepthSampler"), PostPipelines.HALF_FLOAT, MARCH_PUSH_BYTES).build();
    private static final RenderPipeline SMOOTH = PostPipelines.fullScreen("light_shafts_smooth", "light_shafts_smooth",
        PostPipelines.samplers("ShaftsSampler", "HistorySampler"), PostPipelines.HALF_FLOAT, 16).build();
    private static final RenderPipeline COMPOSITE = PostPipelines.fullScreen("light_shafts_composite", "light_shafts_composite",
        PostPipelines.samplers("ShaftsSampler", "DepthSampler"), PostPipelines.MAIN_TARGET_SCREEN, 16).build();

    private static final int SLICES = 12;
    private static final float LAMP_STRENGTH = 0.02f;
    /** Weight of the new frame: the history holds roughly the last twelve. */
    private static final float NEW_FRAME_WEIGHT = 0.08f;
    /** The noise repeats after this many frames, which keeps its numbers small enough to be exact. */
    private static final int NOISE_FRAMES = 1024;
    /** A camera that moved further than this in one frame was teleported. */
    private static final double CAMERA_JUMP_BLOCKS = 6.0;

    private final PostTexture shafts = new PostTexture("light shafts", GpuFormat.RGBA16_FLOAT, DIVISOR);
    private final PostTexture[] histories = {
        new PostTexture("light shafts history A", GpuFormat.RGBA16_FLOAT, DIVISOR),
        new PostTexture("light shafts history B", GpuFormat.RGBA16_FLOAT, DIVISOR)
    };
    private final Vector4f slices = new Vector4f();
    private final Vector3d lastCamera = new Vector3d();
    private int currentHistory;
    private long lastFrame = Long.MIN_VALUE;
    private Object lastLevel;

    /** Whether the frame that is about to be drawn is to have them, as far as the settings go. */
    static boolean wanted(RenderSettings.Lighting lighting) {
        return lighting.sunbeamQuality() == RenderSettings.SunbeamQuality.RAY_TRACED && RenderFeatureStatus.mayRun(RenderFeature.LIGHT_SHAFTS);
    }

    /**
     * Draws them onto the level. {@code sunStrength} is that of the light the air scatters, 0 without sunbeams.
     * Returns false if there is nothing to send rays through or it failed, and nothing was drawn.
     */
    boolean draw(PostContext context, float sunStrength, float farthest) {
        LightShafts.Source source = LightShafts.source();
        LightShafts.Rays rays = source == null ? null : source.rays();
        if (rays == null) {
            return false;
        }
        long lamps = context.settings().lighting().lampShafts() ? rays.lamps() : 0L;
        if (sunStrength <= 0.0f && lamps == 0L) {
            // Nothing to draw, but nor would the other sunbeams.
            return true;
        }
        try {
            int width = context.width();
            int height = context.height();
            boolean hasHistory = followsOn(context) && histories[currentHistory].width() == Math.max(1, width / DIVISOR)
                && histories[currentHistory].height() == Math.max(1, height / DIVISOR);
            march(context, rays, lamps, sunStrength, farthest);
            smooth(context, hasHistory);
            composite(context);
            lastFrame = FrameClock.frameNumber();
            RenderFeatureStatus.succeeded(RenderFeature.LIGHT_SHAFTS);
            return true;
        } catch (RuntimeException error) {
            lastFrame = Long.MIN_VALUE;
            RenderFeatureStatus.failed(RenderFeature.LIGHT_SHAFTS, error);
            return false;
        }
    }

    private void march(PostContext context, LightShafts.Rays rays, long lamps, float sunStrength, float farthest) {
        GpuTextureView target = shafts.ensure(context.width(), context.height());
        LightRaysPass.spreadSlices(slices, SLICES, farthest);
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights light shafts", target, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MARCH, pass.activeSubpass()));
            context.bindUniforms(pass);
            pass.setUniform(LiteBindings.TRACED_ATLAS, rays.blockAtlas(), PostContext.nearestSampler());
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(MARCH_PUSH_BYTES);
            push.putLong(0, rays.sun());
            push.putLong(8, lamps);
            push.putFloat(16, sunStrength > 0.0f ? slices.x : 0.0f);
            push.putFloat(20, slices.y).putFloat(24, slices.z).putFloat(28, slices.w);
            push.putFloat(32, sunStrength).putFloat(36, LAMP_STRENGTH);
            push.putFloat(40, LightRaysPass.AIR_ASYMMETRY).putFloat(44, LightRaysPass.AIR_ISOTROPIC);
            push.putFloat(48, 1.0f / shafts.width()).putFloat(52, 1.0f / shafts.height());
            push.putFloat(56, FrameClock.frameNumber() % NOISE_FRAMES).putFloat(60, 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    private void smooth(PostContext context, boolean hasHistory) {
        GpuTextureView before = histories[currentHistory].ensure(context.width(), context.height());
        currentHistory = 1 - currentHistory;
        PostTexture next = histories[currentHistory];
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light shafts smoothing", SMOOTH,
                 next.ensure(context.width(), context.height()));
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("ShaftsSampler", shafts.view(), PostContext.nearestSampler());
            pass.setUniform("HistorySampler", before, PostContext.linearSampler());
            ByteBuffer push = stack.malloc(16);
            push.putFloat(0, 1.0f / next.width()).putFloat(4, 1.0f / next.height());
            push.putFloat(8, hasHistory ? 1.0f : 0.0f).putFloat(12, NEW_FRAME_WEIGHT);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    private void composite(PostContext context) {
        PostTexture result = histories[currentHistory];
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light shafts composite", COMPOSITE, context.sceneColor());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("ShaftsSampler", result.view(), PostContext.nearestSampler());
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(16);
            push.putFloat(0, 1.0f / result.width()).putFloat(4, 1.0f / result.height()).putFloat(8, 0.0f).putFloat(12, 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    /** Whether the last frame had them too, from about the same place. Remembers this frame's for the next. */
    private boolean followsOn(PostContext context) {
        FrameState state = context.frame();
        double cameraX = state.cameraBlockX + state.cameraFraction.x;
        double cameraY = state.cameraBlockY + state.cameraFraction.y;
        double cameraZ = state.cameraBlockZ + state.cameraFraction.z;
        Object level = Minecraft.getInstance().level;
        boolean followsOn = level == lastLevel && lastFrame == FrameClock.frameNumber() - 1
            && lastCamera.distance(cameraX, cameraY, cameraZ) < CAMERA_JUMP_BLOCKS;
        lastLevel = level;
        lastCamera.set(cameraX, cameraY, cameraZ);
        return followsOn;
    }

    /** The world was left, which isn't kept. */
    void onWorldLeft() {
        lastLevel = null;
    }

    static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {MARCH, SMOOTH, COMPOSITE};
    }
}
