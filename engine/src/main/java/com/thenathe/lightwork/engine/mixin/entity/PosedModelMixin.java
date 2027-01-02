package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.MobInstancing;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
abstract class PosedModelMixin {
    /** The draw it would have got stays empty, but takes a search and a builder. */
    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer;getVertexBuilder(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private @Nullable VertexConsumer lightwork$openNoDraw(ModelFeatureRenderer renderer, RenderType renderType, Operation<VertexConsumer> original,
                                                         @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
        return !VulkanOnly.switchedOff() && MobInstancing.isGoingToBuild(submit) ? null : original.call(renderer, renderType);
    }

    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void lightwork$leaveRoom(Model<?> model, PoseStack pose, VertexConsumer output, int light, int overlay, int color, Operation<Void> original,
                                    @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
        if (VulkanOnly.switchedOff() || !MobInstancing.build(submit, pose)) {
            original.call(model, pose, output, light, overlay, color);
        }
    }
}
