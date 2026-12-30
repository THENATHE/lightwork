package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.LightShafts;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPass;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import com.thenathe.litelights.render.timing.AbTiming;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/**
 * Sunbeams: each pixel of a texture at a quarter, half or the full screen resolution (Sunbeam
 * quality; Ultra also has many more slices) walks its line of sight through slices at growing
 * distances, adding the sunlight the air scatters toward the camera where the sun shadow map lets
 * sunlight through. Under water the slices are closer together, the light is tinted and absorbed
 * with distance, and a moving wave pattern cuts it into shafts. The result is screen blended onto
 * the level (by the FXAA pass instead when FXAA is on) through a depth-aware upsample
 * (light_post/rays_composite.glsl), so beams don't spill across silhouettes.
 *
 * <p>The Ray traced quality is {@link LightShaftsPass}'s, which this one stands in for at Ultra.
 */
final class LightRaysPass implements PostPass {
    private static final RenderPipeline MARCH = PostPipelines.fullScreen("light_rays", "light_rays",
        PostPipelines.samplers("DepthSampler"), PostPipelines.HALF_FLOAT, 64).build();
    private static final RenderPipeline COMPOSITE = PostPipelines.fullScreen("light_rays_composite", "light_rays_composite",
        PostPipelines.samplers("RaysSampler", "DepthSampler"), PostPipelines.MAIN_TARGET_SCREEN, 96).build();

    private static final RenderPipeline SETTLE = PostPipelines.fullScreen("light_rays_settle", "light_rays_settle",
        PostPipelines.samplers("RaysSampler"), PostPipelines.HALF_FLOAT, 0).build();
    private static final RenderPipeline GATHER = PostPipelines.fullScreen("light_rays_gather", "light_rays_gather",
        PostPipelines.samplers("RaysSampler", "HistorySampler"), PostPipelines.HALF_FLOAT, 80).build();
    /** Weight of the new frame among those gathered. */
    private static final float NEW_FRAME_WEIGHT = 0.1f;

    /** The filters of light_post/rays_composite.glsl, in its order. The quick one is a setting. */
    private static final float FULL_FILTER = 0.0f;
    private static final float QUICK_FILTER = 1.0f;
    private static final float SETTLED_FILTER = 2.0f;

    /**
     * The most slices of a view line. In air they reach as far as the sun's shadows do. They are few because the 25 steps
     * of the dither, which are averaged afterwards (light_rays_settle.fsh), look at many places in each.
     */
    static final int AIR_SLICES = 6;
    /** The same at Ultra, whose dither has only nine steps, so that hardly any sharpness is lost to averaging them. */
    static final int FINE_AIR_SLICES = 20;
    private static final float AIR_FIRST_SLICE = 1.5f;
    /** The share of the shadow map's reach the farthest slice goes to: the map is reliable to there. */
    private static final float AIR_REACH_SHARE = 0.95f;
    /** How much of the light air scatters goes on forwards, and the share that goes evenly everywhere. */
    static final float AIR_ASYMMETRY = 0.65f;
    static final float AIR_ISOTROPIC = 0.05f;
    static final int WATER_SLICES = 6;
    static final int FINE_WATER_SLICES = 16;
    /** How short slices may get, in blocks, before a view line that ends nearby takes fewer. */
    private static final float SHORTEST_SLICE = 1.75f;
    private static final float SHORTEST_FINE_SLICE = 1.0f;
    private static final float WATER_FIRST_SLICE = 0.75f;
    private static final float WATER_FARTHEST = 28.0f;
    /**
     * Beams that could add no more than this anywhere (linear light; one step of an 8-bit colour once in sRGB, where the
     * picture is black, and less where it isn't) are not drawn. A thunderstorm eases the beams toward nothing without
     * reaching it, and drawing them at a strength no pixel can show costs the same as in the sun.
     */
    static final float LEAST_VISIBLE = 1.0f / 255.0f / 12.92f;
    /**
     * The most that a view line in air shows of its beams: they fade over the far 60 % of the slices' reach, which leaves
     * 0.7 of it, and a line that is lit for more than about half of its length shows less of them (the shade gate).
     */
    static final float AIR_SHOWN = 0.34f;
    /** The most light that thick mist scatters in the Ray traced quality, where even air is 1 (light_shafts.fsh). */
    private static final float THICKEST_AIR = 3.0f;

