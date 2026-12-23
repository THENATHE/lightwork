package com.thenathe.headroom.network.share;

import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.core.Optimization;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * What a packet for several players is on the wire. The first connection that writes it leaves its bytes here, before and
 * after compression, and the others copy them. Two connections that write it at the same time each do the work.
 */
public final class SharedBytes {
    /** What a connection has just written, for the step that compresses it right after. */
    private static final AttributeKey<SharedBytes> JUST_WRITTEN = AttributeKey.valueOf("headroom:just_written");

    private final Optimization row;
    private final Counter reused;
    private final Counter reusedCompressed;
    private volatile byte @Nullable [] written;
    private volatile byte @Nullable [] compressed;

    public SharedBytes(Optimization row) {
        this.row = row;
        reused = Counter.of(row.id() + ".reused");
        reusedCompressed = Counter.of(row.id() + ".reused_compressed");
    }

    public boolean isFor(Optimization other) {
        return row == other;
    }

    public void write(Channel channel, ByteBuf output, Consumer<ByteBuf> original) {
        byte[] known = written;
        if (known == null) {
            int start = output.writerIndex();
            original.accept(output);
            written = ByteBufUtil.getBytes(output, start, output.writerIndex() - start);
        } else {
            reused.add();
            if (CheckMode.isOn()) {
                ByteBuf fresh = Unpooled.buffer(known.length);
                original.accept(fresh);
                known = ByteBufUtil.getBytes(CheckMode.compare(row, "the bytes of a packet", Unpooled.wrappedBuffer(known), () -> fresh));
            }
            output.writeBytes(known);
        }
        channel.attr(JUST_WRITTEN).set(this);
    }

    /** The packet that {@code input} was written for, or null. A mod may have changed the bytes since, and then it is null as well. */
    public static @Nullable SharedBytes justWritten(Channel channel, ByteBuf input, Optimization row) {
        SharedBytes shared = channel.attr(JUST_WRITTEN).get();
        if (shared == null || shared.row != row) {
            return null;
        }
        channel.attr(JUST_WRITTEN).set(null);
        byte[] written = shared.written;
        return written != null && Unpooled.wrappedBuffer(written).equals(input) ? shared : null;
    }

    public void compress(ByteBuf input, ByteBuf output, Runnable original) {
        byte[] known = compressed;
        if (known == null) {
            int start = output.writerIndex();
            original.run();
            compressed = ByteBufUtil.getBytes(output, start, output.writerIndex() - start);
        } else {
            reusedCompressed.add();
            input.skipBytes(input.readableBytes());
            output.writeBytes(known);
        }
    }
}
