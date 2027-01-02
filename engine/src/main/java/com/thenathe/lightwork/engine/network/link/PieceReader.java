package com.thenathe.lightwork.engine.network.link;

import com.google.common.hash.HashCode;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.VarInt;
import org.jspecify.annotations.Nullable;

/** Reads what {@link PieceWriter} writes, and keeps the pieces for when they are only named. */
final class PieceReader {
    private final PieceMemory<byte[]> memory;

    PieceReader(int mostBytes) {
        memory = new PieceMemory<>(mostBytes);
    }

    /** Null if a piece is named that isn't here. The others are kept all the same, as the server counts on it. */
    @Nullable List<byte[]> read(ByteBuf input) {
        int count = VarInt.read(input);
        List<byte[]> pieces = new ArrayList<>();
        boolean isWhole = true;
        for (int index = 0; index < count; index++) {
            int size = VarInt.read(input);
            byte[] piece;
            if (size == 0) {
                byte[] name = ByteForm.take(input.readSlice(PieceMemory.NAME_BYTES));
                piece = memory.get(HashCode.fromBytes(name));
                isWhole &= piece != null;
            } else {
                piece = ByteForm.take(input.readSlice(size));
                if (size >= PieceMemory.SMALLEST) {
                    memory.put(PieceMemory.name(piece), piece, size);
                }
            }
            pieces.add(piece);
        }
        return isWhole ? pieces : null;
    }

    static List<byte[]> readWhole(ByteBuf input) {
        int count = VarInt.read(input);
        List<byte[]> pieces = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            pieces.add(ByteForm.take(input.readSlice(VarInt.read(input))));
        }
        return pieces;
    }
}