    /** What beams of an earlier frame have to be of to be shown again. */
    private record Kind(RenderSettings.SunbeamQuality quality, boolean gathers, boolean underwater, int width, int height) {
    }

    private final LightPostFrame lightPost;
    private final FxaaPass fxaa;
    private final LightShaftsPass shafts = new LightShaftsPass();
    /** Made again only when the quality's resolution changes. */
    private PostTexture rays = new PostTexture("light rays", GpuFormat.RGBA16_FLOAT, RenderSettings.SunbeamQuality.MEDIUM.divisor());
    private int raysDivisor = RenderSettings.SunbeamQuality.MEDIUM.divisor();
    private PostTexture settled = new PostTexture("light rays settled", GpuFormat.RGBA16_FLOAT, raysDivisor);
    private final PostTexture[] histories = {
        new PostTexture("light rays history A", GpuFormat.RGBA16_FLOAT, 1),
        new PostTexture("light rays history B", GpuFormat.RGBA16_FLOAT, 1)
    };
    private int currentHistory;
    private final KeptSunbeams kept = new KeptSunbeams();
    /** Counts the times that beams were worked out, which Ultra's halves of the walk take turns by. */
    private int turn;
    /** Whether this frame shows the beams of an earlier one. */
    private boolean showsKept;
    /** The walk itself, or what was gathered from it or came out of settling it. */
    private GpuTextureView shown;
    private final Vector4f slices = new Vector4f();
    private final Vector4f light = new Vector4f();
    private final Vector4f lightColour = new Vector4f();
    private final Vector4f medium = new Vector4f();
    private boolean drawnThisFrame;
    private float filter;

    LightRaysPass(LightPostFrame lightPost, FxaaPass fxaa) {
        this.lightPost = lightPost;
        this.fxaa = fxaa;
    }

    @Override
    public void draw(PostContext context) {
        drawnThisFrame = false;
        boolean underwater = lightPost.underwater();
        RenderFeature feature = underwater ? RenderFeature.UNDERWATER_RAYS : RenderFeature.LIGHT_RAYS;
        float intensity = intensity(context.settings().lighting(), underwater) * lightPost.thunderClear();
        boolean anySunbeams = drawsSunbeams(context.settings().lighting());
        if (!underwater && lightPost.lightAllowed() && LightShaftsPass.wanted(context.settings().lighting())) {
            float strength = anySunbeams ? shaftStrength(context, intensity * lightPost.sunPower()) : 0.0f;
            if (shafts.draw(context, strength, lightPost.sunInWeather(), context.settings().shadows().reach() * AIR_REACH_SHARE)) {
                return;
            }
        }
        if (!anySunbeams) {
            return;
        }
        try {
            RenderSettings.SunbeamQuality quality = context.settings().lighting().sunbeamQuality();
            setUp(context.frame(), underwater, intensity * lightPost.sunPower(), context.settings().shadows().reach(), quality);
            if (brightestPossible(slices, light, medium, lightColour, underwater, nearestToSun(context.frame(), underwater)) < LEAST_VISIBLE) {
                return;
            }
            filter = context.settings().lighting().sunbeamQuickEdges() ? QUICK_FILTER : quality.isFine() ? FULL_FILTER : SETTLED_FILTER;
            boolean gathers = gathers(quality);
            if (!gathers) {
                // Two textures of the screen's size that nothing reads now.
                histories[0].close();
                histories[1].close();
            }
            Kind kind = new Kind(quality, gathers, underwater, context.width(), context.height());
            showsKept = !kept.isDue(context, kind, LiteLightsOptions.SUNBEAM_RATE.get());
            if (showsKept) {
                shown = keptPicture(gathers, quality).ensure(context.width(), context.height());
            } else {
                workOut(context, quality, gathers);
                kept.workedOut(context.frame(), kind);
            }
            drawnThisFrame = true;
            if (!fxaa.willRun(context.settings())) {
                composite(context);
            }
            kept.shown();
            RenderFeatureStatus.succeeded(feature);
        } catch (RuntimeException error) {
            drawnThisFrame = false;
            kept.forget();
            RenderFeatureStatus.failed(feature, error);
        }
    }

