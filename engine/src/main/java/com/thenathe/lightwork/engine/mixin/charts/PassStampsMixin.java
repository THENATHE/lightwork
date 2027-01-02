package com.thenathe.lightwork.engine.mixin.charts;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import com.thenathe.lightwork.engine.charts.GpuStamps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every render pass goes through here, the game's, Lightwork's and those of other mods. */
@Mixin(FrontendCommandEncoder.class)
abstract class PassStampsMixin {
    @Inject(method = "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;",
            at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/api/CommandEncoderBackend;createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/backend/api/RenderPassBackend;"))
    private void lightwork$stampBegin(RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPass> info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.beginPass(descriptor.label());
        }
    }

    @Inject(method = "submitRenderPass", at = @At("RETURN"))
    private void lightwork$stampEnd(CallbackInfo info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.end();
        }
    }
}
