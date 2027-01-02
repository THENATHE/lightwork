package com.thenathe.lightwork.engine.network.share;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.network.link.SharedForm;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * What a packet for several players is on the wire. The first connection that writes it leaves its bytes here, before and
 * after compression, and the others copy them. A connection that comes while another is at it waits for the result, which
 * takes no longer than doing the same work itself.
 */
public final class SharedBytes {
    private record Compressed(byte[] bytes, Class<?> compressor) {
    }

    private final Sharing sharing;
    private final Object writing = new Object();
    private final Object compressing = new Object();
    private volatile byte @Nullable [] written;
    private volatile @Nullable Compressed compressed;
    private @Nullable SharedForm form;

    public SharedBytes(Sharing sharing) {
        this.sharing = sharing;
    }

    public boolean isFor(Sharing other) {
        return sharing == other;
    }

    /** The same chunk in our own form. Only used on the server's thread. */
    public SharedForm form() {
        if (form == null) {
            form = new SharedForm();
        }
        return form;
    }

    public void write(Channel channel, ByteBuf output, Consumer<ByteBuf> original) {
        byte[] known = written;
        if (known == null) {
            synchronized (writing) {
                known = written;
                if (known == null) {
                    int start = output.writerIndex();
                    original.accept(output);
                    written = ByteBufUtil.getBytes(output, start, output.writerIndex() - start);
                }
            }
        }
        if (known != null) {
            sharing.reused().add();
            if (CheckMode.isOn()) {
                ByteBuf fresh = Unpooled.buffer(known.length);
                original.accept(fresh);
                known = ByteBufUtil.getBytes(CheckMode.compare(sharing.row(), "the bytes of a packet", Unpooled.wrappedBuffer(known), () -> fresh));
            }
            output.writeBytes(known);
        }
        SharedCompression.expect(channel, this);
    }

    /** False if a mod has changed the bytes since they were written. */
    boolean isIn(ByteBuf input) {
        byte[] bytes = written;
        return bytes != null && Unpooled.wrappedBuffer(bytes).equals(input);
    }

    /**
     * What {@code compressor} made of the bytes for another connection, or null after {@code compress} was run for this one.
     * That gives the result, or null if it can't be used for others.
     */
    byte @Nullable [] compressOnce(Class<?> compressor, Supplier<byte @Nullable []> compress) {
        Compressed known = compressed;
        if (known == null) {
            synchronized (compressing) {
                known = compressed;
                if (known == null) {
                    byte[] bytes = compress.get();
                    if (bytes != null) {
                        compressed = new Compressed(bytes, compressor);
                    }
                    return null;
                }
            }
        }
        if (known.compressor() != compressor) {
            compress.get();
            return null;
        }
        sharing.reusedCompressed().add();
        return known.bytes();
    }
}
