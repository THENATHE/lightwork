package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.BlockChanges;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chunks that go away or come back into range. */
@Mixin(ClientChunkCache.class)
abstract class ClientChunksMixin {
    @Inject(method = {"drop", "updateViewCenter", "updateViewRadius"}, at = @At("RETURN"))
    private void lightwork$noteChunks(CallbackInfo callback) {
        BlockChanges.changedEverywhere();
    }
}
