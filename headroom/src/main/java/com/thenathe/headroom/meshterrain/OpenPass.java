package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import org.jspecify.annotations.Nullable;
import org.lwjgl.vulkan.VkCommandBuffer;

/** The game's render pass on Vulkan, for recording commands of our own between its draws. */
public interface OpenPass {
    VkCommandBuffer headroom$commands();

    @Nullable VulkanRenderPipeline headroom$pipeline();

    int headroom$width();

    int headroom$height();

    /** Binds what the bound pipeline's shaders read, which the game otherwise does with the next draw. */
    void headroom$bindDescriptors();
}
