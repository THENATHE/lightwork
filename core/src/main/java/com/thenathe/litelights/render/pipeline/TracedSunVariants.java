package com.thenathe.litelights.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.litelights.api.DerivedPipelines;
import com.thenathe.litelights.api.SunShadows;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The pipelines that shade the world, once more with rays to the sun compiled in ({@code LITE_TRACED_SUN}, see
 * {@code litelights:shadow.glsl}). Only devices with ray tracing can compile such a shader, so it has to be a pipeline
 * of its own rather than a switch in the frame's uniforms. Whoever asks the game for one of these pipelines while the
 * level is drawn with a ray traced sun gets the variant, Sodium and Vibrancy included.
 *
 * <p>A variant keeps the location of what it was made from, as many places tell pipelines apart by that.
 */
public final class TracedSunVariants {
    static final String DEFINE = "LITE_TRACED_SUN";
    /** What has {@code litelights:shadow.glsl} in it and enables the extensions for rays in its first lines. */
    private static final Set<String> RECEIVERS = Set.of("litelights:core/entity", "litelights:core/item", "litelights:core/block",
        "litelights:sodium/block_layer_opaque");
    /** What water and glass reflect of the sun. With a light of its own, such as an End flash, it has maps of its own. */
    private static final String SKY_LIGHT = "vibrancy:sky_light/render";
    private static final String ONLY_REFLECTS = "SHEEN_ONLY";

    private static final DerivedPipelines.Kind VARIANTS =
        DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, TracedSunVariants::create);

    /** Whose rays the level is drawn with, or null for none. */
    private static @Nullable SunShadows tracing;

    private TracedSunVariants() {
    }

    /** Before each level. */
    public static void use(@Nullable SunShadows shadows) {
        tracing = shadows;
    }

    /** Whether a pipeline is one of these. A failed compile is handled here rather than with the original shaders. */
    public static boolean isOne(RenderPipeline pipeline) {
        return pipeline.getShaderDefines().flags().contains(DEFINE);
    }

    /** What {@link #compiledFor} draws with in place of a pipeline, itself if that is the same. */
    public static RenderPipeline inPlaceOf(RenderPipeline pipeline) {
        RenderPipeline variant = tracing == null || !RenderSystem.isRenderingLevel ? null : VARIANTS.of(pipeline);
        return variant == null ? pipeline : variant;
    }

    /** The compiled variant to draw with in place of {@code pipeline}, or null to go on with that one. */
    public static @Nullable CompiledRenderPipeline compiledFor(RenderPipeline pipeline, Function<RenderPipeline, @Nullable CompiledRenderPipeline> compile) {
        SunShadows shadows = tracing;
        if (shadows == null || !RenderSystem.isRenderingLevel) {
            return null;
        }
        RenderPipeline variant = VARIANTS.of(pipeline);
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

    private static @Nullable RenderPipeline create(RenderPipeline source) {
        ShaderDefines defines = source.getShaderDefines();
        if (!asksForTheSun(source.getShaders().get(ShaderType.FRAGMENT), defines.flags())) {
            return null;
        }
        ShaderDefines withRays = defines.withOverrides(ShaderDefines.builder().define(DEFINE).build());
        return PipelineVariants.build(source, source.getShaders(), withRays, source.getColorTargetStates().toArray(new ColorTargetState[0]),
            source.getDepthStencilState(), source.isCull(), source.getLocation());
    }

    static boolean asksForTheSun(@Nullable Identifier fragmentShader, Set<String> flags) {
        if (fragmentShader == null || flags.contains(DEFINE) || flags.contains("LITELIGHTS_SHADOW_CASTER") || flags.contains("OIT_ALPHA_ONLY")) {
            return false;
        }
        String shader = fragmentShader.toString();
        return RECEIVERS.contains(shader) || shader.equals(SKY_LIGHT) && flags.contains(ONLY_REFLECTS);
    }
}
