package com.thenathe.headroom.mixin.meshterrain;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import org.lwjgl.vulkan.VK10;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanConst.class)
abstract class VulkanConstMixin {
    /** A mesh shader has no vertex input. It reads Sodium's vertices as plain data. */
    @ModifyReturnValue(method = "bufferUsageToVk", at = @At("RETURN"))
    private static int headroom$readableByMeshShaders(int flags, int usage) {
        return (usage & GpuBuffer.USAGE_VERTEX) != 0 ? flags | VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT : flags;
    }
}
