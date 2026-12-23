package com.thenathe.headroom.mixin.client;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.thenathe.headroom.client.CountedUse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PipelineCache.class)
abstract class PipelineUseMixin {
    @Inject(method = "get(Lcom/mojang/blaze3d/pipeline/PipelineCache$Key;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;", at = @At("HEAD"))
    private void headroom$noteUse(PipelineCache.Key key, CallbackInfoReturnable<?> callback) {
        ((CountedUse) key.pipeline()).headroom$use();
    }
}
