package com.thenathe.litelights.mixin.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.feature.shapes.LayerShape;
import com.thenathe.litelights.render.feature.shapes.LayerShapes;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelFeatureRenderer.Submit.class)
abstract class ModelSubmitMixin implements LayerShapes.Submit {
    @Shadow
    @Final
    private RenderType renderType;
    /** Not null for the cracks of a block that is being broken. */
    @Shadow
    @Final
    private PoseStack.@Nullable Pose sheetedDecalPose;
    @Unique
    private @Nullable LayerShape litelights$shape;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void litelights$findShape(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff() && sheetedDecalPose == null) {
            litelights$shape = LayerShapes.submitted(renderType);
        }
    }

    @Override
    public @Nullable LayerShape litelights$shape() {
        return litelights$shape;
    }
}
