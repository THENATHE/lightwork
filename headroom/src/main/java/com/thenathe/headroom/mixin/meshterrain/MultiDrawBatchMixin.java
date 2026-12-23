package com.thenathe.headroom.mixin.meshterrain;

import com.thenathe.headroom.meshterrain.CountedBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiDrawBatch.class)
abstract class MultiDrawBatchMixin implements CountedBatch {
    @Unique
    private int headroom$version = 1;

    @Inject(method = "clear", at = @At("HEAD"))
    private void headroom$countChange(CallbackInfo callback) {
        headroom$version++;
    }

    @Override
    public int headroom$version() {
        return headroom$version;
    }
}
