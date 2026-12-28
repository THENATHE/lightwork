package com.thenathe.litelights.render.gridrays;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.LiteLightsOptions.EffectResolution;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowEdges;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.frame.FrameFlags;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPass;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The sun's and the moon's grid rays, sent once the level is drawn (include/shadow_mask.glsl). A pass goes through
 * every pixel on screen: it sends the ray of the surface that the depth has there, or keeps what the frame before
 * found for the same place, and the next frame's surfaces read that picture in place of sending their own ray.
 *
 * <p>It runs for Reuse last frame, and always where Soften shadow edges is on Blur, which blurs the picture across
 * the screen before the level reads it, or where Sun shadow resolution asks for a picture smaller than the screen.
 * Shadow refresh says how much of the screen sends new rays in a frame ({@link RefreshPace}).
 *
 * <p>With ray traced shadows and Grid rays first, a hardware ray follows where a mob's box is in the way, for the mob as
 * it is drawn. So Soften shadow edges, Reuse last frame and Shadow refresh do for its shadow what they do for a block's.
 *
 * <p>Only the sun and moon. Vibrancy keeps such a picture for the lamps (LampMaskPass).
 */
public final class ShadowMaskPass implements PostPass {
    private static final Logger LOGGER = LoggerFactory.getLogger("LiteLights");

    /** Pixels along the side of a square. Pixels are shaded in groups about this large, and a group is as slow as its slowest pixel. */
    private static final int SQUARE = GridRays.Refresh.SQUARE;

    /** Blocks of blur to each side everywhere: about a texel of a 16 pixel texture. */
    private static final float SOFT_EDGE = 0.07f;
    /** Blocks of blur for each block between a shadow and what casts it: a sun a few times its real width. */
    private static final float GROWTH = 0.035f;
    private static final float WIDEST = 0.75f;
    /** Of the screen. The blur reads six neighbours to each side, so wider than this they would be too far apart to look smooth. */
    private static final float MOST_PIXELS = 24.0f;

    private static final RenderPipeline RAYS = PostPipelines.fullScreen("shadow_mask", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, 64).build();
    /** The same with hardware rays past mobs. Only devices with ray tracing can compile it, so it isn't among {@link #pipelines()}. */
    private static final RenderPipeline TRACED_RAYS = PostPipelines.fullScreen("shadow_mask_traced", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, 64)
        .withShaderDefine("LITE_TRACED_SUN").build();
    private static final RenderPipeline BLUR = PostPipelines.fullScreen("shadow_mask_blur", "shadow_mask_blur",
        PostPipelines.samplers("MaskSampler"), PostPipelines.HALF_FLOAT, 16).build();

    /** What the rays found in this frame and in the one before: one is read while the other is drawn. */
    private final PostTexture[] found = {
        new PostTexture("grid shadows A", GpuFormat.RGBA16_FLOAT, 1),
        new PostTexture("grid shadows B", GpuFormat.RGBA16_FLOAT, 1)
    };
    private final PostTexture across = new PostTexture("grid shadows blurred across", GpuFormat.RGBA16_FLOAT, 1);
    /** The blurred picture of this frame and of the one before: the level reads one while the other is drawn. */
    private final PostTexture[] blurred = {
        new PostTexture("soft grid shadows A", GpuFormat.RGBA16_FLOAT, 1),
        new PostTexture("soft grid shadows B", GpuFormat.RGBA16_FLOAT, 1)
    };
    private final RefreshPace pace = new RefreshPace();
    private final RecentChanges changes = new RecentChanges();
    private int latest;
    private boolean hasPicture;
    private boolean isBlurred;
    private boolean hasTracedMobs;
    private boolean failed;
    private boolean tracingFailed;

    /** Whether the rays are sent once the level is drawn: Reuse last frame, soft edges from a blur, or fewer rays than pixels. */
    public static boolean wanted() {
        return LiteLightsOptions.REUSE_LAST_FRAME.on() || blurs() || LiteLightsOptions.SUN_SHADOW_RESOLUTION.get() != EffectResolution.FULL;
    }

    private static boolean blurs() {
        return LiteLightsOptions.SHADOW_EDGES.get() == ShadowEdges.BLUR;
    }

    /**
     * What the last frame's rays found, for the level to read, or null if there is nothing: no row asks for it, or grid
     * rays weren't in use. Read by where a place was on screen, so one from before the window changed its size still fits.
     */
    public @Nullable GpuTextureView picture() {
        PostTexture picture = (isBlurred ? blurred : found)[latest];
        return hasPicture && picture.isOpen() && wanted() ? picture.view() : null;
    }

    /** Whether the shadows of mobs in {@link #picture} are from hardware rays, where the sun has these. */
    public boolean hasTracedMobs() {
        return hasTracedMobs;
    }

