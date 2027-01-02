package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.api.SunShadows;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The pipelines that shade the world, once more with rays to the sun compiled in ({@code LIGHTWORK_TRACED_SUN}, see
 * {@code lightwork:shadow.glsl}). Only devices with ray tracing can compile such a shader, so it has to be a pipeline
 * of its own rather than a switch in the frame's uniforms. Whoever asks the game for one of these pipelines while the
 * level is drawn with a ray traced sun gets the variant, Sodium and the lighting module included.
 *
 * <p>A variant keeps the location of what it was made from, as many places tell pipelines apart by that.
 */
public final class TracedSunVariants {
    static final String DEFINE = "LIGHTWORK_TRACED_SUN";
    /** Beside {@link #DEFINE} where there is no shadow map either, and what else would ask one sends rays too. */
    static final String ONLY_RAYS_DEFINE = "LIGHTWORK_SUN_RAYS_ONLY";
    /** What has {@code lightwork:shadow.glsl} in it and enables the extensions for rays in its first lines. */
    private static final Set<String> RECEIVERS = Set.of("lightwork:core/entity", "lightwork:core/item", "lightwork:core/block",
        "lightwork:sodium/block_layer_opaque");
    /** What water and glass reflect of the sun. With a light of its own, such as an End flash, it has maps of its own. */
    private static final String SKY_LIGHT = "lightwork:sky_light/render";
    private static final String ONLY_REFLECTS = "SHEEN_ONLY";

    private static final DerivedPipelines.Kind VARIANTS =
        DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> create(source, false));
    private static final DerivedPipelines.Kind ONLY_RAYS_VARIANTS =
        DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> create(source, true));

    /** Whose rays the level is drawn with, or null for none. */
    private static @Nullable SunShadows tracing;
    private static boolean hasOnlyRays;

    private TracedSunVariants() {
    }

    /** Before each level. */
    public static void use(@Nullable SunShadows shadows) {
        tracing = shadows;
        hasOnlyRays = shadows != null && shadows.replacesMaps();
    }

    private static @Nullable RenderPipeline variantOf(RenderPipeline pipeline) {
        return (hasOnlyRays ? ONLY_RAYS_VARIANTS : VARIANTS).of(pipeline);
    }

    /** Whether a pipeline is one of these. A failed compile is handled here rather than with the original shaders. */
    public static boolean isOne(RenderPipeline pipeline) {
        return pipeline.getShaderDefines().flags().contains(DEFINE);
    }

    /** What {@link #compiledFor} draws with in place of a pipeline, itself if that is the same. */
    public static RenderPipeline inPlaceOf(RenderPipeline pipeline) {
        RenderPipeline variant = tracing == null || !RenderSystem.isRenderingLevel ? null : variantOf(pipeline);
        return variant == null ? pipeline : variant;
    }

    /** The compiled variant to draw with in place of {@code pipeline}, or null to go on with that one. */
    public static @Nullable CompiledRenderPipeline compiledFor(RenderPipeline pipeline, Function<RenderPipeline, @Nullable CompiledRenderPipeline> compile) {
        SunShadows shadows = tracing;
        if (shadows == null || !RenderSystem.isRenderingLevel) {
            return null;
        }
        RenderPipeline variant = variantOf(pipeline);
        if (variant == null) {
            return null;
        }
        CompiledRenderPipeline compiled = compile.apply(variant);
        if (compiled == null) {
            tracing = null;
            shadows.failed(new IllegalStateException("the graphics driver rejected the shader for " + pipeline.getLocation()));
        }
        return compiled;
    }

    private static @Nullable RenderPipeline create(RenderPipeline source, boolean onlyRays) {
        ShaderDefines defines = source.getShaderDefines();
        if (!asksForTheSun(source.getShaders().get(ShaderType.FRAGMENT), defines.flags())) {
            return null;
        }
        ShaderDefines.Builder added = ShaderDefines.builder().define(DEFINE);
        if (onlyRays) {
            added.define(ONLY_RAYS_DEFINE);
        }
        ShaderDefines withRays = defines.withOverrides(added.build());
        return PipelineVariants.build(source, source.getShaders(), withRays, source.getColorTargetStates().toArray(new ColorTargetState[0]),
            source.getDepthStencilState(), source.isCull(), source.getLocation());
    }

    static boolean asksForTheSun(@Nullable Identifier fragmentShader, Set<String> flags) {
        if (fragmentShader == null || flags.contains(DEFINE) || flags.contains("LIGHTWORK_SHADOW_CASTER") || flags.contains("OIT_ALPHA_ONLY")) {
            return false;
        }
        String shader = fragmentShader.toString();
        return RECEIVERS.contains(shader) || shader.equals(SKY_LIGHT) && flags.contains(ONLY_REFLECTS);
    }
}
