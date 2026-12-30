package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.LightShafts;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.LiteLightsOptions.EffectResolution;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.LiteBindings;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/**
 * The Ray traced quality of the sunbeams, and the shafts of light around ray traced lamps. At half the
 * resolution, or what Ray traced sunbeam resolution says, each pixel walks its line of sight in a few steps
 * and sends a ray to the sun from each, and two to lamps (post/light_shafts.fsh); the grain this leaves is smoothed over neighbours and frames
 * (post/light_shafts_smooth.fsh) and the result blended onto the level. The steps can be spread over several
 * frames ({@link SunbeamSpread}). The rays come from whoever offers
 * {@link LightShafts}. {@link LightRaysPass} draws in its place when there are none, or when this fails.
 */
final class LightShaftsPass {
    private static final int MARCH_PUSH_BYTES = 128;
    /** Only devices with ray tracing can compile it, so it isn't among {@link LightRaysPass#pipelines()}. */
    private static final RenderPipeline MARCH = PostPipelines.fullScreen("light_shafts", "light_shafts",
        PostPipelines.samplers("DepthSampler", "HistorySampler", "ShadeHistorySampler"), PostPipelines.HALF_FLOAT, MARCH_PUSH_BYTES)
        .withColorTargetState(1, PostPipelines.HALF_FLOAT).build();
    private static final RenderPipeline SMOOTH = PostPipelines.fullScreen("light_shafts_smooth", "light_shafts_smooth",
        PostPipelines.samplers("ShaftsSampler", "ShadeSampler", "HistorySampler"), PostPipelines.HALF_FLOAT, 80).build();
    private static final RenderPipeline COMPOSITE = PostPipelines.fullScreen("light_shafts_composite", "light_shafts_composite",
        PostPipelines.samplers("ShaftsSampler", "DepthSampler"), PostPipelines.MAIN_TARGET_SCREEN, 80).build();

    private static final int SLICES = 12;
    private static final float LAMP_STRENGTH = 0.02f;
    /** Light that turned further than this in one frame, as the cosine of three degrees: the time was set, or the night slept through. */
    private static final float LIGHT_JUMP = 0.99863f;
    /** The noise repeats after this many frames, which keeps its numbers small enough to be exact. */
    private static final int NOISE_FRAMES = 1024;

    /** What those of an earlier frame have to be of to be shown again. */
    private record Kind(boolean hasSun, boolean hasLamps, int width, int height) {
    }

    private final PostTexture shafts = new PostTexture("light shafts", GpuFormat.RGBA16_FLOAT, 1);
    private final PostTexture[] histories = {
        new PostTexture("light shafts history A", GpuFormat.RGBA16_FLOAT, 1),
        new PostTexture("light shafts history B", GpuFormat.RGBA16_FLOAT, 1)
    };
    /** The shaded share of each line of sight and how many frames are joined there, beside the history of the same number. */
    private final PostTexture[] shades = {
        new PostTexture("light shafts shade A", GpuFormat.RG16_FLOAT, 1),
        new PostTexture("light shafts shade B", GpuFormat.RG16_FLOAT, 1)
    };
    private final Vector4f slices = new Vector4f();
    private final KeptSunbeams kept = new KeptSunbeams();
    /** Counts the times they were worked out, which is what the steps are spread over. */
    private long turn;
    private final Vector3f lastSun = new Vector3f();
    private final Vector3f lastLight = new Vector3f();
    private int currentHistory;
    /** Of this frame's pictures (Ray traced sunbeam resolution). */
    private int width;
    private int height;

    /** Whether the frame that is about to be drawn is to have them, as far as the settings go. */
    static boolean wanted(RenderSettings.Lighting lighting) {
        return lighting.sunbeamQuality() == RenderSettings.SunbeamQuality.RAY_TRACED && RenderFeatureStatus.mayRun(RenderFeature.LIGHT_SHAFTS);
    }

