package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.WorkerThreads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The threads of the game's own pool (Util.makeExecutor). Mods with one of their own, such as C2ME, set theirs themselves. */
@Mixin(targets = "net.minecraft.util.Util$2")
abstract class WorkerThreadsMixin {
    @Inject(method = "onStart", at = @At("HEAD"))
    private void lightwork$noteWorker(CallbackInfo callback) {
        WorkerThreads.begins();
    }
}
