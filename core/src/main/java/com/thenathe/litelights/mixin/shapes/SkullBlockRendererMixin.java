package com.thenathe.litelights.mixin.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Heads of players, placed, worn or as an item. */
@Mixin(SkullBlockRenderer.class)
abstract class SkullBlockRendererMixin {
    @Inject(method = "submitSkull", at = @At("HEAD"))
    private static void litelights$startHat(float animation, PoseStack pose, SubmitNodeCollector collector, int light, SkullModelBase model,
                                            RenderType renderType, int outlineColor, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress,
                                            CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            LayerShapes.startSkin(model.root(), pose);
        }
    }

    @Inject(method = "submitSkull", at = @At("RETURN"))
    private static void litelights$endHat(CallbackInfo callback) {
        LayerShapes.end();
    }
}
