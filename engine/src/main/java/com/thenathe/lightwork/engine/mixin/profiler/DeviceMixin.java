package com.thenathe.lightwork.engine.mixin.profiler;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.GraphicsMemory;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The labels are only passed on to the backend while debugging, so they are read here. */
@Mixin(FrontendGpuDevice.class)
abstract class DeviceMixin {
    @Inject(method = "createTexture(Ljava/util/function/Supplier;ILcom/mojang/renderpearl/api/GpuFormat;IIII)Lcom/mojang/renderpearl/api/textures/GpuTexture;", at = @At("RETURN"))
    private void lightwork$noteTexture(Supplier<String> label, int usage, GpuFormat format, int width, int height, int layers, int levels,
            CallbackInfoReturnable<GpuTexture> info) {
        if (!VulkanOnly.switchedOff()) {
            GraphicsMemory.note(info.getReturnValue(), label == null ? null : label.get());
        }
    }

    @Inject(method = "createTexture(Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII)Lcom/mojang/renderpearl/api/textures/GpuTexture;", at = @At("RETURN"))
    private void lightwork$noteNamedTexture(String label, int usage, GpuFormat format, int width, int height, int layers, int levels,
            CallbackInfoReturnable<GpuTexture> info) {
        if (!VulkanOnly.switchedOff()) {
            GraphicsMemory.note(info.getReturnValue(), label);
        }
    }

    @Inject(method = "createBuffer(Ljava/util/function/Supplier;IJ)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;", at = @At("RETURN"))
    private void lightwork$noteBuffer(Supplier<String> label, int usage, long size, CallbackInfoReturnable<GpuBuffer> info) {
        if (!VulkanOnly.switchedOff()) {
            GraphicsMemory.note(info.getReturnValue(), label == null ? null : label.get());
        }
    }

    @Inject(method = "createBuffer(Ljava/util/function/Supplier;ILjava/nio/ByteBuffer;)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;", at = @At("RETURN"))
    private void lightwork$noteFilledBuffer(Supplier<String> label, int usage, ByteBuffer data, CallbackInfoReturnable<GpuBuffer> info) {
        if (!VulkanOnly.switchedOff()) {
            GraphicsMemory.note(info.getReturnValue(), label == null ? null : label.get());
        }
    }
}
