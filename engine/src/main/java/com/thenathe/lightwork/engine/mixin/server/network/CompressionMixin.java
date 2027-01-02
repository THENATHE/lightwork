package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.PacketDeflater;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import java.util.zip.Deflater;
import net.minecraft.network.CompressionEncoder;
import net.minecraft.network.VarInt;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(CompressionEncoder.class)
abstract class CompressionMixin {
    @Unique
    private static final int LIGHTWORK$MOST_BYTES = 8388608;

    @Shadow
    @Final
    private Deflater deflater;
    @Shadow
    private int threshold;

    @Unique
    private boolean lightwork$isFast;

    @WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V")
    private void lightwork$compressInPlace(ChannelHandlerContext context, ByteBuf input, ByteBuf output, Operation<Void> original) {
        int size = input.readableBytes();
        lightwork$setLevel();
        if (size < threshold || size > LIGHTWORK$MOST_BYTES || !NetworkRows.COMPRESSION.isActive()) {
            original.call(context, input, output);
            return;
        }
        int start = output.writerIndex();
        ByteBuf before = input.duplicate();
        VarInt.write(output, size);
        if (!PacketDeflater.deflate(deflater, input, output)) {
            output.writerIndex(start);
            original.call(context, input, output);
        } else if (CheckMode.isOn()) {
            ByteBuf expected = Unpooled.buffer();
            original.call(context, before, expected);
            ByteBuf right = CheckMode.compare(NetworkRows.COMPRESSION, "a compressed packet", output.slice(start, output.writerIndex() - start), () -> expected);
            if (right == expected) {
                output.writerIndex(start);
                output.writeBytes(expected);
            }
        }
    }

    @Unique
    private void lightwork$setLevel() {
        boolean isFast = NetworkRows.COMPRESSION.isActive() && NetworkRows.FAST_COMPRESSION.get();
        if (isFast != lightwork$isFast) {
            lightwork$isFast = isFast;
            deflater.setLevel(isFast ? NetworkRows.FAST_LEVEL : Deflater.DEFAULT_COMPRESSION);
        }
    }
}
