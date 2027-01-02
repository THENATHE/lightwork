package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.PingTimes;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class KeepAliveMixin {
    @Unique
    private static final Counter LIGHTWORK$MEASURED = Counter.of("network.accurate_ping.measured");
    /** When the question left, or 0 as long as it waits in the server's queue. */
    @Unique
    private volatile long lightwork$askedAt;

    @Shadow
    public abstract void send(Packet<?> packet, @Nullable ChannelFutureListener listener);

    /** What a tick sends goes out at its end, and the game counts that wait as part of the ping. */
    @WrapOperation(method = "keepConnectionAlive", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void lightwork$noteWhenAsked(ServerCommonPacketListenerImpl listener, Packet<?> question, Operation<Void> original) {
        lightwork$askedAt = 0;
        if (NetworkRows.ACCURATE_PING.isActive()) {
            send(question, sent -> lightwork$askedAt = Util.getMillis());
        } else {
            original.call(listener, question);
        }
    }

    @ModifyExpressionValue(method = "handleKeepAlive", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;keepAliveTime:J"))
    private long lightwork$countFromTheQuestion(long keepAliveTime) {
        return PingTimes.askedAt(keepAliveTime, lightwork$askedAt);
    }

    @ModifyExpressionValue(method = "handleKeepAlive", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;latency:I"))
    private int lightwork$startWithTheFirst(int latency, @Local int time) {
        if (!NetworkRows.ACCURATE_PING.isActive()) {
            return latency;
        }
        LIGHTWORK$MEASURED.add();
        return PingTimes.averageSoFar(latency, time);
    }
}
