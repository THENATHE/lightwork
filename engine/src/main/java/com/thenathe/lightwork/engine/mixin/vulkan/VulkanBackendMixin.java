package com.thenathe.lightwork.engine.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanPhysicalDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.thenathe.lightwork.engine.vulkan.OptionalFeatures;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import org.lwjgl.vulkan.VkDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A driver that can't make the device with what we ask for gets a second chance without it, as the game would do without Vulkan otherwise. */
@Mixin(VulkanBackend.class)
abstract class VulkanBackendMixin {
    @WrapMethod(method = "createDevice(Ljava/lang/String;ILcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;")
    private GpuDevice lightwork$tryWithoutOurFeatures(String applicationName, int applicationVersion, GpuDebugOptions debugOptions,
                                                     Operation<GpuDevice> original) throws Exception {
        try {
            return original.call(applicationName, applicationVersion, debugOptions);
        } catch (Exception failure) {
            if (OptionalFeatures.leaveOutAfter(failure)) {
                try {
                    return original.call(applicationName, applicationVersion, debugOptions);
                } catch (Exception secondFailure) {
                    SafeStart.deviceRefused();
                    throw secondFailure;
                }
            }
            SafeStart.deviceRefused();
            throw failure;
        }
    }

    @Inject(method = "createDevice(Lcom/mojang/renderpearl/backend/vulkan/init/FeatureSet;Lcom/mojang/renderpearl/backend/vulkan/VulkanPhysicalDevice;)Lorg/lwjgl/vulkan/VkDevice;",
            at = @At("HEAD"))
    private static void lightwork$noteTheAttempt(FeatureSet features, VulkanPhysicalDevice physicalDevice, CallbackInfoReturnable<VkDevice> callback)
            throws BackendCreationException {
        OptionalFeatures.deviceStarting(physicalDevice, features);
    }
}
