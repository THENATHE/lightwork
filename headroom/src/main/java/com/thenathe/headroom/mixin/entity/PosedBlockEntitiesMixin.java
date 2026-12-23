package com.thenathe.headroom.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.headroom.entity.EntityRows;
import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class PosedBlockEntitiesMixin {
    @WrapOperation(method = "submitBlockEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void headroom$submitBlockEntity(BlockEntityRenderDispatcher dispatcher, BlockEntityRenderState state, PoseStack pose,
                                            SubmitNodeCollector output, CameraRenderState camera, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(dispatcher, state, pose, output, camera);
            return;
        }
        MobInstancing.startMob(state, EntityRows.BLOCK_ENTITY_INSTANCING.isActive());
        try {
            original.call(dispatcher, state, pose, output, camera);
        } finally {
            MobInstancing.endMob();
        }
    }
}
