package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What keeps rays inside of the tables, as shaders follow addresses that nothing checks. */
class KindTablesTest {
    private static KindTables.Face face(int mask) {
        return new KindTables.Face(new float[] {0, 0, 0.5f}, new float[] {1, 0, 0}, new float[] {0, 1, 0}, new float[2], new float[] {16, 0}, new float[] {0, 16}, mask);
    }

    @Test
    void tablesThatWereFilledAreWhole() {
        KindTables tables = new KindTables();
        assertDoesNotThrow(tables::check);
        int mask = tables.mask(new KindTables.Alpha(16, 16, new boolean[256]));
        tables.kind(List.of(face(mask)), List.of());
        tables.kind(List.of(), List.of(new KindTables.Box(0, 0, 0, 1, 0.5f, 1)));
        assertEquals(2, tables.kindCount());
        assertDoesNotThrow(tables::check);
    }

    @Test
    void holesThatAreNotThereAreFound() {
        KindTables tables = new KindTables();
        tables.kind(List.of(face(400)), List.of());
        assertThrows(IllegalStateException.class, tables::check);
    }

    @Test
    void aNumberFromBeforeAReloadThatLeftFewerKindsFindsOneWithoutShapes() {
        int[] before = kinds(5);
        int[] now = KindTables.padded(kinds(2), before.length / GridFormat.KIND_WORDS);

        for (int kind = 2; kind < 5; kind++) {
            assertEquals(0, now[kind * GridFormat.KIND_WORDS + 1] & GridFormat.KIND_COUNT_MASK, "shapes of kind " + kind);
        }
        assertArrayEquals(kinds(2), Arrays.copyOf(now, 2 * GridFormat.KIND_WORDS));
    }

    @Test
    void moreKindsThanBeforeAllStay() {
        assertArrayEquals(kinds(5), KindTables.padded(kinds(5), 2));
    }

    @Test
    void plantsOfTheSameShapeThatTheWindMovesInAnotherWayAreKindsOfTheirOwn() {
        KindTables tables = new KindTables();
        List<KindTables.Box> shape = List.of(new KindTables.Box(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f));
        int still = tables.kind(List.of(), shape);
        int grass = tables.kind(List.of(), shape, GridFormat.KIND_SWAYS_AS_GRASS);
        int upper = tables.kind(List.of(), shape, GridFormat.KIND_SWAYS_AS_GRASS | GridFormat.KIND_IS_UPPER_HALF);

        assertEquals(3, tables.kindCount());
        assertEquals(grass, tables.kind(List.of(), shape, GridFormat.KIND_SWAYS_AS_GRASS));
        assertEquals(1, tables.kindWords()[still * GridFormat.KIND_WORDS + 1]);
        assertEquals(1 | GridFormat.KIND_SWAYS_AS_GRASS, tables.kindWords()[grass * GridFormat.KIND_WORDS + 1]);
        assertEquals(1 | GridFormat.KIND_SWAYS_AS_GRASS | GridFormat.KIND_IS_UPPER_HALF, tables.kindWords()[upper * GridFormat.KIND_WORDS + 1]);
    }

    private static int[] kinds(int count) {
        KindTables tables = new KindTables();
        for (int i = 0; i < count; i++) {
            float height = (i + 1) / 16.0f;
            assertEquals(i, tables.kind(List.of(), List.of(new KindTables.Box(0.0f, 0.0f, 0.0f, 1.0f, height, 1.0f))));
        }
        return tables.kindWords();
    }
}
