package com.thenathe.litelights.mixin.hdr;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.hdr.HdrOutput;
import java.nio.LongBuffer;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The window's swapchain: an HDR10 one while HDR is on and possible, otherwise exactly the game's. */
@Mixin(VulkanGpuSurface.class)
abstract class VulkanGpuSurfaceMixin {
    @Inject(method = "pickSwapchainSurfaceFormat", at = @At("HEAD"))
    private void litelights$lookForHdrFormat(VkSurfaceFormatKHR.Buffer formats, CallbackInfoReturnable<VkSurfaceFormatKHR> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        HdrOutput.lookForFormat(formats);
    }

    @WrapOperation(method = "configure", at = @At(value = "INVOKE",
        target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkCreateSwapchainKHR(Lorg/lwjgl/vulkan/VkDevice;Lorg/lwjgl/vulkan/VkSwapchainCreateInfoKHR;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I"))
    private int litelights$makeHdrSwapchain(VkDevice device, VkSwapchainCreateInfoKHR swapchainInfo, VkAllocationCallbacks allocator, LongBuffer swapchain,
                                            Operation<Integer> original) {
        if (VulkanOnly.switchedOff()) {
            return original.call(device, swapchainInfo, allocator, swapchain);
        }
        int usualFormat = swapchainInfo.imageFormat();
        int usualColorSpace = swapchainInfo.imageColorSpace();
        boolean hdr = HdrOutput.request(swapchainInfo);
        int result = original.call(device, swapchainInfo, allocator, swapchain);
        if (hdr && result < 0) {
            HdrOutput.refused(result);
            hdr = false;
            swapchainInfo.imageFormat(usualFormat).imageColorSpace(usualColorSpace);
            result = original.call(device, swapchainInfo, allocator, swapchain);
        }
        if (result >= 0) {
            HdrOutput.swapchainMade(device, swapchain.get(0), hdr);
        }
        return result;
    }
}
