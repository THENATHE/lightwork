package com.thenathe.lightwork.engine.mixin.entity;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.lightwork.api.VulkanOnly;
import net.minecraft.client.renderer.texture.TextureResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(TextureResources.class)
abstract class CopyableTextureMixin {
    /** The game never copies from its textures, and the graphics card has to be told before. */
    @ModifyArg(method = "from2dImage(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/platform/NativeImage;Lcom/mojang/renderpearl/api/textures/GpuSampler;)Lnet/minecraft/client/renderer/texture/TextureResources;",
            at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createTexture(Ljava/util/function/Supplier;ILcom/mojang/renderpearl/api/GpuFormat;IIII)Lcom/mojang/renderpearl/api/textures/GpuTexture;"),
            index = 1)
    private static int lightwork$allowCopies(int usage) {
        return VulkanOnly.switchedOff() ? usage : usage | GpuTexture.USAGE_COPY_SRC;
    }
}
