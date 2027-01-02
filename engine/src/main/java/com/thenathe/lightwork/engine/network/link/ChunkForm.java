package com.thenathe.lightwork.engine.network.link;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.VarInt;

/**
 * A chunk as the game sends it, taken apart into pieces that compress well and that come up again in other chunks: its
 * sections and the light of each. {@link #join} puts the game's own bytes together again.
 *
 * <p>The first piece holds what is left: heights, block entities, which sections have light, and how many pieces follow.
 */
public final class ChunkForm {
    private static final int LIGHT_BYTES = 2048;
    private static final int LIGHT_MASKS = 4;
    private static final int KEPT = 0;
    private static final int PACKED = 1;

    private ChunkForm() {
    }

    /**
     * @param blocks what the game writes for the blocks of a chunk
     * @param light what it writes for the light
     */
    public static List<byte[]> split(ByteBuf blocks, ByteBuf light) {
        ByteBuf head = Unpooled.buffer(1024);
        int heightmaps = copyCount(blocks, head);
        for (int map = 0; map < heightmaps; map++) {
            copyCount(blocks, head);
            long[] heights = new long[VarInt.read(blocks)];
            for (int index = 0; index < heights.length; index++) {
                heights[index] = blocks.readLong();
            }
            ByteForm.packHeights(heights, head);
        }
        List<byte[]> sections = splitSections(blocks.readSlice(VarInt.read(blocks)));
        VarInt.write(head, sections.size());

        List<byte[]> layers = new ArrayList<>();
        for (int mask = 0; mask < LIGHT_MASKS; mask++) {
            head.writeBytes(light, copyCount(light, head));
        }
        for (int kind = 0; kind < 2; kind++) {
            int count = copyCount(light, head);
            for (int layer = 0; layer < count; layer++) {
                if (VarInt.read(light) != LIGHT_BYTES) {
                    throw new IllegalArgumentException("Light of an unknown size");
                }
                layers.add(ByteForm.take(light.readSlice(LIGHT_BYTES)));
            }
        }
        head.writeBytes(blocks);

        List<byte[]> pieces = new ArrayList<>(1 + sections.size() + layers.size());
        pieces.add(ByteForm.take(head));
        pieces.addAll(sections);
        pieces.addAll(layers);
        return pieces;
    }

    /** Writes what the game would have written for the blocks and the light. */
    public static void join(List<byte[]> pieces, ByteBuf output) {
        ByteBuf head = Unpooled.wrappedBuffer(pieces.getFirst());
        int heightmaps = copyCount(head, output);
        for (int map = 0; map < heightmaps; map++) {
            copyCount(head, output);
            long[] heights = ByteForm.unpackHeights(head);
            VarInt.write(output, heights.length);
            for (long packed : heights) {
                output.writeLong(packed);
            }
        }
        int next = 1;
        ByteBuf sections = Unpooled.buffer(1 << 16);
        for (int section = VarInt.read(head); section > 0; section--) {
            ByteBuf piece = Unpooled.wrappedBuffer(pieces.get(next++));
            if (piece.readByte() == PACKED) {
                ByteForm.unpackSection(piece, sections);
            } else {
                sections.writeBytes(piece);
            }
        }
        VarInt.write(output, sections.readableBytes());
        output.writeBytes(sections);

        ByteBuf light = Unpooled.buffer(1 << 16);
        for (int mask = 0; mask < LIGHT_MASKS; mask++) {
            light.writeBytes(head, copyCount(head, light));
        }
        for (int kind = 0; kind < 2; kind++) {
            for (int layer = copyCount(head, light); layer > 0; layer--) {
                VarInt.write(light, LIGHT_BYTES);
                light.writeBytes(pieces.get(next++));
            }
        }
        // what is left of the first piece are the block entities, which come before the light
        output.writeBytes(head);
        output.writeBytes(light);
    }

    /** Every section with a byte in front that says how it is written. */
    private static List<byte[]> splitSections(ByteBuf input) {
        List<byte[]> sections = new ArrayList<>();
        while (input.isReadable()) {
            byte[] packed = ByteForm.packSection(input);
            boolean isPacked = packed != null;
            byte[] section = isPacked ? packed : ByteForm.take(input);
            byte[] piece = new byte[section.length + 1];
            piece[0] = (byte) (isPacked ? PACKED : KEPT);
            System.arraycopy(section, 0, piece, 1, section.length);
            sections.add(piece);
        }
        return sections;
    }

    private static int copyCount(ByteBuf input, ByteBuf output) {
        int count = VarInt.read(input);
        VarInt.write(output, count);
        return count;
    }
}
