package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.EntityNews;
import com.thenathe.lightwork.engine.network.NetworkRows;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
abstract class MotionMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("network.motion_drop.left_out");

    @Shadow
    @Final
    private Entity entity;

    /** A push, such as from a hit, goes out another way and always does. */
    @WrapWithCondition(method = "sendChanges", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerEntity$Synchronizer;sendToTrackingPlayers(Lnet/minecraft/network/protocol/Packet;)V"))
    private boolean lightwork$leaveOutSpeed(ServerEntity.Synchronizer players, Packet<?> packet) {
        if (!(packet instanceof ClientboundSetEntityMotionPacket) || !NetworkRows.MOTION_DROP.isActive() || !EntityNews.showsNoSpeed(entity)) {
            return true;
        }
        LIGHTWORK$LEFT_OUT.add();
        return false;
    }
}
