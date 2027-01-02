package com.thenathe.lightwork.engine.network.link;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.VarInt;
import org.jspecify.annotations.Nullable;

/**
 * The game packs the blocks of a section and the heights of a chunk into longs, where equal blocks look different from one
 * place to the next. Compression finds little in that. Here every value starts at a byte of its own, which takes more room
 * before compression and less after it. Reading it back gives the same bytes as before, down to the last one.
 *
 * <p>Whatever doesn't look the way the game writes it, such as the sections of a mod, is kept as it is.
 */
final class ByteForm {
    private static final int BLOCKS = 4096;
    private static final int BIOMES = 64;
    private static final int COLUMNS = 256;
    /** From more bits on, the values are numbers from the game's own list, and there is no palette. */
    private static final int MOST_BLOCK_PALETTE_BITS = 8;
    private static final int MOST_BIOME_PALETTE_BITS = 3;
    /** The number of blocks and of fluids that aren't air. */
    private static final int SECTION_HEAD = 4;

    private ByteForm() {
    }

    /** Takes one section off {@code input}, or returns null and leaves it alone if this isn't one the game wrote. */
    static byte @Nullable [] packSection(ByteBuf input) {
        int start = input.readerIndex();
        ByteBuf output = Unpooled.buffer(BLOCKS + 256);
        try {
            output.writeBytes(input, SECTION_HEAD);
            if (packContainer(input, output, BLOCKS, MOST_BLOCK_PALETTE_BITS) && packContainer(input, output, BIOMES, MOST_BIOME_PALETTE_BITS)) {
                return take(output);
            }
        } catch (RuntimeException unlikeTheGame) {
            // read past the end, or a number that can't be
        }
        input.readerIndex(start);
        return null;
    }

    static void unpackSection(ByteBuf input, ByteBuf output) {
        output.writeBytes(input, SECTION_HEAD);
        unpackContainer(input, output, BLOCKS, MOST_BLOCK_PALETTE_BITS);
        unpackContainer(input, output, BIOMES, MOST_BIOME_PALETTE_BITS);
    }

    private static boolean packContainer(ByteBuf input, ByteBuf output, int values, int mostPaletteBits) {
        int bits = input.readByte();
        if (bits < 0 || bits > 16) {
            return false;
        }
        output.writeByte(bits);
        copyPalette(input, output, bits, mostPaletteBits);
        return bits == 0 || unpackLongs(input, output, values, bits);
    }

    private static void unpackContainer(ByteBuf input, ByteBuf output, int values, int mostPaletteBits) {
        int bits = input.readByte();
        output.writeByte(bits);
        copyPalette(input, output, bits, mostPaletteBits);
        if (bits > 0) {
            packLongs(input, output, values, bits);
        }
    }

    private static void copyPalette(ByteBuf input, ByteBuf output, int bits, int mostPaletteBits) {
        if (bits > mostPaletteBits) {
            return;
        }
        int entries = bits == 0 ? 1 : copyVarInt(input, output);
        for (int entry = 0; entry < entries; entry++) {
            copyVarInt(input, output);
        }
    }

    private static int copyVarInt(ByteBuf input, ByteBuf output) {
        int start = input.readerIndex();
        int value = VarInt.read(input);
        output.writeBytes(input, start, input.readerIndex() - start);
        return value;
    }

    /** The low bytes of all values and then, if they need them, the high ones. False if the unused bits aren't empty. */
    private static boolean unpackLongs(ByteBuf input, ByteBuf output, int values, int bits) {
        int perLong = Long.SIZE / bits;
        long mask = (1L << bits) - 1;
        int start = output.writerIndex();
        int bytes = bits > Byte.SIZE ? 2 : 1;
        output.writeZero(values * bytes);
        for (int value = 0; value < values; ) {
            long packed = input.readLong();
            for (int place = 0; place < perLong && value < values; place++, value++) {
                output.setByte(start + value, (int) (packed & mask));
                if (bytes == 2) {
                    output.setByte(start + values + value, (int) ((packed & mask) >> Byte.SIZE));
                }
                packed >>>= bits;
            }
            if (packed != 0) {
                return false;
            }
        }
        return true;
    }

    private static void packLongs(ByteBuf input, ByteBuf output, int values, int bits) {
        int perLong = Long.SIZE / bits;
        int start = input.readerIndex();
        int bytes = bits > Byte.SIZE ? 2 : 1;
        input.skipBytes(values * bytes);
        for (int first = 0; first < values; first += perLong) {
            long packed = 0;
            for (int value = Math.min(first + perLong, values) - 1; value >= first; value--) {
                int number = input.getUnsignedByte(start + value) | (bytes == 2 ? input.getUnsignedByte(start + values + value) << Byte.SIZE : 0);
                packed = packed << bits | number;
            }
            output.writeLong(packed);
        }
    }

    /** The heights of the 256 columns, each as the difference to the one before. Starts with 0 if they are kept as they are. */
    static void packHeights(long[] heights, ByteBuf output) {
        int bits = bitsOfHeights(heights.length);
        int start = output.writerIndex();
        if (bits > 0) {
            output.writeByte(bits);
            int perLong = Long.SIZE / bits;
            long mask = (1L << bits) - 1;
            int before = 0;
            boolean isWhole = true;
            for (int column = 0; column < COLUMNS; column++) {
                long packed = heights[column / perLong] >>> column % perLong * bits;
                int height = (int) (packed & mask);
                int step = height - before;
                VarInt.write(output, step << 1 ^ step >> 31);
                before = height;
                boolean isLastInLong = column % perLong == perLong - 1 || column == COLUMNS - 1;
                isWhole &= !isLastInLong || packed >>> bits == 0;
            }
            if (isWhole) {
                return;
            }
            output.writerIndex(start);
        }
        output.writeByte(0);
        VarInt.write(output, heights.length);
        for (long packed : heights) {
            output.writeLong(packed);
        }
    }

    static long[] unpackHeights(ByteBuf input) {
        int bits = input.readByte();
        if (bits == 0) {
            long[] heights = new long[VarInt.read(input)];
            for (int index = 0; index < heights.length; index++) {
                heights[index] = input.readLong();
            }
            return heights;
        }
        int perLong = Long.SIZE / bits;
        long[] heights = new long[(COLUMNS + perLong - 1) / perLong];
        int height = 0;
        for (int column = 0; column < COLUMNS; column++) {
            int step = VarInt.read(input);
            height += step >>> 1 ^ -(step & 1);
            heights[column / perLong] |= (long) height << column % perLong * bits;
        }
        return heights;
    }

    /** With which size of a value 256 of them fill that many longs, or 0. */
    private static int bitsOfHeights(int longs) {
        for (int bits = 1; bits <= 16; bits++) {
            int perLong = Long.SIZE / bits;
            if ((COLUMNS + perLong - 1) / perLong == longs) {
                return bits;
            }
        }
        return 0;
    }

    static byte[] take(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }
}
