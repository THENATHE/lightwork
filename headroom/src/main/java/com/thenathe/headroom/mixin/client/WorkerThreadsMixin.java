package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.WorkerThreads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The threads of the game's own pool (Util.makeExecutor). Mods with one of their own, such as C2ME, set theirs themselves. */
@Mixin(targets = "net.minecraft.util.Util$2")
abstract class WorkerThreadsMixin {
    @Inject(method = "onStart", at = @At("HEAD"))
    private void headroom$noteWorker(CallbackInfo callback) {
        WorkerThreads.begins();
    }
}
