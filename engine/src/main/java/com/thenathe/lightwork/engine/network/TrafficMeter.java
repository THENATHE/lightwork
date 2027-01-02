package com.thenathe.lightwork.engine.network;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.network.Connection;
import net.minecraft.network.HiddenByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jspecify.annotations.Nullable;

/**
 * Counts the bytes of one connection where they enter and leave it, so after they were compressed and encrypted. In
 * singleplayer nothing is compressed, and the count is what the game hands over in memory.
 */
public final class TrafficMeter extends ChannelDuplexHandler {
    static final String NOBODY_YET = "(joining)";
    static final String THE_SERVER = "(server this game plays on)";

    private final boolean isServerSide;
    private final LongAdder sent = new LongAdder();
    private final LongAdder received = new LongAdder();
    private volatile @Nullable Connection connection;
    private volatile String name;
    private volatile boolean isClosed;

    TrafficMeter(PacketFlow inbound) {
        isServerSide = inbound == PacketFlow.SERVERBOUND;
        name = isServerSide ? NOBODY_YET : THE_SERVER;
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
        sent.add(size(message));
        super.write(context, message, promise);
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        received.add(size(message));
        super.channelRead(context, message);
    }

    @Override
    public void channelActive(ChannelHandlerContext context) throws Exception {
        connection = context.pipeline().get(Connection.class);
        super.channelActive(context);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) throws Exception {
        name();
        isClosed = true;
        super.channelInactive(context);
    }

    static int size(Object message) {
        return HiddenByteBuf.unpack(message) instanceof ByteBuf bytes ? bytes.readableBytes() : 0;
    }

    /** The player's, from when the server knows who it is. */
    public String name() {
        Connection current = connection;
        if (isServerSide && current != null && current.getPacketListener() instanceof ServerCommonPacketListenerImpl listener) {
            name = listener.getOwner().name();
        }
        return name;
    }

    public long sent() {
        return sent.sum();
    }

    public long received() {
        return received.sum();
    }

    boolean isClosed() {
        return isClosed;
    }
}
