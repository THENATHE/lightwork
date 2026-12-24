package com.thenathe.litelights.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.LiteLightsRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Has the game draw the entities next to the picture whose shadow falls into it (see UnseenCasters). */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Inject(method = "extractVisibleEntities", at = @At("HEAD"))
    private void litelights$beginUnseenCasters(Camera camera, Frustum frustum, DeltaTracker deltaTracker, LevelRenderState output,
        CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            LiteLightsRenderer.get().beginUnseenCasters(camera);
        }
    }

    @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;isEntityVisible(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDFJ)Z"))
    private boolean litelights$drawUnseenCasters(LevelExtractor extractor, Entity entity, Frustum frustum, double cameraX, double cameraY, double cameraZ,
        float partialTicks, long chunkFadeDuration, Operation<Boolean> original) {
        return original.call(extractor, entity, frustum, cameraX, cameraY, cameraZ, partialTicks, chunkFadeDuration)
            || !VulkanOnly.switchedOff() && LiteLightsRenderer.get().wantsUnseen(entity, frustum, partialTicks);
    }
}
