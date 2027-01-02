package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.client.ServerPings;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerSelectionList.class)
abstract class ServerPingerMixin {
    @WrapOperation(method = "<clinit>", at = @At(value = "NEW", target = "(ILjava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ScheduledThreadPoolExecutor;"))
    private static ScheduledThreadPoolExecutor lightwork$keepPinger(int threads, ThreadFactory factory, Operation<ScheduledThreadPoolExecutor> original) {
        ScheduledThreadPoolExecutor pinger = original.call(threads, factory);
        ServerPings.made(pinger);
        return pinger;
    }
}
