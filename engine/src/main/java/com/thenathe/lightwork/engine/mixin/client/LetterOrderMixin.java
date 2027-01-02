package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.SignLetters;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class LetterOrderMixin {
    @WrapOperation(method = "getOrAddDraw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderType;sortOnUpload()Z"))
    private boolean lightwork$leaveSignsInOrder(RenderType type, Operation<Boolean> original) {
        return original.call(type) && (VulkanOnly.switchedOff() || !SignLetters.keepOrder(type));
    }
}
