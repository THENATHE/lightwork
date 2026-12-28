package com.thenathe.litelights.mixin.shapes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityLayersMixin {
    private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

    @WrapOperation(method = SUBMIT, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
    private void litelights$shapeSkin(SubmitNodeCollector collector, Model<?> model, Object state, PoseStack pose, RenderType renderType, int light,
                                      int overlay, int color, @Nullable UvMapping uvMapping, int outlineColor, Operation<Void> original) {
        if (VulkanOnly.switchedOff() || !(model instanceof PlayerModel playerModel) || !(state instanceof AvatarRenderState player)) {
            original.call(collector, model, state, pose, renderType, light, overlay, color, uvMapping, outlineColor);
            return;
        }
        LayerShapes.startPlayer(playerModel, player, pose);
        original.call(collector, model, state, pose, renderType, light, overlay, color, uvMapping, outlineColor);
        LayerShapes.end();
    }

    @WrapOperation(method = SUBMIT, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void litelights$shapeLayer(RenderLayer<?, ?> layer, PoseStack pose, SubmitNodeCollector collector, int light, EntityRenderState state,
                                       float yRot, float xRot, Operation<Void> original) {
        if (!VulkanOnly.switchedOff()) {
            LayerShapes.start(layer, pose);
        }
        original.call(layer, pose, collector, light, state, yRot, xRot);
        LayerShapes.endLayer();
    }
}
