package com.thenathe.litelights.mixin.shapes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.litelights.render.feature.shapes.LayerShape;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelPart.class)
abstract class ModelPartMixin {
    @Shadow
    @Final
    private List<ModelPart.Cube> cubes;

    /** Around the call and not at the start of what is called, where other mods put their own way of building boxes. */
    @WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/geom/ModelPart;compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void litelights$drawShape(ModelPart part, PoseStack.Pose pose, VertexConsumer output, int light, int overlay, int color, Operation<Void> original) {
        LayerShape shape = LayerShapes.building();
        if (shape == null || !shape.draw(part, cubes, pose, output, light, overlay, color)) {
            original.call(part, pose, output, light, overlay, color);
        }
    }
}
