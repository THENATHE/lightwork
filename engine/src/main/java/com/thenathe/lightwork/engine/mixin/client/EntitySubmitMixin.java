package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TinyLayers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class EntitySubmitMixin {
    @Inject(method = "submitEntities", at = @At("HEAD"))
    private void lightwork$startFrame(PoseStack pose, LevelRenderState level, SubmitNodeCollector output, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            TinyLayers.startFrame(level.cameraRenderState.projectionMatrix.m11(), Minecraft.getInstance().gameRenderer.mainRenderTarget().height);
        }
    }

    @WrapOperation(method = "submitEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void lightwork$submitWithDetail(EntityRenderDispatcher dispatcher, EntityRenderState state, CameraRenderState camera, double x, double y,
                                           double z, PoseStack pose, SubmitNodeCollector output, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
            return;
        }
        TinyLayers.startEntity(state);
        try {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
        } finally {
            TinyLayers.endEntity();
        }
    }
}
