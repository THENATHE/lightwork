package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.Random;
import java.util.zip.Deflater;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PacketDeflaterTest {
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
