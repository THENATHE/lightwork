package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.DrawnModels;
import com.thenathe.lightwork.engine.entity.ModelSubmit;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ModelFeatureRenderer.Submit.class, BlockModelFeatureRenderer.Submit.class, ItemFeatureRenderer.Submit.class,
        MovingBlockFeatureRenderer.Submit.class, CustomFeatureRenderer.Submit.class})
abstract class SubmitMixin implements ModelSubmit {
    @Unique
    private DrawnModels.@Nullable Model lightwork$model;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void lightwork$rememberModel(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            lightwork$model = DrawnModels.submitting();
        }
    }

    @Override
    public DrawnModels.@Nullable Model lightwork$model() {
        return lightwork$model;
    }
}