    /**
     * Draws them onto the level. {@code sunStrength} is that of the light the air scatters, 0 without sunbeams, and
     * {@code weather} the share of it that the weather leaves, which that strength has in it.
     * Returns false if there is nothing to send rays through or it failed, and nothing was drawn.
     */
    boolean draw(PostContext context, float sunStrength, float weather, float farthest) {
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
            EffectResolution resolution = LiteLightsOptions.TRACED_SUNBEAM_RESOLUTION.get();
            width = resolution.of(context.width());
            height = resolution.of(context.height());
            Kind kind = new Kind(sunStrength > 0.0f, lamps != 0L, width, height);
            boolean isDue = kept.isDue(context, kind, LiteLightsOptions.SUNBEAM_RATE.get());
            if (isDue) {
                boolean sameLight = lightFollowsOn(context.frame());
                boolean hasHistory = kept.hasHistory() && sameLight && histories[currentHistory].width() == width
                    && histories[currentHistory].height() == height;
                march(context, rays, lamps, sunStrength, weather, farthest, hasHistory);
                smooth(context, hasHistory, sunStrength > 0.0f ? context.settings().lighting().sunbeamFrames() : 1);
                turn++;
            }
            composite(context, !isDue);
            if (isDue) {
                kept.workedOut(context.frame(), kind);
            }
            kept.shown();
            RenderFeatureStatus.succeeded(RenderFeature.LIGHT_SHAFTS);
            return true;
        } catch (RuntimeException error) {
            kept.forget();
            RenderFeatureStatus.failed(RenderFeature.LIGHT_SHAFTS, error);
            return false;
        }
    }

    /**
     * Whether the sun is about where it was the last time, and the light the shadows are drawn with too, which can
     * get there some frames later.
     */
    private boolean lightFollowsOn(FrameState frame) {
        Vector3f sun = new Vector3f(frame.sunDirection.x, frame.sunDirection.y, frame.sunDirection.z);
        Vector3f light = new Vector3f(frame.shadowLightDirection.x, frame.shadowLightDirection.y, frame.shadowLightDirection.z);
        boolean followsOn = sun.dot(lastSun) > LIGHT_JUMP && light.dot(lastLight) > LIGHT_JUMP;
        lastSun.set(sun);
        lastLight.set(light);
        return followsOn;
    }

    private void march(PostContext context, LightShafts.Rays rays, long lamps, float sunStrength, float weather, float farthest,
                       boolean hasHistory) {
        GpuTextureView target = shafts.ensure(width, height);
        GpuTextureView before = histories[currentHistory].ensure(width, height);
        GpuTextureView shadeBefore = shades[currentHistory].ensure(width, height);
        GpuTextureView shade = shades[1 - currentHistory].ensure(width, height);
        int frames = context.settings().lighting().sunbeamFrames();
        // every turn has a slice to look at, whichever its turn is
        LightRaysPass.spreadSlices(slices, Math.max(LightRaysPass.slicesIn(weather, SLICES), Math.min(frames, SLICES)), farthest);
        RenderPassDescriptor.Builder targets = PassLayouts.descriptor(() -> "LiteLights light shafts", target, shade);
        targets.withAttachment(target);
        targets.withAttachment(shade);
        try (RenderPass pass = GuardedRenderPass.open(targets.build());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MARCH, pass.activeSubpass()));
            context.bindUniforms(pass);
            pass.setUniform(LiteBindings.TRACED_ATLAS, rays.blockAtlas(), PostContext.nearestSampler());
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            pass.setUniform("HistorySampler", before, PostContext.linearSampler());
            pass.setUniform("ShadeHistorySampler", shadeBefore, PostContext.linearSampler());
            ByteBuffer push = stack.malloc(MARCH_PUSH_BYTES);
            push.putLong(0, rays.sun());
            push.putLong(8, lamps);
            push.putFloat(16, sunStrength > 0.0f ? slices.x : 0.0f);
            push.putFloat(20, slices.y).putFloat(24, slices.z).putFloat(28, slices.w);
            push.putFloat(32, sunStrength).putFloat(36, LAMP_STRENGTH);
            push.putFloat(40, LightRaysPass.AIR_ASYMMETRY).putFloat(44, LightRaysPass.AIR_ISOTROPIC);
            // Lamps have the same two rays every time, so alone they need no more frames than ever.
            int spread = sunStrength > 0.0f ? frames : 1;
            push.putFloat(48, SunbeamSpread.joinedStill(spread)).putFloat(52, SunbeamSpread.joinedMoving(spread));
            push.putFloat(56, turn % NOISE_FRAMES).putFloat(60, hasHistory ? 1.0f : 0.0f);
            push.putFloat(64, frames).putFloat(68, SunbeamSpread.rowStep(frames));
            // A round looks at the same places all through, and each step moves on evenly from round to round.
            push.putFloat(72, SunbeamSpread.turn(turn, frames)).putFloat(76, turn / frames % NOISE_FRAMES);
            kept.writeRows(push, 80, context.frame());
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    private void smooth(PostContext context, boolean hasHistory, int frames) {
        GpuTextureView before = histories[currentHistory].ensure(width, height);
        currentHistory = 1 - currentHistory;
        PostTexture next = histories[currentHistory];
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light shafts smoothing", SMOOTH,
                 next.ensure(width, height));
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("ShaftsSampler", shafts.view(), PostContext.nearestSampler());
            pass.setUniform("ShadeSampler", shades[currentHistory].view(), PostContext.nearestSampler());
            pass.setUniform("HistorySampler", before, PostContext.linearSampler());
            ByteBuffer push = stack.malloc(80);
            kept.write(push, 16, context.frame(), false);
            push.putFloat(0, hasHistory ? 1.0f : 0.0f).putFloat(4, SunbeamSpread.strayStill(frames));
            push.putFloat(8, SunbeamSpread.strayMoving(frames)).putFloat(12, 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    private void composite(PostContext context, boolean showsKept) {
        PostTexture result = histories[currentHistory];
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light shafts composite", COMPOSITE, context.sceneColor());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("ShaftsSampler", result.view(), PostContext.nearestSampler());
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(80);
            kept.write(push, 16, context.frame(), showsKept);
            push.putFloat(0, 1.0f / result.width()).putFloat(4, 1.0f / result.height()).putFloat(8, 0.0f).putFloat(12, 0.0f);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    /** The world was left, which isn't kept. */
    void onWorldLeft() {
        kept.forget();
    }

    static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {MARCH, SMOOTH, COMPOSITE};
    }
}
