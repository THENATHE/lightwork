package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.BlockChanges;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chunks that go away or come back into range. */
@Mixin(ClientChunkCache.class)
abstract class ClientChunksMixin {
    @Inject(method = {"drop", "updateViewCenter", "updateViewRadius"}, at = @At("RETURN"))
    private void headroom$noteChunks(CallbackInfo callback) {
        BlockChanges.changedEverywhere();
    }
}
