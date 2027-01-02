package com.thenathe.lightwork.engine.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.thenathe.lightwork.engine.mixin.vulkan.FrontendGpuDeviceAccessor;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;

/** How much memory the graphics card has. */
public final class CardMemory {
    private CardMemory() {
    }

    /** The largest heap of its own, in bytes, or 0 if the game doesn't draw with Vulkan. */
    public static long bytes() {
        if (!(RenderSystem.getDevice() instanceof FrontendGpuDevice front)
                || !(((FrontendGpuDeviceAccessor) front).getBackend() instanceof VulkanDevice device)) {
            return 0L;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var memory = VkPhysicalDeviceMemoryProperties.calloc(stack);
            VK10.vkGetPhysicalDeviceMemoryProperties(device.vkDevice().getPhysicalDevice(), memory);
            long largest = 0L;
            for (int heap = 0; heap < memory.memoryHeapCount(); heap++) {
                if ((memory.memoryHeaps(heap).flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) {
                    largest = Math.max(largest, memory.memoryHeaps(heap).size());
                }
            }
            return largest;
        }
    }
}
