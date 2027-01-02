package com.thenathe.litelights.render.gridrays;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.LightingPlan;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.LiteLightsOptions.EffectResolution;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowEdges;
import com.thenathe.litelights.config.OptionValues;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.feature.upscale.WorldScale;
import com.thenathe.litelights.render.frame.FrameFlags;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.pipeline.PipelineRecipe;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPass;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.stream.Stream;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The sun's and the moon's grid rays, sent once the level is drawn (include/shadow_mask.glsl). A pass goes through
 * every pixel on screen: it sends the ray of the surface that the depth has there, or keeps what the frame before
 * found for the same place, and the next frame's surfaces read that picture in place of sending their own ray.
 *
 * <p>Far away, where a pixel covers several texels of a block, its answer is what the rays of many frames to all of that
 * have found together. One alone would say something else whenever the sun, the wind or an upscaler moves it by a hair.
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

    // These four are for a Shadow blur reach of 100%, which all of them follow.
    /** Blocks of blur to each side everywhere: about a texel of a 16 pixel texture. */
    private static final float SOFT_EDGE = 0.07f;
    /** Blocks of blur for each block between a shadow and what casts it: a sun a few times its real width. */
    private static final float GROWTH = 0.035f;
    private static final float WIDEST = 0.75f;
    /** Of the screen. The blur reads six neighbours to each side however wide it is, and the wider, the more its steps show. */
    private static final float MOST_PIXELS = 24.0f;

    /** Radians, about 0.06 degrees: the sun goes through 0.3 in a second. */
    private static final float LIGHT_JUMP = 0.001f;

    private static final int PUSH_BYTES = 48 + 16 * RecentChanges.BALLS;

    private static final RenderPipeline RAYS = PostPipelines.fullScreen("shadow_mask", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, PUSH_BYTES).build();
    /** For a picture that goes by the window's size ({@link PixelsToOne}). */
    private static final RenderPipeline UNEVEN_RAYS = PostPipelines.fullScreen("shadow_mask_uneven", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, PUSH_BYTES)
        .withShaderDefine("LITE_UNEVEN_PICTURE").build();
    /** The same with hardware rays past mobs. Only devices with ray tracing can compile it, so it isn't among {@link #pipelines()}. */
    private static final RenderPipeline TRACED_RAYS = PostPipelines.fullScreen("shadow_mask_traced", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, PUSH_BYTES)
        .withShaderDefine("LITE_TRACED_SUN").build();
    private static final RenderPipeline UNEVEN_TRACED_RAYS = PostPipelines.fullScreen("shadow_mask_uneven_traced", "shadow_mask",
        PostPipelines.samplers("DepthSampler", "BeforeSampler"), PostPipelines.HALF_FLOAT, PUSH_BYTES)
        .withShaderDefine("LITE_TRACED_SUN").withShaderDefine("LITE_UNEVEN_PICTURE").build();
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
    private final Vector4f lastLight = new Vector4f();
    private final RefreshPace pace = new RefreshPace();
    private final RecentChanges changes = new RecentChanges();
    private int latest;
    private int frames;
    private boolean hasPicture;
    private boolean isBlurred;
    private boolean hasTracedMobs;
    private boolean failed;
    private boolean tracingFailed;

    /** Whether the rays are sent once the level is drawn: Reuse last frame, soft edges from a blur, or fewer rays than pixels. */
    public static boolean wanted() {
        return LiteLightsOptions.REUSE_LAST_FRAME.on() || blurs() || LiteLightsOptions.SUN_SHADOW_RESOLUTION.get() != EffectResolution.FULL;
    }

    /** What the sun's rays are sent and blurred with, to compile it while the world loads. */
    public static List<PipelineRecipe> recipes() {
        if (!LightingPlan.anySun(OptionValues.LIVE) || !wanted()) {
            return List.of();
        }
        RenderPipeline rays = LiteLightsOptions.SUN_RESOLUTION_BY_WINDOW.on() ? UNEVEN_RAYS : RAYS;
        return (blurs() ? Stream.of(rays, BLUR) : Stream.of(rays)).map(pipeline -> new PipelineRecipe(pipeline, PassLayouts.precompile(pipeline))).toList();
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
            WorldScale.Drawn drawn = WorldScale.get().lastLevel();
            if (drawn != null && LiteLightsOptions.SUN_RESOLUTION_BY_WINDOW.on()) {
                width = resolution.of(context.width(), drawn.windowWidth());
                height = resolution.of(context.height(), drawn.windowHeight());
            }
            PixelsToOne pixels = PixelsToOne.of(context, width, height, resolution);
            PostTexture before = found[latest];
            boolean hasBefore = hasPicture && before.isOpen() && before.width() == width && before.height() == height;
            int next = 1 - latest;
            boolean blurs = blurs();
            GpuTextureView beforeView = hasBefore ? before.view() : context.sceneDepth();
            // far away the answers of two seconds are put together, which are of no use once the sun has jumped
            int turn = hasBefore && !lightJumped(frame.shadowLightDirection) ? pace.turn() : -1;
            GpuTextureView target = found[next].ensure(width, height);
            boolean traces = tracesMobs();
            drawRays(context, target, beforeView, turn, blurs, pixels);
            if (blurs) {
                drawBlur(context, target, across.ensure(width, height), 1.0f / width, 0.0f, pixels);
                drawBlur(context, across.view(), blurred[next].ensure(width, height), 0.0f, 1.0f / height, pixels);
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

    /** Whether the sun or moon has gone further since the last picture than it does by itself, even at ten frames a second. */
    private boolean lightJumped(Vector4f light) {
        boolean hasJumped = hasJumped(lastLight, light);
        lastLight.set(light);
        return hasJumped;
    }

    static boolean hasJumped(Vector4f before, Vector4f now) {
        float x = now.x - before.x;
        float y = now.y - before.y;
        float z = now.z - before.z;
        return x * x + y * y + z * z > LIGHT_JUMP * LIGHT_JUMP;
    }

    /**
     * How many pixels of the screen lie side by side in one of the picture, across and down. Where they are not the
     * resolution's own, which are whole, no pixel of the screen is at the same place in each of the picture's.
     */
    private record PixelsToOne(float across, float down, boolean isUneven) {
        static PixelsToOne of(PostContext context, int width, int height, EffectResolution resolution) {
            if (width == resolution.of(context.width()) && height == resolution.of(context.height())) {
                return new PixelsToOne(resolution.divisor(), resolution.divisor(), false);
            }
            return new PixelsToOne((float) context.width() / width, (float) context.height() / height, width < context.width());
        }
    }

    private boolean tracesMobs() {
        return !tracingFailed && LightOptions.GRID_FIRST.on() && LiteLightsRenderer.get().sunHasRays();
    }

    private RenderPipeline rays(boolean isUneven) {
        if (tracesMobs()) {
            return isUneven ? UNEVEN_TRACED_RAYS : TRACED_RAYS;
        }
        return isUneven ? UNEVEN_RAYS : RAYS;
    }

    private void drawRays(PostContext context, GpuTextureView target, GpuTextureView before, int turn, boolean blurs,
                          PixelsToOne pixels) {
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights shadow rays", rays(pixels.isUneven()), target);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            pass.setUniform("BeforeSampler", before, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(PUSH_BYTES);
            push.putInt(0, turn);
            push.putInt(4, pace.framesForAll());
            push.putInt(8, SQUARE);
            push.putInt(12, frames++ / pace.framesForAll() & 15);
            float reach = blurs ? LiteLightsOptions.SHADOW_BLUR_REACH.value() : 0.0f;
            push.putFloat(16, SOFT_EDGE * reach);
            push.putFloat(20, GROWTH * reach);
            push.putFloat(24, WIDEST * reach);
            push.putFloat(28, MOST_PIXELS * reach / pixels.down());
            push.putFloat(32, pixelsToABlock(context) / pixels.down());
            push.putFloat(36, pixels.across());
            push.putFloat(40, pixels.down());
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
                                 PixelsToOne pixels) {
        float reach = LiteLightsOptions.SHADOW_BLUR_REACH.value();
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights shadow blur", BLUR, target);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("MaskSampler", from, PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(16);
            push.putFloat(0, stepX);
            push.putFloat(4, stepY);
            push.putFloat(8, MOST_PIXELS * reach / pixels.down());
            push.putFloat(12, Math.max(1.0f, reach));
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    public static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {RAYS, UNEVEN_RAYS, BLUR};
    }
}
