package com.thenathe.lightwork.engine.mixin.profiler;

import com.mojang.renderpearl.backend.vulkan.VulkanRenderPass;
import com.thenathe.lightwork.engine.profiler.RenderCounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanRenderPass.class)
abstract class RenderPassMixin {
    @Shadow
    private boolean anyDescriptorDirty;

    @Inject(method = {"draw", "drawIndexed", "drawIndirect", "drawIndexedIndirect", "multiDraw", "multiDrawIndexed"}, at = @At("HEAD"))
    private void lightwork$countDraw(CallbackInfo info) {
        RenderCounts.DRAWS.add();
    }

    @Inject(method = "setPipeline", at = @At("HEAD"))
    private void lightwork$countPipeline(CallbackInfo info) {
        RenderCounts.PIPELINES.add();
    }

    @Inject(method = "pushDescriptors", at = @At("HEAD"))
    private void lightwork$countBindings(CallbackInfo info) {
        if (anyDescriptorDirty) {
            RenderCounts.BINDINGS.add();
        }
    }
}
