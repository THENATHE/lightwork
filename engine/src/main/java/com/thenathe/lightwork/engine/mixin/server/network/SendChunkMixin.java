package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.network.link.ChunkLink;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerChunkSender.class)
abstract class SendChunkMixin {
    @WrapOperation(method = "sendChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private static void lightwork$sendSmaller(ServerGamePacketListenerImpl listener, Packet<?> packet, Operation<Void> original) {
        // a game that remembers pieces is sent those
        if (packet instanceof ClientboundLevelChunkWithLightPacket chunk && !ChunkLink.readsPieces(listener) && ChunkLink.readsWhole(listener)) {
            original.call(listener, ChunkLink.whole(listener, chunk));
        } else {
            original.call(listener, packet);
        }
    }
}
