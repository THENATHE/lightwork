package com.thenathe.lightwork.engine.network.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.Deflater;
import net.minecraft.network.VarInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChunkFormTest {
    private final Random random = new Random(42);

    /** As the game's bit storage does it: values never go across two longs. */
    private long[] pack(int values, int bits) {
        int perLong = 64 / bits;
        long[] longs = new long[(values + perLong - 1) / perLong];
        int value = 0;
        for (int index = 0; index < values; index++) {
            if (random.nextInt(4) == 0) {
                value = random.nextInt(1 << bits);
            }
            longs[index / perLong] |= (long) value << index % perLong * bits;
        }
        return longs;
    }

    private void writeContainer(ByteBuf output, int values, int bits, int mostPaletteBits) {
        output.writeByte(bits);
        if (bits == 0) {
            VarInt.write(output, 12345);
            return;
        }
        if (bits <= mostPaletteBits) {
            VarInt.write(output, 1 << bits);
            for (int entry = 0; entry < 1 << bits; entry++) {
                VarInt.write(output, random.nextInt(30000));
            }
        }
        for (long packed : pack(values, bits)) {
            output.writeLong(packed);
        }
    }

    private void writeSection(ByteBuf output, int blockBits, int biomeBits) {
        output.writeShort(random.nextInt(4097));
        output.writeShort(0);
        writeContainer(output, 4096, blockBits, 8);
        writeContainer(output, 64, biomeBits, 3);
    }

    private void writeBlocks(ByteBuf output, ByteBuf sections, int heightBits) {
        VarInt.write(output, 2);
        for (int map = 0; map < 2; map++) {
            VarInt.write(output, map * 4);
            long[] heights = pack(256, heightBits);
            VarInt.write(output, heights.length);
            for (long packed : heights) {
                output.writeLong(packed);
            }
        }
        VarInt.write(output, sections.readableBytes());
        output.writeBytes(sections);
        output.writeBytes(new byte[] {1, 2, 3, 4, 5, 6, 7});
    }

    private ByteBuf light(int skyLayers, int blockLayers) {
        ByteBuf output = Unpooled.buffer();
        for (int mask = 0; mask < 4; mask++) {
            VarInt.write(output, mask);
            output.writeBytes(new byte[mask]);
        }
        for (int count : new int[] {skyLayers, blockLayers}) {
            VarInt.write(output, count);
            for (int layer = 0; layer < count; layer++) {
                byte[] levels = new byte[2048];
                random.nextBytes(levels);
                VarInt.write(output, levels.length);
                output.writeBytes(levels);
            }
        }
        return output;
    }

    private static byte[] all(ByteBuf... parts) {
        return ByteForm.take(Unpooled.wrappedBuffer(parts));
    }

    private static List<byte[]> assertSame(ByteBuf blocks, ByteBuf light) {
        byte[] expected = all(blocks.duplicate(), light.duplicate());
        List<byte[]> pieces = ChunkForm.split(blocks.duplicate(), light.duplicate());
        ByteBuf joined = Unpooled.buffer();
        ChunkForm.join(pieces, joined);
        assertArrayEquals(expected, all(joined));
        return pieces;
    }

    @Test
    @DisplayName("every size of value the game uses comes back byte for byte")
    void keepsEveryByte() {
        ByteBuf sections = Unpooled.buffer();
        for (int blockBits : new int[] {0, 4, 5, 6, 7, 8, 15, 16}) {
            for (int biomeBits : new int[] {0, 1, 2, 3, 7}) {
                writeSection(sections, blockBits, biomeBits);
            }
        }
        for (int heightBits : new int[] {8, 9, 10, 11, 12}) {
            ByteBuf blocks = Unpooled.buffer();
            writeBlocks(blocks, sections.duplicate(), heightBits);
            List<byte[]> pieces = assertSame(blocks, light(3, 2));
            assertEquals(1 + 40 + 5, pieces.size());
        }
    }

    @Test
    @DisplayName("sections that a mod writes in its own way are kept as they are")
    void keepsForeignSections() {
        for (int size : new int[] {1, 3, 500, 9000}) {
            byte[] foreign = new byte[size];
            random.nextBytes(foreign);
            foreign[0] = 1;
            ByteBuf sections = Unpooled.buffer();
            writeSection(sections, 5, 1);
            sections.writeBytes(foreign);
            ByteBuf blocks = Unpooled.buffer();
            writeBlocks(blocks, sections, 9);
            assertSame(blocks, light(0, 1));
        }
        // bits set where the game leaves them empty
        ByteBuf odd = Unpooled.buffer();
        writeSection(odd, 5, 0);
        int lastLongs = 4 + 1 + 1;
        for (int index = lastLongs; index < odd.readableBytes(); index++) {
            odd.setByte(index, 0xff);
        }
        ByteBuf blocks = Unpooled.buffer();
        writeBlocks(blocks, odd, 9);
        assertSame(blocks, light(1, 0));
    }

    @Test
    @DisplayName("a chunk without anything in it")
    void keepsEmpty() {
        ByteBuf blocks = Unpooled.buffer();
        VarInt.write(blocks, 0);
        VarInt.write(blocks, 0);
        assertEquals(1, assertSame(blocks, light(0, 0)).size());
    }

    private static int deflatedSize(byte[] bytes) {
        Deflater deflater = new Deflater();
        deflater.setInput(bytes);
        deflater.finish();
        int size = 0;
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            size += deflater.deflate(buffer);
        }
        deflater.end();
        return size;
    }

    @Test
    @DisplayName("land like the game's compresses to less")
    void compressesBetter() {
        ByteBuf sections = Unpooled.buffer();
        for (int section = 0; section < 8; section++) {
            writeSection(sections, 5, 1);
        }
        ByteBuf blocks = Unpooled.buffer();
        writeBlocks(blocks, sections, 9);
        ByteBuf light = light(0, 0);
        int before = deflatedSize(all(blocks.duplicate(), light.duplicate()));
        ByteBuf output = Unpooled.buffer();
        PieceWriter.writeWhole(ChunkForm.split(blocks, light), output);
        int after = deflatedSize(all(output));
        assertTrue(after < before, before + " bytes became " + after);
    }

    private List<byte[]> pieces(int... seeds) {
        List<byte[]> pieces = new ArrayList<>();
        for (int seed : seeds) {
            byte[] piece = new byte[1000];
            new Random(seed).nextBytes(piece);
            pieces.add(piece);
        }
        return pieces;
    }

    @Test
    @DisplayName("a piece is sent once, and both sides let go of the same ones")
    void remembersPieces() {
        PieceWriter writer = new PieceWriter(20_000);
        PieceReader reader = new PieceReader(20_000);
        int named = 0;
        for (int round = 0; round < 500; round++) {
            List<byte[]> pieces = pieces(random.nextInt(40), random.nextInt(40), random.nextInt(8));
            pieces.add(new byte[] {(byte) round});
            ByteBuf sent = Unpooled.buffer();
            writer.write(pieces, sent);
            named += sent.readableBytes() < 3000 ? 1 : 0;
            List<byte[]> read = reader.read(sent);
            assertNotNull(read, "round " + round);
            assertEquals(pieces.size(), read.size());
            for (int index = 0; index < pieces.size(); index++) {
                assertArrayEquals(pieces.get(index), read.get(index));
            }
        }
        assertTrue(named > 200, "only " + named + " rounds had a piece that was known");
    }

    @Test
    @DisplayName("a name that isn't known is noticed")
    void noticesMissingPieces() {
        PieceWriter writer = new PieceWriter(20_000);
        writer.write(pieces(1), Unpooled.buffer());
        ByteBuf sent = Unpooled.buffer();
        writer.write(pieces(1, 2), sent);
        PieceReader reader = new PieceReader(20_000);
        assertNull(reader.read(sent));
        ByteBuf next = Unpooled.buffer();
        writer.write(pieces(2), next);
        assertNotNull(reader.read(next));
    }
}
