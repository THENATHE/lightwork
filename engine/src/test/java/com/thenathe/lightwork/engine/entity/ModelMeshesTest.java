package com.thenathe.lightwork.engine.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ModelMeshesTest {
    /** Ten bits with a sign, as the shader takes them out again. */
    private static int part(int packed, int shift) {
        return packed << 22 - shift >> 22;
    }

    @Test
    void aSlantedNormalComesBackWithItsSigns() {
        for (int[] normal : new int[][] {{90, 90, 0}, {-90, 0, 90}, {-127, -1, 127}, {0, -64, -109}}) {
            int packed = ModelMeshes.slanted(normal[0], normal[1], normal[2]);
            assertEquals(normal[0], part(packed, 0));
            assertEquals(normal[1], part(packed, 10));
            assertEquals(normal[2], part(packed, 20));
            assertTrue(packed < 0, "its highest bit tells it from one of the six directions");
            assertEquals(0, packed & 1 << 30, "the bit of walls is left free");
        }
    }
}
