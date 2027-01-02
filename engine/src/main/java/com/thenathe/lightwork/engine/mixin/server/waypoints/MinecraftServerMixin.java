package com.thenathe.lightwork.engine.mixin.server.waypoints;

import com.thenathe.lightwork.engine.server.waypoints.LateWaypoints;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    @Shadow
    public abstract Iterable<ServerLevel> getAllLevels();

    /** After everything that moves players in a tick, and before the tick's packets leave. Also with the row off, for marks from before. */
    @Inject(method = "tickChildren", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=send chunks"))
    private void lightwork$updateWaypoints(BooleanSupplier haveTime, CallbackInfo info) {
        for (ServerLevel level : getAllLevels()) {
            ((LateWaypoints.Holder) level.getWaypointManager()).lightwork$updateMoved();
        }
    }
}
