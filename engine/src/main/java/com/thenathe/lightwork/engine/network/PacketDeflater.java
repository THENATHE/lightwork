package com.thenathe.lightwork.engine.network;

import com.thenathe.lightwork.engine.core.Counter;
import io.netty.buffer.ByteBuf;
import java.util.zip.Deflater;

/**
 * Compresses packets from one buffer straight into the other, where the game copies them to an array of their own first and
 * takes the result over in small portions. The result is the same, byte for byte.
 */
public final class PacketDeflater {
    private static final Counter DIRECT = Counter.of("network.compression.direct");
    private static final int LEAST_ROOM = 256;

    private PacketDeflater() {
    }

    /** False, with nothing done, if a buffer is in several parts. */
    public static boolean deflate(Deflater deflater, ByteBuf input, ByteBuf output) {
        if (input.nioBufferCount() != 1 || output.nioBufferCount() != 1) {
            return false;
        }
        DIRECT.add();
        deflater.setInput(input.nioBuffer());
        deflater.finish();
        // packets usually shrink to a third or less, and a buffer that grows is copied
        output.ensureWritable(input.readableBytes() / 3 + LEAST_ROOM);
        while (!deflater.finished()) {
            output.ensureWritable(LEAST_ROOM);
            int written = deflater.deflate(output.nioBuffer(output.writerIndex(), output.writableBytes()));
            output.writerIndex(output.writerIndex() + written);
        }
        deflater.reset();
        input.skipBytes(input.readableBytes());
        return true;
    }
}
