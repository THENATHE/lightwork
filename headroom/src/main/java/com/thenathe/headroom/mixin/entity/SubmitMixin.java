package com.thenathe.headroom.mixin.entity;

import com.thenathe.headroom.entity.DrawnModels;
import com.thenathe.headroom.entity.ModelSubmit;
import com.thenathe.litelights.api.VulkanOnly;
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
    private DrawnModels.@Nullable Model headroom$model;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$rememberModel(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            headroom$model = DrawnModels.submitting();
        }
    }

    @Override
    public DrawnModels.@Nullable Model headroom$model() {
        return headroom$model;
    }
}
