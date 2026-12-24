package com.thenathe.litelights.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.pipeline.EarlyPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game compiles a pipeline it doesn't have yet in the middle of the frame that first draws with it. Those that
 * were compiled ahead of that ({@link EarlyPipelines}) are taken from there instead.
 */
@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
    @WrapOperation(method = "get(Lcom/mojang/blaze3d/pipeline/PipelineCache$Key;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/PipelineBuilder;compilePipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;Lcom/mojang/blaze3d/pipeline/ShaderSource;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline$Pending;"))
    private CompiledRenderPipeline.Pending litelights$takeEarlyPipeline(PipelineBuilder builder, RenderPipeline pipeline,
        RenderPassLayout.Subpass subpass, ShaderSource shaders, Operation<CompiledRenderPipeline.Pending> original) {
        if (!VulkanOnly.switchedOff()) {
            CompiledRenderPipeline early = EarlyPipelines.take(builder, shaders, pipeline, subpass);
            if (early != null) {
                return () -> early;
            }
        }
        return original.call(builder, pipeline, subpass, shaders);
    }

    /** Before the shaders' text is let go of, which a worker may still be reading. */
    @Inject(method = "close", at = @At("HEAD"))
    private void litelights$dropEarlyPipelines(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            EarlyPipelines.closing((PipelineCache) (Object) this);
        }
    }
}
