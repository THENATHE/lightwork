package com.thenathe.headroom.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.entity.DrawnModels;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderTypeFeatureRenderer.class)
abstract class RenderTypeFeatureRendererMixin {
    @WrapOperation(method = "prepareGroup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/RenderTypeFeatureRenderer;buildGroup(Lnet/minecraft/client/renderer/feature/FeatureFrameContext;Ljava/util/List;)V"))
    private void headroom$buildModels(RenderTypeFeatureRenderer<?> renderer, FeatureFrameContext context, List<? extends SubmitNode> submits,
                                      Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(renderer, context, submits);
        } else {
            DrawnModels.build(submits, some -> original.call(renderer, context, some));
        }
    }
}
