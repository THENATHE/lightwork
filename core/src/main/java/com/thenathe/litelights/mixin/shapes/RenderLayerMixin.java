package com.thenathe.litelights.mixin.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderLayer.class)
abstract class RenderLayerMixin {
    @Inject(method = "renderColoredCutoutModel", at = @At("HEAD"))
    private static void litelights$countLayers(Model<?> model, Identifier texture, PoseStack pose, SubmitNodeCollector collector, int light,
                                               LivingEntityRenderState state, int color, int order, CallbackInfo callback) {
        LayerShapes.setLevel(order);
    }
}
