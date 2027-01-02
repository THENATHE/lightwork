package com.thenathe.lightwork.engine.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanRenderPipeline.class)
abstract class VulkanRenderPipelineMixin {
    @WrapOperation(method = "compile", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VK12;vkCreateGraphicsPipelines(Lorg/lwjgl/vulkan/VkDevice;JLorg/lwjgl/vulkan/VkGraphicsPipelineCreateInfo$Buffer;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Ljava/nio/LongBuffer;)I"))
    private static int lightwork$shadeCoarsely(VkDevice vkDevice, long cache, VkGraphicsPipelineCreateInfo.Buffer info, VkAllocationCallbacks callbacks, LongBuffer made,
                                              Operation<Integer> original, @Local(argsOnly = true) VulkanDevice device,
                                              @Local(argsOnly = true) CompiledRenderPipeline.CreateInfo pipeline) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            CoarseShading.apply(device, pipeline.name(), info, stack);
            return original.call(vkDevice, cache, info, callbacks, made);
        }
    }
}
