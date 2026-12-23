package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.litelights.api.VulkanOnly;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PipelineBuilder.class)
abstract class PipelineBuilderMixin {
    @Shadow
    @Final
    private GpuDevice device;

    @Shadow
    @Final
    private GlslCompiler compiler;

    @Inject(method = "generateBackendCreateInfo", at = @At("RETURN"))
    private void headroom$keepVertexShader(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource sources,
                                           CallbackInfoReturnable<CompiledRenderPipeline.CreateInfo> callback) {
        if (!VulkanOnly.switchedOff() && callback.getReturnValue() != null) {
            MeshTerrain.keepVertexShader(pipeline, sources, compiler, device.getDeviceInfo(), callback.getReturnValue());
        }
    }
}
