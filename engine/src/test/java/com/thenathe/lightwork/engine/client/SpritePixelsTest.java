package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.Deflater;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SpritePixelsTest {
    private final Deflater deflater = new Deflater(Deflater.BEST_SPEED);

    @AfterEach
    void end() {
        deflater.end();
    }

    @Test
    @DisplayName("an image comes back as it was, one after another with the same deflater")
    void comesBack() {
        Random random = new Random(3);
        for (int side : new int[] {16, 32, 128, 512}) {
            ByteBuffer pixels = ByteBuffer.allocateDirect(side * side * 4);
            int[] palette = random.ints(6).toArray();
            while (pixels.hasRemaining()) {
                pixels.putInt(palette[random.nextInt(palette.length)]);
            }
            pixels.flip();
            byte[] packed = SpritePixels.pack(pixels.duplicate(), deflater);
            assertNotNull(packed, side + " pixels wide");
            assertTrue(packed.length <= pixels.remaining() * 3 / 4);
            ByteBuffer unpacked = ByteBuffer.allocateDirect(pixels.remaining());
            SpritePixels.unpack(packed, unpacked);
            assertEquals(pixels, unpacked.flip(), side + " pixels wide");
        }
    }

    @Test
    @DisplayName("tiny images and noise stay as they are, and the next image isn't harmed by it")
    void notWorthIt() {
        assertNull(SpritePixels.pack(ByteBuffer.allocateDirect(256), deflater));
        byte[] noise = new byte[4096];
        new Random(5).nextBytes(noise);
        ByteBuffer direct = ByteBuffer.allocateDirect(noise.length).put(noise).flip();
        assertNull(SpritePixels.pack(direct, deflater));

        ByteBuffer empty = ByteBuffer.allocateDirect(4096);
        ByteBuffer unpacked = ByteBuffer.allocateDirect(4096);
        SpritePixels.unpack(SpritePixels.pack(empty.duplicate(), deflater), unpacked);
        assertEquals(empty, unpacked.flip());
    }

    @Test
    @DisplayName("half an image is noticed")
    void cutShort() {
        byte[] packed = SpritePixels.pack(ByteBuffer.allocateDirect(4096), deflater);
        assertThrows(IllegalStateException.class, () -> SpritePixels.unpack(Arrays.copyOf(packed, packed.length / 2), ByteBuffer.allocateDirect(4096)));
    }
}
