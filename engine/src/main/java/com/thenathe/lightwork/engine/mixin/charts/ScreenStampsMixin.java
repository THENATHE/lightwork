package com.thenathe.lightwork.engine.mixin.charts;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.api.CommandEncoderBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.engine.charts.GpuStamps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before the picture is copied to the screen the graphics card waits until the monitor is done with that part of the memory. */
@Mixin(VulkanGpuSurface.class)
abstract class ScreenStampsMixin {
    @Inject(method = "blitFromTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanCommandEncoder;waitSemaphore(JJJ)V"))
    private void lightwork$stampWait(CommandEncoderBackend encoder, GpuTextureView picture, CallbackInfo info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.beginWaiting();
        }
    }

    @Inject(method = "blitFromTexture", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanCommandEncoder;waitSemaphore(JJJ)V"))
    private void lightwork$stampCopy(CommandEncoderBackend encoder, GpuTextureView picture, CallbackInfo info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.end();
            GpuSections.push("copy to the screen");
        }
    }

    @Inject(method = "blitFromTexture", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanCommandEncoder;execute(Lorg/lwjgl/vulkan/VkCommandBuffer;)V"))
    private void lightwork$stampCopied(CommandEncoderBackend encoder, GpuTextureView picture, CallbackInfo info) {
        GpuSections.pop();
    }
}