    /** The walk and what takes its dither out, or gathers it. */
    private void workOut(PostContext context, RenderSettings.SunbeamQuality quality, boolean gathers) {
        GpuTextureView target = texture(quality.divisor()).ensure(context.width(), context.height());
        // Every texel is written, so the texture needs no clear.
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights light rays", target, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MARCH, pass.activeSubpass()));
            context.bindUniforms(pass);
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(64);
            slices.get(0, push);
            light.get(16, push);
            medium.get(32, push);
            // The same texel size the composite gets, so both find a texel's centre alike.
            push.putFloat(48, 1.0f / rays.width());
            push.putFloat(52, 1.0f / rays.height());
            push.putFloat(56, gathers ? 1.0f : 0.0f);
            push.putFloat(60, turn++ & 1);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
        shown = gathers ? gather(context) : quality.isFine() ? target : settle(context);
    }

    /** What {@link #workOut} left there the last time. */
    private PostTexture keptPicture(boolean gathers, RenderSettings.SunbeamQuality quality) {
        return gathers ? histories[currentHistory] : quality.isFine() ? rays : settled;
    }

    /** Whether there are any for the camera to see, in the air or under water. */
    boolean drawsSunbeams(RenderSettings.Lighting lighting) {
        boolean underwater = lightPost.underwater();
        RenderFeature feature = underwater ? RenderFeature.UNDERWATER_RAYS : RenderFeature.LIGHT_RAYS;
        float intensity = intensity(lighting, underwater) * lightPost.thunderClear();
        return intensity > 0.0f && RenderFeatureStatus.mayRun(feature) && lightPost.lightAllowed() && lightPost.sunInView();
    }

    /** Whether rays draw them, and the light around lamps, instead of the walk through the shadow map. */
    boolean areRayTraced(RenderSettings.Lighting lighting) {
        LightShafts.Source source = LightShafts.source();
        return !lightPost.underwater() && lightPost.lightAllowed() && LightShaftsPass.wanted(lighting) && source != null && source.rays() != null;
    }

    /**
     * Whether Ultra walks every second slice of a view line this frame and the others the next, and
     * gathers the two (post/light_rays_gather.fsh). The others have too few slices to win anything by it.
     */
    private static boolean gathers(RenderSettings.SunbeamQuality quality) {
        return quality == RenderSettings.SunbeamQuality.ULTRA && LiteLightsOptions.GATHERED_SUNBEAMS.get() != AbTiming.flipped("sunbeams.gather");
    }

