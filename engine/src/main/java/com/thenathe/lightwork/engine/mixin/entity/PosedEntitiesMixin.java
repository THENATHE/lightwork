package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.MobInstancing;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class PosedEntitiesMixin {
    @WrapOperation(method = "submitEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void lightwork$submitEntity(EntityRenderDispatcher dispatcher, EntityRenderState state, CameraRenderState camera, double x, double y,
                                       double z, PoseStack pose, SubmitNodeCollector output, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
            return;
        }
        MobInstancing.startMob(state, true);
        try {
            original.call(dispatcher, state, camera, x, y, z, pose, output);
        } finally {
            MobInstancing.endMob();
        }
    }
}