    /** After a change of world or a jump of the camera, when last frame's picture is of somewhere else. */
    public void forget() {
        hasPicture = false;
        changes.clear();
    }

    /** A block that casts another shadow than before, or none any more. */
    public void blockChanged(int blockX, int blockY, int blockZ) {
        changes.add(blockX, blockY, blockZ);
    }

    /** What a module that keeps the answers of lamps' rays goes by in the frame that is being set up. */
    public GridRays.Refresh refreshOfLamps(int cameraBlockX, int cameraBlockY, int cameraBlockZ) {
        float[] changed = changes.ball(cameraBlockX, cameraBlockY, cameraBlockZ);
        return new GridRays.Refresh(pace.lampTurn(), pace.framesForAll(), changed[0], changed[1], changed[2], changed[3]);
    }

    @Override
    public void draw(PostContext context) {
        FrameState frame = context.frame();
        boolean sunCasts = frame.gridRays != 0L && (frame.featureFlags & FrameFlags.FEATURE_SHADOWS) != 0;
        pace.frame(LiteLightsOptions.SHADOW_REFRESH.get());
        if (!wanted() || !sunCasts || failed) {
            hasPicture = false;
            changes.endFrame(pace.framesForAll());
            return;
        }
        try {
            EffectResolution resolution = LiteLightsOptions.SUN_SHADOW_RESOLUTION.get();
            int width = resolution.of(context.width());
            int height = resolution.of(context.height());
            PostTexture before = found[latest];
            boolean hasBefore = hasPicture && before.isOpen() && before.width() == width && before.height() == height;
            int next = 1 - latest;
            boolean blurs = blurs();
            GpuTextureView beforeView = hasBefore ? before.view() : context.sceneDepth();
            int turn = hasBefore ? pace.turn() : -1;
            GpuTextureView target = found[next].ensure(width, height);
            boolean traces = tracesMobs();
            drawRays(context, target, beforeView, turn, blurs, resolution);
            if (blurs) {
                drawBlur(context, target, across.ensure(width, height), 1.0f / width, 0.0f, resolution);
                drawBlur(context, across.view(), blurred[next].ensure(width, height), 0.0f, 1.0f / height, resolution);
            }
            hasTracedMobs = traces;
            latest = next;
            hasPicture = true;
            isBlurred = blurs;
        } catch (RuntimeException problem) {
            hasPicture = false;
            if (tracesMobs()) {
                tracingFailed = true;
                LOGGER.error("Lightwork: shadows of mobs are not softened with ray tracing until the game restarts, their pass failed", problem);
            } else {
                failed = true;
                LOGGER.error("Lightwork: shadow rays are sent by every surface itself until the game restarts, their pass failed", problem);
            }
        }
        changes.endFrame(pace.framesForAll());
    }

    private boolean tracesMobs() {
        return !tracingFailed && LightOptions.GRID_FIRST.on() && LiteLightsRenderer.get().sunHasRays();
    }

    private void drawRays(PostContext context, GpuTextureView target, GpuTextureView before, int turn, boolean blurs,
                          EffectResolution resolution) {
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights shadow rays", tracesMobs() ? TRACED_RAYS : RAYS, target);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            pass.setUniform("BeforeSampler", before, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(64);
            push.putInt(0, turn);
            push.putInt(4, pace.framesForAll());
            push.putInt(8, SQUARE);
            push.putInt(12, 0);
            push.putFloat(16, blurs ? SOFT_EDGE : 0.0f);
            push.putFloat(20, blurs ? GROWTH : 0.0f);
            push.putFloat(24, blurs ? WIDEST : 0.0f);
            push.putFloat(28, blurs ? MOST_PIXELS / resolution.divisor() : 0.0f);
            push.putFloat(32, pixelsToABlock(context) / resolution.divisor());
            push.putFloat(36, 0.0f);
            push.putFloat(40, 0.0f);
            push.putFloat(44, 0.0f);
            changes.write(push, 48, context.frame());
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    /** How many pixels a block is wide one block in front of the camera. */
    static float pixelsToABlock(PostContext context) {
        // The view only turns, so the second row is as long as the projection's own: the cotangent of half the
        // angle of view from top to bottom.
        Matrix4f view = context.frame().viewProjection;
        return (float) Math.sqrt(view.m01() * view.m01() + view.m11() * view.m11() + view.m21() * view.m21()) * context.height() * 0.5f;
    }

    private static void drawBlur(PostContext context, GpuTextureView from, GpuTextureView target, float stepX, float stepY,
                                 EffectResolution resolution) {
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights shadow blur", BLUR, target);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("MaskSampler", from, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(16);
            push.putFloat(0, stepX);
            push.putFloat(4, stepY);
            push.putFloat(8, MOST_PIXELS / resolution.divisor());
            push.putFloat(12, 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    public static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {RAYS, BLUR};
    }
}
