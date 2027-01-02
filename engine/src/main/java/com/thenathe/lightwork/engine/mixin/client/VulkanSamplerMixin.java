package com.thenathe.lightwork.engine.mixin.client;

import com.mojang.renderpearl.backend.vulkan.VulkanGpuSampler;
import com.thenathe.lightwork.engine.client.FastFiltering;
import org.lwjgl.vulkan.VK10;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The game's own way to ask for a sampler has no choice for this. */
@Mixin(VulkanGpuSampler.class)
abstract class VulkanSamplerMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VkSamplerCreateInfo;mipmapMode(I)Lorg/lwjgl/vulkan/VkSamplerCreateInfo;", remap = false))
    private int lightwork$readOneSize(int mode) {
        return FastFiltering.readsOneSize() ? VK10.VK_SAMPLER_MIPMAP_MODE_NEAREST : mode;
    }
}
