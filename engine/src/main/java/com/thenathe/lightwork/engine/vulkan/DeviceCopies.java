package com.thenathe.lightwork.engine.vulkan;

import java.util.function.LongConsumer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;

/** Fills buffers in the graphics card's own memory, which shaders read for every pixel. */
public final class DeviceCopies {
    /** Usage of a buffer that is written here. */
    public static final int TARGET = VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT;

    private DeviceCopies() {
    }

    /** Replaces all of {@code target} with what {@code fill} writes to the address it gets. Shaders of earlier frames still see the old contents. */
    public static void write(VkCommandBuffer commands, DeviceMemory memory, DeviceMemory.Buffer target, LongConsumer fill) {
        write(commands, memory, target, 0L, target.size, fill);
    }

    /** The same for {@code size} bytes of it from {@code offset} on. */
    public static void write(VkCommandBuffer commands, DeviceMemory memory, DeviceMemory.Buffer target, long offset, long size, LongConsumer fill) {
        DeviceMemory.Buffer source = memory.upload(size, VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT | DeviceMemory.ADDRESSABLE);
        fill.accept(source.mapped);
        long shaders = Barriers.STAGE_VERTEX | Barriers.STAGE_FRAGMENT;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Barriers.barrier(commands, stack, shaders, VK10.VK_ACCESS_SHADER_READ_BIT, Barriers.STAGE_COPY, VK10.VK_ACCESS_TRANSFER_WRITE_BIT);
            VK10.vkCmdCopyBuffer(commands, source.handle, target.handle, VkBufferCopy.calloc(1, stack).dstOffset(offset).size(size));
            Barriers.barrier(commands, stack, Barriers.STAGE_COPY, VK10.VK_ACCESS_TRANSFER_WRITE_BIT, shaders, VK10.VK_ACCESS_SHADER_READ_BIT);
        }
        source.release();
    }
}
