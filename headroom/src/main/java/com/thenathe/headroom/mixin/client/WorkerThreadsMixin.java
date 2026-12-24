package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.client.WorkerThreads;
import java.util.concurrent.ForkJoinWorkerThread;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the game's own pool. Mods with one of their own, such as C2ME, set theirs themselves. */
@Mixin(Util.class)
abstract class WorkerThreadsMixin {
    @ModifyReturnValue(method = "lambda$makeExecutor$0", at = @At("RETURN"))
    private static ForkJoinWorkerThread headroom$lowerPriority(ForkJoinWorkerThread worker) {
        if (StartupRows.WORKER_PRIORITY.isActive()) {
            WorkerThreads.add(worker);
        }
        return worker;
    }
}
