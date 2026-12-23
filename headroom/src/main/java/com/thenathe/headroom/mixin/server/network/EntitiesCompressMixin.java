package com.thenathe.headroom.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.share.SharedBytes;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Around {@link CompressionMixin}, whose result it keeps. */
@Mixin(value = CompressionEncoder.class, priority = 1100)
abstract class EntitiesCompressMixin {
    @Shadow
    private int threshold;

    @WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V")
    private void headroom$compressEntitiesOnce(ChannelHandlerContext context, ByteBuf input, ByteBuf output, Operation<Void> original) {
        SharedBytes shared = SharedBytes.justWritten(context.channel(), input, NetworkRows.SHARED_ENTITY_PACKETS);
        if (shared == null || input.readableBytes() < threshold) {
            original.call(context, input, output);
        } else {
            shared.compress(input, output, () -> original.call(context, input, output));
        }
    }
}
