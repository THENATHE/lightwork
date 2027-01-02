package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.AnimationThrottle;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What a mob holds or wears hangs on the parts of its model. */
@Mixin(LivingEntityRenderer.class)
abstract class LayerAnimationMixin {
    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V"))
    private void lightwork$animate(EntityModel<?> model, Object state, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(model, state);
        } else {
            AnimationThrottle.animate(model, state, () -> original.call(model, state));
        }
    }
}
