package com.thenathe.lightwork.mixin.hdr;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.GpuFormat;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.hdr.HdrOutput;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The sky's and the clouds' own targets hold parts of the picture, so they get its format. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererHdrMixin {
    @ModifyExpressionValue(method = "render",
        at = @At(value = "FIELD", target = "Lcom/mojang/renderpearl/api/GpuFormat;RGBA8_UNORM:Lcom/mojang/renderpearl/api/GpuFormat;"))
    private GpuFormat lightwork$pictureFormat(GpuFormat original) {
        if (VulkanOnly.switchedOff()) {
            return original;
        }
        return HdrOutput.halfFloats() ? HdrOutput.pictureFormat() : original;
    }
}
