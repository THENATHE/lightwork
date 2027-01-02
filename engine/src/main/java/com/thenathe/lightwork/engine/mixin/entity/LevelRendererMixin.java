package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.DrawnModels;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @WrapOperation(method = "submitEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void lightwork$submitEntity(EntityRenderDispatcher dispatcher, EntityRenderState state, CameraRenderState camera, double x, double y,
                                       double z, PoseStack pose, SubmitNodeCollector output, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
            return;
        }
        DrawnModels.startSubmitting(state);
        try {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
        } finally {
            DrawnModels.endSubmitting();
        }
    }

    @WrapOperation(method = "submitBlockEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void lightwork$submitBlockEntity(BlockEntityRenderDispatcher dispatcher, BlockEntityRenderState state, PoseStack pose,
                                            SubmitNodeCollector output, CameraRenderState camera, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(dispatcher, state, pose, output, camera);
            return;
        }
        DrawnModels.startSubmitting(state);
        try {
            original.call(dispatcher, state, pose, output, camera);
        } finally {
            DrawnModels.endSubmitting();
        }
    }
}
