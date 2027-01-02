package com.thenathe.lightwork.mixin.hdr;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.hdr.HdrOutput;
import com.thenathe.lightwork.render.hdr.HdrPicture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Minecraft.class)
abstract class MinecraftHdrMixin {
    @ModifyArg(method = "renderFrame", at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/device/GpuSurface;blitFromTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private GpuTextureView lightwork$pictureForScreen(GpuTextureView picture) {
        if (VulkanOnly.switchedOff()) {
            return picture;
        }
        return HdrPicture.forScreen(picture);
    }

    /** Whether to show the window through DXGI, on Windows. */
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createSurface(JLjava/util/function/BooleanSupplier;Z)Lcom/mojang/renderpearl/api/device/GpuSurface;"))
    private boolean lightwork$surfaceForHdr(boolean preferDxgi) {
        if (VulkanOnly.switchedOff()) {
            return preferDxgi;
        }
        return preferDxgi && !HdrOutput.needsVulkanSurface();
    }
}
