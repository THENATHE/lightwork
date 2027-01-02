package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.SharedBytes;
import com.thenathe.lightwork.engine.network.share.Sharing;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.codec.StreamCodec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PacketEncoder.class)
abstract class EntitiesWriteMixin {
    @WrapOperation(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/codec/StreamCodec;encode(Ljava/lang/Object;Ljava/lang/Object;)V"))
    private void lightwork$writeOnce(StreamCodec<?, ?> codec, Object output, Object packet, Operation<Void> original,
            @Local(argsOnly = true) ChannelHandlerContext context) {
        SharedBytes shared = packet instanceof ShareablePacket shareable ? shareable.lightwork$sharedBytes() : null;
        if (shared != null && shared.isFor(Sharing.ENTITIES) && NetworkRows.SHARED_ENTITY_PACKETS.isActive()) {
            shared.write(context.channel(), (ByteBuf) output, buffer -> original.call(codec, buffer, packet));
        } else {
            original.call(codec, output, packet);
        }
    }
}
