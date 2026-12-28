package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TableWritesTest {
    private static final int PLACES = 16;
    private static final int WORDS = 4;

    @Test
    void aNewTableIsSentInOnePiece() {
        TableWrites writes = new TableWrites();
        writes.start(PLACES, WORDS);
        writes.empty(3);
        writes.fill(3, new int[] {1, 2, 3, 4});
        List<TableWrites.Piece> pieces = writes.take();
        assertEquals(1, pieces.size());
        assertEquals(0L, pieces.getFirst().firstWord());
        int[] expected = new int[PLACES * WORDS];
        System.arraycopy(new int[] {1, 2, 3, 4}, 0, expected, 3 * WORDS, WORDS);
        assertArrayEquals(expected, pieces.getFirst().words());
        assertTrue(writes.take().isEmpty());
    }

    /** A column that leaves its place to another one in the same frame. */
    @Test
    void aPlaceIsSentOnceAsItEndsUp() {
        TableWrites writes = new TableWrites();
        writes.start(PLACES, WORDS);
        writes.take();
        writes.empty(5);
        writes.fill(5, new int[] {7, 7, 7, 7});
        writes.fill(6, new int[] {8, 8, 8, 8});
        writes.empty(6);
        List<TableWrites.Piece> pieces = writes.take();
        assertEquals(2, pieces.size());
        assertArrayEquals(new int[] {7, 7, 7, 7}, pieces.get(0).words());
        assertArrayEquals(new int[WORDS], pieces.get(1).words());
    }

    @Test
    void theOrderOfThePiecesNeverMatters() {
        Random random = new Random(26);
        TableWrites writes = new TableWrites();
        int[] wanted = new int[PLACES * WORDS];
        int[] sent = new int[PLACES * WORDS];
        for (int frame = 0; frame < 200; frame++) {
            if (frame % 50 == 0) {
                writes.start(PLACES, WORDS);
                wanted = new int[PLACES * WORDS];
                sent = random.ints(sent.length).toArray();
            }
            for (int change = random.nextInt(12); change > 0; change--) {
                int place = random.nextInt(PLACES);
                int[] words = random.nextBoolean() ? new int[WORDS] : random.ints(WORDS).toArray();
                if (words[0] == 0) {
                    writes.empty(place);
                } else {
                    writes.fill(place, words);
                }
                System.arraycopy(words, 0, wanted, place * WORDS, WORDS);
            }
            BitSet touched = new BitSet();
            for (TableWrites.Piece piece : writes.take().reversed()) {
                int from = (int) piece.firstWord();
                assertEquals(-1, firstTouched(touched, from, piece.words().length));
                touched.set(from, from + piece.words().length);
                System.arraycopy(piece.words(), 0, sent, from, piece.words().length);
            }
            assertArrayEquals(wanted, sent);
        }
    }

    private static int firstTouched(BitSet touched, int from, int length) {
        int next = touched.nextSetBit(from);
        return next >= 0 && next < from + length ? next : -1;
    }
}
