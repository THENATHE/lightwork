package com.thenathe.litelights.mixin.shapes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.litelights.render.feature.shapes.LayerShape;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
abstract class ModelFeatureRendererMixin {
    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void litelights$buildShape(Model<?> model, PoseStack pose, VertexConsumer output, int light, int overlay, int color, Operation<Void> original,
                                       @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
        LayerShape shape = ((LayerShapes.Submit) (Object) submit).litelights$shape();
        if (shape == null) {
            original.call(model, pose, output, light, overlay, color);
            return;
        }
        LayerShapes.startBuilding(shape);
        try {
            original.call(model, pose, output, light, overlay, color);
        } finally {
            LayerShapes.startBuilding(null);
        }
    }
}
