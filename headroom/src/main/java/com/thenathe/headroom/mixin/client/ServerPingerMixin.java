package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.client.StartupRows;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game asks five servers at a time, so a few that don't answer hold up all the others. */
@Mixin(ServerSelectionList.class)
abstract class ServerPingerMixin {
    @WrapOperation(method = "<clinit>", at = @At(value = "NEW", target = "(ILjava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ScheduledThreadPoolExecutor;"))
    private static ScheduledThreadPoolExecutor headroom$askMore(int threads, ThreadFactory factory, Operation<ScheduledThreadPoolExecutor> original) {
        if (!StartupRows.SERVER_LIST.isActive()) {
            return original.call(threads, factory);
        }
        ScheduledThreadPoolExecutor pinger = original.call(Math.max(threads, StartupRows.SERVERS_AT_ONCE), factory);
        pinger.setKeepAliveTime(30, TimeUnit.SECONDS);
        pinger.allowCoreThreadTimeOut(true);
        return pinger;
    }
}
