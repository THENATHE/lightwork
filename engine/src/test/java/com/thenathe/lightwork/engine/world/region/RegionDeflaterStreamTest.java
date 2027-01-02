package com.thenathe.lightwork.engine.world.region;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Random;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RegionDeflaterStreamTest {
    /** Something like a chunk: runs of the same bytes with noise in between. */
    private static byte[] chunk(int seed) {
        Random random = new Random(seed);
        byte[] bytes = new byte[random.nextInt(200_000)];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (random.nextInt(8) == 0 ? random.nextInt() : i / 64);
        }
        return bytes;
    }

    private static byte[] vanilla(byte[] chunk) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (OutputStream output = new BufferedOutputStream(new DeflaterOutputStream(packed))) {
            output.write(chunk);
        }
        return packed.toByteArray();
    }

    private static byte[] ours(byte[] chunk, int level) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (OutputStream output = new BufferedOutputStream(new RegionDeflaterStream(packed, level))) {
            output.write(chunk);
        }
        return packed.toByteArray();
    }

    @Test
    @DisplayName("chunk after chunk is packed to the same bytes, also after a quickly packed one")
    void sameBytes() throws IOException {
        for (int seed = 0; seed < 60; seed++) {
            byte[] chunk = chunk(seed);
            assertArrayEquals(vanilla(chunk), ours(chunk, Deflater.DEFAULT_COMPRESSION), "chunk " + seed);
            byte[] quick = ours(chunk, RegionDeflaterStream.FAST_LEVEL);
            assertArrayEquals(chunk, new InflaterInputStream(new ByteArrayInputStream(quick)).readAllBytes());
        }
    }

    @Test
    @DisplayName("a chunk that couldn't be written, one inside another and one that is closed twice leave nothing behind")
    void failures() throws IOException {
        OutputStream full = new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw new IOException("The disk is full");
            }
        };
        byte[] first = chunk(1);
        byte[] second = chunk(2);
        assertThrows(IOException.class, () -> {
            try (OutputStream output = new RegionDeflaterStream(full, Deflater.DEFAULT_COMPRESSION)) {
                output.write(first);
            }
        });
        ByteArrayOutputStream outer = new ByteArrayOutputStream();
        OutputStream open = new RegionDeflaterStream(outer, Deflater.DEFAULT_COMPRESSION);
        open.write(first, 0, first.length / 2);
        assertArrayEquals(vanilla(second), ours(second, Deflater.DEFAULT_COMPRESSION));
        open.write(first, first.length / 2, first.length - first.length / 2);
        open.close();
        open.close();
        assertArrayEquals(first, new InflaterInputStream(new ByteArrayInputStream(outer.toByteArray())).readAllBytes());
        assertThrows(IOException.class, () -> open.write(second));
        assertArrayEquals(vanilla(second), ours(second, Deflater.DEFAULT_COMPRESSION));
        assertTrue(outer.size() > 0);
    }
}
