package com.thenathe.litelights.render.hdr;

import com.mojang.renderpearl.api.GpuFormat;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkImageBlit;
import org.lwjgl.vulkan.VkImageCopy;

/** Copies between the half-float picture and RGBA8 textures; light over white is cut off at white on the way down. */
public final class PictureCopy {
    private PictureCopy() {
    }

    public static boolean converts(GpuFormat from, GpuFormat to) {
        return from == GpuFormat.RGBA16_FLOAT && to == GpuFormat.RGBA8_UNORM || from == GpuFormat.RGBA8_UNORM && to == GpuFormat.RGBA16_FLOAT;
    }

    /** The same copy as {@code regions} says, pixel for pixel, as a blit. */
    public static void convert(VkCommandBuffer commands, long from, int fromLayout, long to, int toLayout, VkImageCopy.Buffer regions) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageBlit.Buffer blits = VkImageBlit.calloc(regions.remaining(), stack);
            for (int index = 0; index < blits.capacity(); index++) {
                VkImageCopy region = regions.get(regions.position() + index);
                VkImageBlit blit = blits.get(index);
                blit.srcSubresource(region.srcSubresource()).dstSubresource(region.dstSubresource());
                blit.srcOffsets(0).set(region.srcOffset());
                blit.srcOffsets(1).set(region.srcOffset().x() + region.extent().width(), region.srcOffset().y() + region.extent().height(), 1);
                blit.dstOffsets(0).set(region.dstOffset());
                blit.dstOffsets(1).set(region.dstOffset().x() + region.extent().width(), region.dstOffset().y() + region.extent().height(), 1);
            }
            VK10.vkCmdBlitImage(commands, from, fromLayout, to, toLayout, blits, VK10.VK_FILTER_NEAREST);
        }
    }
}
