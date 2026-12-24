package com.thenathe.litelights.mixin.hdr;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.hdr.HdrPicture;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Screenshots, and world icons with them, read 8-bit colours. */
@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
    @ModifyExpressionValue(method = "takeScreenshot(Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;getColorTexture()Lcom/mojang/renderpearl/api/textures/GpuTexture;"))
    private static GpuTexture litelights$readableCopy(GpuTexture picture) {
        if (VulkanOnly.switchedOff() || picture == null) {
            return picture;
        }
        return HdrPicture.forReading(picture);
    }
}
