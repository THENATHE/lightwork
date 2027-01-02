package com.thenathe.lightwork.engine.network.link;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.google.common.hash.Hashing;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The pieces of chunks that went over one connection, up to a size, with the least recently used ones let go first. The
 * server keeps only their names and the game keeps them whole. Both see the same pieces in the same order and so let go of
 * the same ones, without having to tell each other.
 *
 * @param <T> what is kept of a piece
 */
final class PieceMemory<T> {
    private record Kept<T>(T piece, int size) {
    }

    /** Smaller ones cost less to send than to name. */
    static final int SMALLEST = 64;
    static final int BYTES = 32 << 20;
    static final int NAME_BYTES = 16;
    private static final HashFunction NAMES = Hashing.murmur3_128();

    private final Map<HashCode, Kept<T>> pieces = new LinkedHashMap<>(256, 0.75F, true);
    private final int mostBytes;
    private long bytes;

    PieceMemory(int mostBytes) {
        this.mostBytes = mostBytes;
    }

    static HashCode name(byte[] piece) {
        return NAMES.hashBytes(piece);
    }

    /** Also marks it as used just now. */
    @Nullable T get(HashCode name) {
        Kept<T> kept = pieces.get(name);
        return kept == null ? null : kept.piece();
    }

    void put(HashCode name, T piece, int size) {
        Kept<T> before = pieces.put(name, new Kept<>(piece, size));
        bytes += size - (before == null ? 0 : before.size());
        var oldest = pieces.values().iterator();
        while (bytes > mostBytes) {
            bytes -= oldest.next().size();
            oldest.remove();
        }
    }

    int size() {
        return pieces.size();
    }
}
