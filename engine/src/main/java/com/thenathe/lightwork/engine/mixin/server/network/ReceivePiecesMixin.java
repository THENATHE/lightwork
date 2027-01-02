package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.network.link.ChunkLink;
import com.thenathe.lightwork.engine.network.link.ChunkPayload;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** In a class that both sides have. Only a game gets these chunks, and only after it has said that it reads them. */
@Mixin(Connection.class)
abstract class ReceivePiecesMixin {
    @Shadow
    private volatile @Nullable PacketListener packetListener;

    @Shadow
    public abstract void send(Packet<?> packet);

    @WrapMethod(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V")
    private void lightwork$readPieces(ChannelHandlerContext context, Packet<?> packet, Operation<Void> original) {
        if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ChunkPayload payload
                && !payload.isWhole() && packetListener != null) {
            Packet<?> chunk = ChunkLink.read(payload, packetListener, missing -> send(new ServerboundCustomPayloadPacket(missing)));
            if (chunk != null) {
                original.call(context, chunk);
            }
        } else {
            original.call(context, packet);
        }
    }
}
