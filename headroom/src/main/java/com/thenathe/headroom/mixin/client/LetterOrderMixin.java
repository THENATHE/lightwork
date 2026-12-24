package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.client.SignLetters;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class LetterOrderMixin {
    @WrapOperation(method = "getOrAddDraw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderType;sortOnUpload()Z"))
    private boolean headroom$leaveSignsInOrder(RenderType type, Operation<Boolean> original) {
        return original.call(type) && (VulkanOnly.switchedOff() || !SignLetters.keepOrder(type));
    }
}
