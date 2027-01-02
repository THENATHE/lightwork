package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.render.api.RenderFeature;
import com.thenathe.lightwork.render.api.RenderFeatureStatus;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The pipelines that shade what mirrors, once more with the Screen-space or Ray Traced reflections compiled in
 * (shaders/include/reflections/). With Current none of them is used, so the game draws with exactly the shaders it had
 * before there were others.
 *
 * <p>Pipelines that blend are drawn after the scene is copied and mirror this frame, solid ones are drawn before that and
 * mirror the last one. A variant keeps the location of what it was made from, as those of {@link TracedSunVariants} do,
 * which are made from these where both are wanted.
 */
public final class ReflectionVariants {
    static final String DEFINE = "LIGHTWORK_REFLECTIONS";
    static final String RAYS_DEFINE = "LIGHTWORK_REFLECTIONS_TRACED";
    static final String LAST_FRAME_DEFINE = "LIGHTWORK_REFLECTS_LAST_FRAME";

    /** What there is to draw reflections with. */
    public enum Kind { NONE, SCREEN, RAYS }

    private static final String SODIUM_TERRAIN = "lightwork:sodium/block_layer_opaque";
    private static final String FAR_LAND = "lightwork:farterrain/far_land";
    private static final Set<String> RECEIVERS = Set.of("lightwork:core/terrain", SODIUM_TERRAIN, FAR_LAND);

    private static final Map<Kind, DerivedPipelines.Kind> VARIANTS = Map.of(
        Kind.SCREEN, DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> create(source, false)),
        Kind.RAYS, DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> create(source, true)));

    private static Kind kind = Kind.NONE;
    private static boolean onSolids;

    private ReflectionVariants() {
    }

    /** Before each level. {@code solids}: solid surfaces mirror as well as water and what is see-through. */
    public static void use(Kind wanted, boolean solids) {
        kind = wanted;
        onSolids = solids;
    }

    /** Whether a pipeline is one of these. A failed compile is handled here rather than with the original shaders. */
    public static boolean isOne(RenderPipeline pipeline) {
        return pipeline.getShaderDefines().flags().contains(DEFINE);
    }

    /**
     * The pipeline to draw with in place of this one, itself if it has nothing to mirror. Compiling one takes seconds, so when a
     * kind is chosen, what was drawn before goes on until a worker is done with it.
     */
    public static RenderPipeline inPlaceOf(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        if (kind == Kind.NONE || !RenderSystem.isRenderingLevel) {
            return pipeline;
        }
        RenderPipeline variant = VARIANTS.get(kind).of(pipeline);
        if (variant == null || !onSolids && mirrorsLastFrame(variant)) {
            return pipeline;
        }
        if (EarlyPipelines.isReady(TracedSunVariants.inPlaceOf(variant), subpass)) {
            return variant;
        }
        RenderPipeline onScreen = VARIANTS.get(Kind.SCREEN).of(pipeline);
        if (onScreen != null && isCompiled(onScreen, subpass)) {
            return onScreen;
        }
        return isCompiled(pipeline, subpass) ? pipeline : variant;
    }

    private static boolean isCompiled(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        return EarlyPipelines.isCompiled(TracedSunVariants.inPlaceOf(pipeline), subpass);
    }

    /** The driver rejected the shader of a variant. The next kind down takes over until Retry or a reload. */
    public static void failed(RenderPipeline variant) {
        boolean hasRays = variant.getShaderDefines().flags().contains(RAYS_DEFINE);
        kind = Kind.NONE;
        RenderFeatureStatus.compileFailed(hasRays ? RenderFeature.TRACED_REFLECTIONS : RenderFeature.SCREEN_REFLECTIONS,
            "the graphics driver rejected the shader for " + variant.getLocation(), false);
    }

    private static boolean mirrorsLastFrame(RenderPipeline pipeline) {
        return pipeline.getShaderDefines().flags().contains(LAST_FRAME_DEFINE);
    }

    private static @Nullable RenderPipeline create(RenderPipeline source, boolean rays) {
        ShaderDefines defines = source.getShaderDefines();
        Identifier shader = source.getShaders().get(ShaderType.FRAGMENT);
        if (shader == null || !mirrors(shader.toString(), defines.flags())) {
            return null;
        }
        ShaderDefines.Builder added = ShaderDefines.builder().define(DEFINE);
        // The scene for rays only goes as far as the terrain that Sodium draws.
        if (rays && shader.toString().equals(SODIUM_TERRAIN)) {
            added.define(RAYS_DEFINE);
        }
        if (!isSeeThrough(source)) {
            added.define(LAST_FRAME_DEFINE);
        }
        return PipelineVariants.build(source, source.getShaders(), defines.withOverrides(added.build()),
            source.getColorTargetStates().toArray(new ColorTargetState[0]), source.getDepthStencilState(), source.isCull(), source.getLocation());
    }

    static boolean mirrors(String fragmentShader, Set<String> flags) {
        if (!RECEIVERS.contains(fragmentShader) || flags.contains(DEFINE) || flags.contains("OIT_ALPHA_ONLY")
            || flags.contains("LIGHTWORK_SHADOW_CASTER")) {
            return false;
        }
        return !fragmentShader.equals(FAR_LAND) || flags.contains("LIGHTWORK_FAR_WATER");
    }

    private static boolean isSeeThrough(RenderPipeline source) {
        List<@Nullable ColorTargetState> targets = source.getColorTargetStates();
        return source.getShaderDefines().flags().contains("OIT_ACCUMULATE")
            || !targets.isEmpty() && targets.getFirst() != null && targets.getFirst().blendFunction().isPresent();
    }
}
