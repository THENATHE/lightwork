package com.thenathe.lightwork.mixin.farterrain;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.farterrain.seed.PredictionGuard;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The real world's chunks, refused to features placed on predicted land (PredictionGuard): asked
 * from a Lightwork worker, these would load or generate real chunks, or wait on the server thread.
 */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheGuardMixin {
    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), require = 0)
    private void lightwork$refuseChunkToPredictedLand(CallbackInfoReturnable<?> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("ServerChunkCache.getChunk");
    }

    @Inject(method = "getChunkNow", at = @At("HEAD"), require = 0)
    private void lightwork$refuseLoadedChunkToPredictedLand(CallbackInfoReturnable<?> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("ServerChunkCache.getChunkNow");
    }

    @Inject(method = "getChunkFuture", at = @At("HEAD"), require = 0)
    private void lightwork$refuseChunkFutureToPredictedLand(CallbackInfoReturnable<?> callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("ServerChunkCache.getChunkFuture");
    }

    @Inject(method = "blockChanged", at = @At("HEAD"), require = 0)
    private void lightwork$refuseBlockChangeFromPredictedLand(CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        PredictionGuard.refuse("ServerChunkCache.blockChanged");
    }
}
