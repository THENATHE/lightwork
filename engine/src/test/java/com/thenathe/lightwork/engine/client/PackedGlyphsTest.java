package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PackedGlyphsTest {
    private record Letter(int[] rows, int left, int right) implements PackedGlyphs.Source {
        @Override
        public int lightwork$row(int index) {
            return rows[index];
        }

        @Override
        public int lightwork$left() {
            return left;
        }

        @Override
        public int lightwork$right() {
            return right;
        }
    }

    @Test
    @DisplayName("letters of every width come through as they were, in any order")
    void everyWidth() {
        Random random = new Random(5);
        Map<Integer, Letter> letters = new HashMap<>();
        for (int i = 0; i < 3000; i++) {
            int width = new int[] {8, 16, 24, 32}[random.nextInt(4)];
            int[] rows = random.ints(16).map(bits -> bits << 32 - width).toArray();
            letters.put(random.nextInt(0x110000), new Letter(rows, random.nextInt(4), width - 1 - random.nextInt(4)));
        }
        PackedGlyphs packed = new PackedGlyphs(letters.keySet().stream().mapToInt(Integer::intValue).toArray(), letters::get);
        letters.forEach((codepoint, letter) -> assertTrue(packed.isSame(codepoint, letter), () -> "letter " + codepoint));
        assertEquals(letters.keySet(), packed.getSupportedGlyphs());

        int first = letters.keySet().iterator().next();
        Letter letter = letters.get(first);
        assertEquals((letter.right() - letter.left() + 1) / 2 + 1, packed.getGlyph(first).info().getAdvance());
        assertNull(packed.getGlyph(0x110000));
        letter.rows()[3] ^= 1 << 31;
        assertFalse(packed.isSame(first, letter), "a changed letter is noticed");
    }

    @Test
    @DisplayName("pixels outside a letter's bits are empty")
    void unpack() {
        IntBuffer pixels = IntBuffer.allocate(6);
        PackedGlyphs.unpack(0b101 << 29, -1, 4, pixels);
        assertArrayEquals(new int[] {0, -1, 0, -1, 0, 0}, pixels.array());
        pixels.clear();
        PackedGlyphs.unpack(0b11, 29, 34, pixels);
        assertArrayEquals(new int[] {0, -1, -1, 0, 0, 0}, pixels.array());
    }
}
