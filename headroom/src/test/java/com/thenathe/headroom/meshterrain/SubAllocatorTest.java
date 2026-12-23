package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SubAllocatorTest {
    private record Part(int start, int size) {
    }

    @Test
    @DisplayName("parts never overlap, and once all are free the whole room is one gap again")
    void neverOverlaps() {
        Random random = new Random(14);
        SubAllocator allocator = new SubAllocator(1000);
        BitSet taken = new BitSet();
        List<Part> parts = new ArrayList<>();
        int refused = 0;
        for (int step = 0; step < 20_000; step++) {
            if (parts.isEmpty() || random.nextInt(100) < 55) {
                int size = random.nextInt(1, 40);
                int start = allocator.allocate(size);
                if (start == SubAllocator.NONE) {
                    refused++;
                    if (allocator.capacity() < 4000) {
                        allocator.grow(allocator.capacity() + 500);
                    }
                    continue;
                }
                assertTrue(start + size <= allocator.capacity());
                assertEquals(-1, firstTaken(taken, start, size), "the part was already taken");
                taken.set(start, start + size);
                parts.add(new Part(start, size));
            } else {
                Part part = parts.remove(random.nextInt(parts.size()));
                allocator.free(part.start(), part.size());
                taken.clear(part.start(), part.start() + part.size());
            }
            assertEquals(taken.cardinality(), allocator.used());
        }
        assertTrue(refused > 0, "it was never full");

        parts.forEach(part -> allocator.free(part.start(), part.size()));
        assertEquals(0, allocator.used());
        assertEquals(0, allocator.allocate(allocator.capacity()));
    }

    private static int firstTaken(BitSet taken, int start, int size) {
        int next = taken.nextSetBit(start);
        return next >= 0 && next < start + size ? next : -1;
    }

    @Test
    @DisplayName("the smallest gap that is large enough is used, and refusing changes nothing")
    void usesTheBestGap() {
        SubAllocator allocator = new SubAllocator(100);
        int large = allocator.allocate(30);
        allocator.allocate(10);
        int small = allocator.allocate(12);
        allocator.allocate(48);
        assertEquals(SubAllocator.NONE, allocator.allocate(1));
        allocator.free(large, 30);
        allocator.free(small, 12);
        assertEquals(small, allocator.allocate(11));
        assertEquals(SubAllocator.NONE, allocator.allocate(31));
        assertEquals(large, allocator.allocate(30));
    }

    @Test
    @DisplayName("what was not handed out can't be given back")
    void noticesMistakes() {
        SubAllocator allocator = new SubAllocator(100);
        int start = allocator.allocate(20);
        allocator.free(start, 20);
        assertThrows(IllegalArgumentException.class, () -> allocator.free(start, 20));
        assertThrows(IllegalArgumentException.class, () -> allocator.free(90, 20));
        assertThrows(IllegalArgumentException.class, () -> allocator.allocate(0));
        assertThrows(IllegalArgumentException.class, () -> allocator.grow(100));
    }
}
