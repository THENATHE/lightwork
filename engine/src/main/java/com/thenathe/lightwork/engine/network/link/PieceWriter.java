package com.thenathe.lightwork.engine.network.link;

import com.google.common.hash.HashCode;
import com.thenathe.lightwork.engine.core.Counter;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.VarInt;

/** Writes the pieces of chunks for one player. Those the player has already are written as their names. */
final class PieceWriter {
    private static final Counter NAMED = Counter.of("network.chunk_cache.named");
    private static final Counter SENT = Counter.of("network.chunk_cache.sent");

    private final PieceMemory<Boolean> memory;

    PieceWriter(int mostBytes) {
        memory = new PieceMemory<>(mostBytes);
    }

    /** Before each piece comes its size, or 0 and its name. */
    void write(List<byte[]> pieces, ByteBuf output) {
        VarInt.write(output, pieces.size());
        for (byte[] piece : pieces) {
            HashCode name = piece.length < PieceMemory.SMALLEST ? null : PieceMemory.name(piece);
            if (name != null && memory.get(name) != null) {
                NAMED.add();
                output.writeByte(0);
                output.writeBytes(name.asBytes());
                continue;
            }
            SENT.add();
            VarInt.write(output, piece.length);
            output.writeBytes(piece);
            if (name != null) {
                memory.put(name, true, piece.length);
            }
        }
    }

    /** For a chunk on its own. */
    static void writeWhole(List<byte[]> pieces, ByteBuf output) {
        VarInt.write(output, pieces.size());
        for (byte[] piece : pieces) {
            VarInt.write(output, piece.length);
            output.writeBytes(piece);
        }
    }
}
