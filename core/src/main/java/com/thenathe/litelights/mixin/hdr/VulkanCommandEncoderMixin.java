package com.thenathe.litelights.mixin.hdr;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.hdr.HdrOutput;
import com.thenathe.litelights.render.hdr.PictureCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkImageCopy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A plain copy can't change formats. While the picture is in half floats, whoever copies it to or
 * from an RGBA8 texture of their own, as the game and other mods may, gets one that converts.
 */
@Mixin(VulkanCommandEncoder.class)
abstract class VulkanCommandEncoderMixin {
    @WrapOperation(method = "copyTextureToTexture", at = @At(value = "INVOKE",
        target = "Lorg/lwjgl/vulkan/VK12;vkCmdCopyImage(Lorg/lwjgl/vulkan/VkCommandBuffer;JIJILorg/lwjgl/vulkan/VkImageCopy$Buffer;)V"))
    private void litelights$convertPicture(VkCommandBuffer commands, long from, int fromLayout, long to, int toLayout, VkImageCopy.Buffer regions,
                                           Operation<Void> original, @Local(argsOnly = true, ordinal = 0) GpuTexture source,
                                           @Local(argsOnly = true, ordinal = 1) GpuTexture destination) {
        if (VulkanOnly.switchedOff() || !HdrOutput.halfFloats() || !PictureCopy.converts(source.getFormat(), destination.getFormat())) {
            original.call(commands, from, fromLayout, to, toLayout, regions);
            return;
        }
        PictureCopy.convert(commands, from, fromLayout, to, toLayout, regions);
    }
}
