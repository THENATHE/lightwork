package com.thenathe.lightwork.engine.network.link;

import org.jspecify.annotations.Nullable;

/**
 * What a player was sent in pieces. Their game may ask for a chunk again when it lacks a piece, but only as often as it was
 * sent one that way: chunks that are on their way when the first is asked for are lacking too, and anything past that didn't
 * come from us.
 */
final class SentPieces {
    /** Null once the player's game has lost a piece. */
    private @Nullable PieceWriter writer = new PieceWriter(PieceMemory.BYTES);
    private long unanswered;

    boolean isLost() {
        return writer == null;
    }

    /** What to write the next chunk with. */
    PieceWriter next() {
        if (writer == null) {
            throw new IllegalStateException("The player's game has lost a piece");
        }
        unanswered++;
        return writer;
    }

    /** The player's game says that it lacks a piece. Returns whether it can, and doesn't get any more pieces if so. */
    boolean lose() {
        if (unanswered <= 0) {
            return false;
        }
        unanswered--;
        writer = null;
        return true;
    }
}
