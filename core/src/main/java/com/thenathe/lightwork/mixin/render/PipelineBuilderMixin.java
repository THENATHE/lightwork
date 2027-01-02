package com.thenathe.lightwork.mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.vulkan.SlowBuilds;
import com.thenathe.lightwork.render.api.RenderFeature;
import com.thenathe.lightwork.render.api.RenderFeatureStatus;
import com.thenathe.lightwork.render.pipeline.AmbientVariants;
import com.thenathe.lightwork.render.pipeline.EarlyPipelines;
import com.thenathe.lightwork.render.pipeline.PipelineOwners;
import com.thenathe.lightwork.render.pipeline.PipelineVariants;
import com.thenathe.lightwork.render.pipeline.ReflectionVariants;
import com.thenathe.lightwork.render.pipeline.TracedSunVariants;
import com.thenathe.lightwork.render.startup.StartupTrace;
import org.spongepowered.asm.mixin.Mixin;

/**
 * If a pipeline using a Lightwork shader fails to compile, reports it on the settings row of the
 * feature that owns the pipeline ({@link PipelineOwners}). Where the shader stands in for vanilla's
 * or Sodium's, the pipeline is compiled again with the original shader, so a shader problem (a
 * driver quirk, a resource pack replacing an include) costs Lightwork's shading on that pipeline
 * and never the game. Lightwork's own pipelines (post passes, shadow casters) have no original;
 * their feature checks for a missing pipeline and stays off. Either way the feature is tried again
 * ({@link RenderFeatureStatus#compileFailed}), and every resource reload starts afresh. The lighting module's
 * variants of the terrain pipelines are left to the lighting module ({@link AmbientVariants}), and those with rays
 * to the sun go back to the pipeline without ({@link TracedSunVariants}). One that fails on a worker before
 * anything is drawn with it ({@link EarlyPipelines}) isn't reported either: the game compiles it again when it needs it.
 *
 * <p>Every compile is also timed for the start-up log ({@link StartupTrace}); the pipeline it
 * returns is the same.
 *
 * <p>Since 26.4 pipelines are compiled by the pipeline builder, once per subpass they are drawn in;
 * its asynchronous compile runs this one on the executor, so both are covered here.
 *
 * <p>While Lightwork is switched off (VulkanOnly), a pipeline that was built with Lightwork's
 * shaders before the backend was known (vanilla's and Sodium's, built as their classes load) is
 * compiled with its original shaders, so the game draws exactly as without Lightwork.
 */
@Mixin(PipelineBuilder.class)
abstract class PipelineBuilderMixin {
    @WrapMethod(method = "compilePipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;Lcom/mojang/blaze3d/pipeline/ShaderSource;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline$Pending;")
    private CompiledRenderPipeline.Pending lightwork$fallBackToOriginalShaders(RenderPipeline pipeline, RenderPassLayout.Subpass subpass,
        ShaderSource shaderSource, Operation<CompiledRenderPipeline.Pending> original) {
        if (VulkanOnly.switchedOff()) {
            // Pipelines built before the backend was known carry Lightwork's shaders; the game gets its own.
            RenderPipeline vanilla = PipelineVariants.fallbackFor(pipeline);
            return original.call(vanilla != null ? vanilla : pipeline, subpass, shaderSource);
        }
        long requested = System.nanoTime();
        CompiledRenderPipeline.Pending pending;
        try (SlowBuilds.Build _ = SlowBuilds.start(pipeline.getLocation().toString())) {
            pending = original.call(pipeline, subpass, shaderSource);
        }
        if (pending != CompiledRenderPipeline.Pending.NULL) {
            return StartupTrace.timed(pipeline, pending, requested);
        }
        if (EarlyPipelines.aheadOfItsTime()) {
            return pending;
        }
        RenderFeature owner = PipelineOwners.ownerOf(pipeline);
        if (owner == null || AmbientVariants.isOne(pipeline) || TracedSunVariants.isOne(pipeline) || ReflectionVariants.isOne(pipeline)) {
            return pending;
        }
        RenderPipeline fallback = PipelineVariants.fallbackFor(pipeline);
        RenderFeatureStatus.compileFailed(owner, "A Lightwork shader failed to compile (" + pipeline.getLocation() + "); see the log",
            fallback != null);
        if (fallback == null) {
            LightworkClient.LOG.error("Shader for {} failed to compile; {} is off", pipeline.getLocation(), owner);
            return pending;
        }
        LightworkClient.LOG.error("Shader for {} failed to compile; using the original shader", pipeline.getLocation());
        return ((PipelineBuilder) (Object) this).compilePipeline(fallback, subpass, shaderSource);
    }
}
