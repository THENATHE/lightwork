package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.Backlog;
import com.thenathe.lightwork.engine.network.NetworkRows;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class SlowParticlesMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("network.slow_particles.left_out");

    /** Those that are to be seen even with few particles, and from far away, are always sent. */
    @WrapWithCondition(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private boolean lightwork$leaveOutWhenSlow(ServerGamePacketListenerImpl player, Packet<?> particles, @Local(argsOnly = true) boolean isImportant) {
        if (isImportant || !NetworkRows.SLOW_PARTICLES.isActive()) {
            return true;
        }
        Connection connection = ((SlowParticlesConnectionAccessor) player).lightwork$slowParticlesConnection();
        if (!Backlog.isOver(((SlowParticlesChannelAccessor) connection).lightwork$slowParticlesChannel(), Backlog.PARTICLES_STOP_FROM)) {
            return true;
        }
        LIGHTWORK$LEFT_OUT.add();
        return false;
    }
}
