package com.thenathe.litelights.render.feature.reflections;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.ReflectionRays;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.feature.clouds.LayeredClouds;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.pipeline.PipelineOwners;
import com.thenathe.litelights.render.pipeline.PipelineRecipe;
import com.thenathe.litelights.render.pipeline.ReflectionVariants;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The Screen-space and Ray Traced kinds of reflections: which of them is drawn in a frame, and what the shaders need for it.
 * The reflecting itself is part of the terrain's shaders (shaders/include/reflections/), in pipelines of their own
 * ({@link ReflectionVariants}). With Current nothing here is made or drawn, and what was made before is let go of.
 *
 * <p>Called by the water renderer, whose copy of the scene and uniforms it adds to.
 */
public final class Reflections {
    private final ReflectionMaps maps = new ReflectionMaps();
    private ReflectionVariants.Kind kind = ReflectionVariants.Kind.NONE;
    private boolean onSolids;
    private boolean usesRays;

    public static void register() {
        PipelineOwners.claim(RenderFeature.SCREEN_REFLECTIONS, ReflectionMaps.TILES);
        PipelineOwners.claim(RenderFeature.SCREEN_REFLECTIONS, ReflectionMaps.TILE_MAP);
        PipelineOwners.claim(RenderFeature.SCREEN_REFLECTIONS, ReflectionMaps.SKY_MAP);
    }

    public static List<PipelineRecipe> recipes() {
        return List.of(ReflectionMaps.TILES, ReflectionMaps.TILE_MAP, ReflectionMaps.SKY_MAP).stream()
            .map(pipeline -> new PipelineRecipe(pipeline, PassLayouts.precompile(pipeline))).toList();
    }

    /** Decides on this frame's reflections, before the level is drawn. {@code mirrors} is false where nothing may reflect. */
    public void beginFrame(RenderSettings.Water settings, boolean mirrors, ReflectionUniforms uniforms) {
        uniforms.clear();
        kind = mirrors ? choose(settings) : ReflectionVariants.Kind.NONE;
        long rays = 0L;
        if (kind == ReflectionVariants.Kind.RAYS) {
            rays = ReflectionRays.source().prepare(settings.reflectionReach());
            usesRays = true;
        } else if (!waitsForRays(settings, mirrors)) {
            stopRays();
        }
        onSolids = kind != ReflectionVariants.Kind.NONE && settings.smoothMirrors();
        ReflectionVariants.use(kind, onSolids);
        if (kind == ReflectionVariants.Kind.NONE) {
            maps.close();
            return;
        }
        uniforms.flags.set(onSolids ? ReflectionUniforms.ON_SMOOTH : 0, settings.mirrorDetail().screenSteps(), 0, 0);
        uniforms.rays.set((int) rays, (int) (rays >>> 32), 0, 0);
        LayeredClouds.FromAbove clouds = LayeredClouds.get().fromAbove();
        if (clouds != null) {
            uniforms.clouds.set(clouds.height(), clouds.opacity(), 0.0f, 0.0f);
            uniforms.cloudColour.set(clouds.red(), clouds.green(), clouds.blue(), 0.0f);
        }
    }

    /** No level, or water isn't drawn: nothing to reflect with either. */
    public void skipFrame(ReflectionUniforms uniforms) {
        uniforms.clear();
        kind = ReflectionVariants.Kind.NONE;
        onSolids = false;
        ReflectionVariants.use(kind, false);
        stopRays();
    }

    /**
     * Whether rays are still chosen and it is only their source that can't send any right now. It isn't told to stop then:
     * to the source that is the player switching them off, and the next frame would have it start over, failure and all.
     */
    private boolean waitsForRays(RenderSettings.Water settings, boolean mirrors) {
        ReflectionRays.Source rays = ReflectionRays.source();
        return usesRays && mirrors && settings.reflectionKind() == RenderSettings.ReflectionKind.RAY_TRACED
            && rays != null && rays.unavailableReason() != null;
    }

    private void stopRays() {
        if (usesRays) {
            usesRays = false;
            ReflectionRays.source().stop();
        }
    }

    private static ReflectionVariants.Kind choose(RenderSettings.Water settings) {
        if (settings.reflectionKind() == RenderSettings.ReflectionKind.CURRENT || !RenderFeatureStatus.mayRun(RenderFeature.SCREEN_REFLECTIONS)) {
            return ReflectionVariants.Kind.NONE;
        }
        ReflectionRays.Source rays = ReflectionRays.source();
        boolean hasRays = settings.reflectionKind() == RenderSettings.ReflectionKind.RAY_TRACED && rays != null
            && rays.unavailableReason() == null && RenderFeatureStatus.mayRun(RenderFeature.TRACED_REFLECTIONS);
        return hasRays ? ReflectionVariants.Kind.RAYS : ReflectionVariants.Kind.SCREEN;
    }

    /** The size of the scene to come, which the shaders have to know before it is copied. */
    public void setScreen(ReflectionUniforms uniforms, int width, int height) {
        if (kind != ReflectionVariants.Kind.NONE) {
            uniforms.flags.z = ReflectionMaps.tileSize(width, height);
        }
    }

    /** Whether the scene has to be copied even without water in sight, and the last copy kept for the next frame's solid surfaces. */
    public boolean mirrorsOnSolids() {
        return onSolids;
    }

    /** What the solid surfaces of a frame look things up in, or null for none. */
    public @Nullable GpuTextureView lastMaps() {
        return onSolids ? maps.newest() : null;
    }

    /** Right after the scene is copied. Null with Current and after a failure. */
    public @Nullable GpuTextureView sceneCopied(GpuTextureView scene) {
        if (kind == ReflectionVariants.Kind.NONE) {
            return null;
        }
        try {
            GpuTextureView drawn = maps.draw(scene, LayeredClouds.get().fromAbove(), onSolids);
            RenderFeatureStatus.succeeded(RenderFeature.SCREEN_REFLECTIONS);
            return drawn;
        } catch (RuntimeException error) {
            RenderFeatureStatus.failed(RenderFeature.SCREEN_REFLECTIONS, error);
            return null;
        }
    }

    public void close() {
        stopRays();
        maps.close();
    }

    // --- Diagnostics for the QA harness ---

    public ReflectionVariants.Kind kind() {
        return kind;
    }

    public long bytes() {
        return maps.bytes();
    }
}
