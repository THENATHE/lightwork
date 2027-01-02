package com.thenathe.lightwork.engine.mixin.entity;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.MobInstancing;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FeatureRenderDispatcher.class)
abstract class PosedUploadMixin {
    @Shadow
    @Final
    private StagedVertexBuffer stagedVertexBuffer;

    @Inject(method = "prepareFrameWithContext", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/StagedVertexBuffer;upload()V",
            shift = At.Shift.AFTER))
    private void lightwork$fillRoom(FeatureFrameContext context, SubmitNodeStorage storage,
                                   CallbackInfoReturnable<FeatureRenderDispatcher.PreparedFrame> callback) {
        if (!VulkanOnly.switchedOff()) {
            MobInstancing.afterUpload(((PosedBufferAccessor) stagedVertexBuffer).lightwork$currentVertexBuffer());
        }
    }
}
