package com.thenathe.lightwork.engine.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MissingChunksTest {
    /** Knows what it is told of, unless it is {@code isDeaf}. */
    private static final class Renderer implements MissingChunks.NearRenderer {
        private final LongSet complete = new LongOpenHashSet();
        private final LongSet known = new LongOpenHashSet();
        private final LongList added = new LongArrayList();
        private boolean isDeaf;

        @Override
        public LongCollection complete() {
            return complete;
        }

        @Override
        public boolean knows(long chunk) {
            return known.contains(chunk);
        }

        @Override
        public void add(long chunk) {
            added.add(chunk);
            if (!isDeaf) {
                known.add(chunk);
            }
        }
    }

    private final Renderer renderer = new Renderer();
    private final MissingChunks chunks = new MissingChunks();

    @Test
    @DisplayName("a chunk is only missing when it still is at the next look")
    void waitsForASecondLook() {
        renderer.complete.add(1L);
        renderer.complete.add(2L);
        assertEquals(0, chunks.look(renderer));
        // the renderer got to one of them by itself
        renderer.known.add(1L);
        assertEquals(1, chunks.look(renderer));
        assertEquals(LongList.of(2L), renderer.added);
        assertEquals(0, chunks.look(renderer));
    }

    @Test
    @DisplayName("a chunk that left and came back is looked at twice again")
    void startsAnewForAChunkThatLeft() {
        renderer.complete.add(1L);
        chunks.look(renderer);
        renderer.complete.remove(1L);
        chunks.look(renderer);
        renderer.complete.add(1L);
        assertEquals(0, chunks.look(renderer));
        assertEquals(1, chunks.look(renderer));
    }

    @Test
    @DisplayName("a renderer that never takes a chunk is asked twice, not for ever")
    void givesUp() {
        renderer.isDeaf = true;
        renderer.complete.add(1L);
        for (int look = 0; look < 50; look++) {
            chunks.look(renderer);
        }
        assertEquals(LongList.of(1L, 1L), renderer.added);
    }
}
