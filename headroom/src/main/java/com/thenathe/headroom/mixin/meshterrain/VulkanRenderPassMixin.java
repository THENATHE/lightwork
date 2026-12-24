package com.thenathe.headroom.mixin.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanRenderPass;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.thenathe.headroom.meshterrain.OpenPass;
import org.jspecify.annotations.Nullable;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(VulkanRenderPass.class)
abstract class VulkanRenderPassMixin implements OpenPass {
    @Shadow
    @Final
    private VkCommandBuffer commandBuffer;

    @Shadow
    protected VulkanRenderPipeline pipeline;

    @Shadow
    private void pushDescriptors() {
    }

    @Override
    public VkCommandBuffer headroom$commands() {
        return commandBuffer;
    }

    @Override
    public @Nullable VulkanRenderPipeline headroom$pipeline() {
        return pipeline;
    }

    @Override
    public void headroom$bindDescriptors() {
        pushDescriptors();
    }
}