    /** Takes the dither out of the walk just drawn, before the composite, which then has little left to filter. */
    private GpuTextureView settle(PostContext context) {
        GpuTextureView target = settled.ensure(context.width(), context.height());
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light rays settling", SETTLE, target)) {
            pass.setUniform("RaysSampler", rays.view(), PostContext.nearestSampler());
            pass.draw(3, 1, 0, 0);
        }
        return target;
    }

    /** Takes the walk just drawn into the history. Returns what the beams are drawn from. */
    private GpuTextureView gather(PostContext context) {
        PostTexture before = histories[currentHistory];
        boolean hasHistory = kept.hasHistory() && before.width() == rays.width() && before.height() == rays.height();
        GpuTextureView beforeView = before.ensure(context.width(), context.height());
        currentHistory = 1 - currentHistory;
        GpuTextureView next = histories[currentHistory].ensure(context.width(), context.height());
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light rays gathering", GATHER, next);
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("RaysSampler", rays.view(), PostContext.nearestSampler());
            pass.setUniform("HistorySampler", beforeView, PostContext.linearSampler());
            ByteBuffer push = stack.malloc(80);
            push.putFloat(0, hasHistory ? 1.0f : 0.0f).putFloat(4, NEW_FRAME_WEIGHT).putFloat(8, 0.0f).putFloat(12, 0.0f);
            kept.write(push, 16, context.frame(), false);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
        return next;
    }

    private PostTexture texture(int divisor) {
        if (divisor != raysDivisor) {
            rays.close();
            settled.close();
            rays = new PostTexture("light rays", GpuFormat.RGBA16_FLOAT, divisor);
            settled = new PostTexture("light rays settled", GpuFormat.RGBA16_FLOAT, divisor);
            raysDivisor = divisor;
        }
        return rays;
    }

    private static float intensity(RenderSettings.Lighting lighting, boolean underwater) {
        if (underwater) {
            return lighting.underwaterSunbeams() ? lighting.underwaterSunbeamStrength() : 0.0f;
        }
        return lighting.sunbeams() ? lighting.sunbeamStrength() : 0.0f;
    }

    /**
     * Slice spacing, light colour and the medium. In air the beams are faint and scatter mostly
     * forward, strongest near dawn and dusk when the sun is low; under water they are denser, blue
     * green, fade with distance and scatter more evenly.
     */
    private void setUp(FrameState frame, boolean underwater, float strength, int shadowDistance, RenderSettings.SunbeamQuality quality) {
        // More slices split the same air more finely: each adds its own stretch, so the sum keeps
        // its brightness.
        boolean isFine = quality.isFine();
        float weather = lightPost.sunInWeather();
        float shortest = isFine ? SHORTEST_FINE_SLICE : SHORTEST_SLICE;
        float ditherSide = isFine ? 3.0f : 5.0f;
        if (underwater) {
            slices.set(slicesIn(weather, isFine ? FINE_WATER_SLICES : WATER_SLICES), WATER_FIRST_SLICE, shortest, WATER_FARTHEST);
            light.set(0.015f * strength, ditherSide, 0.0f, 0.45f);
            lightColour.set(frame.sunColor.x * 0.55f, frame.sunColor.y * 0.9f, frame.sunColor.z, 0.0f);
            medium.set(1.0f, 0.07f, 1.0f, 0.35f);
            return;
        }
        slices.set(slicesIn(weather, isFine ? FINE_AIR_SLICES : AIR_SLICES), AIR_FIRST_SLICE, shortest, shadowDistance * AIR_REACH_SHARE);
        light.set(airStrength(frame, strength), ditherSide, 0.0f, AIR_ASYMMETRY);
        lightColour.set(frame.sunColor.x, frame.sunColor.y, frame.sunColor.z, 0.0f);
        medium.set(1.0f, 0.0f, 0.0f, AIR_ISOTROPIC);
    }

    /**
     * Slices where the weather leaves only a share of the beams. What fewer of them get wrong is a share of that light too, so
     * it shows as little as before. Seldom a whole number: the last slice then only has what is left of the way, and none
     * comes or goes at once while the weather turns.
     */
    static float slicesIn(float weather, int most) {
        return Math.max(most * Math.min(weather, 1.0f), 1.0f);
    }

    /** Slices at growing distances up to the farthest, as the ray traced walk reads them (light_shafts.fsh). */
    static void spreadSlices(Vector4f slices, float count, float farthest) {
        float ratio = (float) Math.pow(farthest / AIR_FIRST_SLICE, 1.0 / count);
        slices.set((float) Math.ceil(count), AIR_FIRST_SLICE, ratio, farthest);
    }

    /** The strength for {@link LightShaftsPass}, or 0 where nothing of the sunbeams could be seen. */
    private float shaftStrength(PostContext context, float strength) {
        setUp(context.frame(), false, strength, context.settings().shadows().reach(), RenderSettings.SunbeamQuality.ULTRA);
        medium.x = THICKEST_AIR;
        boolean isVisible = brightestPossible(slices, light, medium, lightColour, false, nearestToSun(context.frame(), false)) >= LEAST_VISIBLE;
        return isVisible ? light.x : 0.0f;
    }

    /** How near to the sun any pixel looks, as the cosine of the angle between: air scatters most of the light on ahead. */
    private static float nearestToSun(FrameState frame, boolean underwater) {
        if (underwater) {
            // it comes from elsewhere there
            return 1.0f;
        }
        Vector3f sun = new Vector3f(frame.sunDirection.x, frame.sunDirection.y, frame.sunDirection.z);
        Vector3f middle = viewDirection(frame, 0.0f, 0.0f);
        float widest = Math.max(middle.angle(viewDirection(frame, 1.0f, 1.0f)), middle.angle(viewDirection(frame, -1.0f, 1.0f)));
        return (float) Math.cos(Math.max(middle.angle(sun) - widest, 0.0f));
    }

    private static Vector3f viewDirection(FrameState frame, float screenX, float screenY) {
        // as lite_view_direction does: the eye isn't quite at the camera
        Vector3f near = frame.inverseViewProjection.transformProject(new Vector3f(screenX, screenY, 1.0f));
        return frame.inverseViewProjection.transformProject(new Vector3f(screenX, screenY, 0.001f)).sub(near).normalize();
    }

    /** A low sun lights a longer path of air and makes the beams stand out against the shade. */
    private static float airStrength(FrameState frame, float strength) {
        float lowSun = 1.0f - Math.clamp(frame.sunDirection.w, 0.0f, 1.0f);
        return 0.006f * strength * (0.45f + 0.55f * lowSun);
    }

    /**
     * The most the beams could add to any pixel with these values, as linear light: every slice
     * lit, the pattern at its brightest and the scattering at its strongest for a view line that is
     * {@code nearest} to the sun (a cosine), over the reach of the slices. The composite adds the light
     * colour times the scattered sum, never more.
     */
    static float brightestPossible(Vector4f slices, Vector4f light, Vector4f medium, Vector4f lightColour, boolean underwater, float nearest) {
        float g = light.w;
        float aside = 1.0f + g * g - 2.0f * g * nearest;
        float forward = (1.0f - g * g) / (12.566f * aside * (float) Math.sqrt(aside));
        float scatter = forward + (0.08f - forward) * medium.w;
        float pattern = underwater ? 7.0f : 1.45f;
        float colour = Math.max(lightColour.x, Math.max(lightColour.y, lightColour.z));
        return colour * light.x * scatter * medium.x * pattern * slices.w * (underwater ? 1.0f : AIR_SHOWN);
    }

    private void composite(PostContext context) {
        try (RenderPass pass = context.openFullScreen(() -> "LiteLights light rays composite", COMPOSITE, context.sceneColor());
             MemoryStack stack = MemoryStack.stackPush()) {
            pass.setUniform("RaysSampler", shown, PostContext.nearestSampler());
            pass.setUniform("DepthSampler", context.sceneDepth(), PostContext.nearestSampler());
            ByteBuffer push = stack.malloc(96);
            push.putFloat(0, 1.0f / rays.width());
            push.putFloat(4, 1.0f / rays.height());
            push.putFloat(8, shadeGate() ? 1.0f : 0.0f);
            push.putFloat(12, filter);
            lightColour.get(16, push);
            writeKept(push, 32, context.frame());
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    /** The world was left: nothing of it is kept. */
    void onWorldLeft() {
        shafts.onWorldLeft();
        kept.forget();
    }

    /** In air, rays show only along view lines that pass through shade (see light_rays.fsh). */
    boolean shadeGate() {
        return !lightPost.underwater();
    }

    /** How the rays are blended in: LITE_RAYS_* in light_post/rays_composite.glsl. */
    float filter() {
        return filter;
    }

    /** From which camera they are, for whoever blends them in. */
    void writeKept(ByteBuffer push, int at, FrameState frame) {
        kept.write(push, at, frame, showsKept);
    }

    /** Light rays were drawn this frame and still need adding to the level (by FXAA). */
    boolean drawnThisFrame() {
        return drawnThisFrame;
    }

    GpuTextureView raysView() {
        return shown;
    }

    /** The colour the scattered light takes when added to the level. */
    Vector4f lightColour() {
        return lightColour;
    }

    int raysWidth() {
        return rays.width();
    }

    int raysHeight() {
        return rays.height();
    }

    static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {MARCH, SETTLE, GATHER, COMPOSITE};
    }
}
