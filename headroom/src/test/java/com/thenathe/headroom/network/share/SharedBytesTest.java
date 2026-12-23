package com.thenathe.headroom.network.share;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.PacketDeflater;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Random;
import java.util.zip.Deflater;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SharedBytesTest {
    private int written;

    private ByteBuf write(SharedBytes shared, EmbeddedChannel channel) {
        ByteBuf output = Unpooled.buffer();
        output.writeByte(9);
        shared.write(channel, output, buffer -> {
            written++;
            buffer.writeBytes(new byte[] {1, 2, 3});
        });
        return output.skipBytes(1);
    }

    @Test
    @DisplayName("a packet is written and compressed once, and everyone gets the same bytes")
    void sharesBytes() {
        SharedBytes shared = new SharedBytes(NetworkRows.SHARED_CHUNKS);
        int[] compressed = {0};
        for (int player = 0; player < 3; player++) {
            EmbeddedChannel channel = new EmbeddedChannel();
            ByteBuf input = write(shared, channel);
            assertArrayEquals(new byte[] {1, 2, 3}, ByteBufUtil.getBytes(input));
            SharedBytes toCompress = SharedBytes.justWritten(channel, input, NetworkRows.SHARED_CHUNKS);
            assertNotNull(toCompress);
            ByteBuf output = Unpooled.buffer();
            toCompress.compress(input, output, () -> {
                compressed[0]++;
                input.skipBytes(3);
                output.writeByte(42);
            });
            assertArrayEquals(new byte[] {42}, ByteBufUtil.getBytes(output));
            assertEquals(0, input.readableBytes());
        }
        assertEquals(1, written);
        assertEquals(1, compressed[0]);
    }

    @Test
    @DisplayName("bytes that another mod changed on the way are compressed on their own")
    void noticesChanges() {
        SharedBytes shared = new SharedBytes(NetworkRows.SHARED_CHUNKS);
        EmbeddedChannel channel = new EmbeddedChannel();
        ByteBuf input = write(shared, channel);
        assertNull(SharedBytes.justWritten(channel, input, NetworkRows.SHARED_ENTITY_PACKETS));
        input.setByte(input.readerIndex(), 7);
        assertNull(SharedBytes.justWritten(channel, input, NetworkRows.SHARED_CHUNKS));
        input.setByte(input.readerIndex(), 1);
        assertNull(SharedBytes.justWritten(channel, input, NetworkRows.SHARED_CHUNKS), "it is only for the packet right after");
    }

    /** The game's way. */
    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater();
        deflater.setInput(input);
        deflater.finish();
        ByteBuf output = Unpooled.buffer();
        byte[] portion = new byte[8192];
        while (!deflater.finished()) {
            output.writeBytes(portion, 0, deflater.deflate(portion));
        }
        deflater.end();
        return ByteBufUtil.getBytes(output);
    }

    @Test
    @DisplayName("compressing in place gives the game's bytes, for every size and kind of buffer")
    void compressesTheSame() {
        Random random = new Random(7);
        Deflater deflater = new Deflater();
        for (int size : new int[] {1, 256, 4000, 70_000, 900_000}) {
            for (int variety : new int[] {1, 5, 256}) {
                byte[] bytes = new byte[size];
                for (int index = 0; index < size; index++) {
                    bytes[index] = (byte) random.nextInt(variety);
                }
                for (boolean isDirect : new boolean[] {true, false}) {
                    ByteBuf input = isDirect ? ByteBufAllocator.DEFAULT.directBuffer() : ByteBufAllocator.DEFAULT.heapBuffer();
                    ByteBuf output = isDirect ? ByteBufAllocator.DEFAULT.directBuffer() : ByteBufAllocator.DEFAULT.heapBuffer();
                    input.writeBytes(bytes);
                    output.writeByte(3);
                    PacketDeflater.deflate(deflater, input, output);
                    assertArrayEquals(deflate(bytes), ByteBufUtil.getBytes(output.skipBytes(1)));
                    assertEquals(0, input.readableBytes());
                    input.release();
                    output.release();
                }
            }
        }
    }
}
