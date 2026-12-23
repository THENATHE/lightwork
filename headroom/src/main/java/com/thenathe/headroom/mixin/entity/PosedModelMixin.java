package com.thenathe.headroom.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
abstract class PosedModelMixin {
    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void headroom$leaveRoom(Model<?> model, PoseStack pose, VertexConsumer output, int light, int overlay, int color, Operation<Void> original,
                                    @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
        if (VulkanOnly.switchedOff() || !MobInstancing.build(submit, pose)) {
            original.call(model, pose, output, light, overlay, color);
        }
    }
}
