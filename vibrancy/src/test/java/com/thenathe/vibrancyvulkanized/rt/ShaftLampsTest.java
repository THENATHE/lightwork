package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Vector3f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

class ShaftLampsTest {
    @Test
    @DisplayName("every field is where the shader's structs have it")
    void everyFieldIsWhereTheShaderHasIt() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long table = stack.nmalloc(16, ShaftLamps.HEADER_BYTES + 2 * ShaftLamps.LAMP_BYTES);
            ShaftLamps.writeHeader(table, 1L << 40, 2L, 3L, 4L, new Vector3f(5, 6, 7), 2);
            long second = table + ShaftLamps.HEADER_BYTES + ShaftLamps.LAMP_BYTES;
            ShaftLamps.writeLamp(second, new Vector3f(8, 9, 10), 14F, new Vector3f(0.5F, 0.25F, 0.125F), 16);

            assertEquals(1L << 40, MemoryUtil.memGetLong(table));
            assertEquals(4L, MemoryUtil.memGetLong(table + 24));
            assertEquals(7F, MemoryUtil.memGetFloat(table + 40));
            assertEquals(2, MemoryUtil.memGetInt(table + 44));
            assertEquals(8F, MemoryUtil.memGetFloat(table + 80));
            assertEquals(14F, MemoryUtil.memGetFloat(table + 92));
            assertEquals(0.125F, MemoryUtil.memGetFloat(table + 104));
            assertEquals(16, MemoryUtil.memGetInt(table + 108));
        }
    }

    @Test
    @DisplayName("lamps fade out in the hand and towards the last one there is room for")
    void lampsFadeAtBothEnds() {
        assertEquals(0F, ShaftLamps.fade(0.5, Double.MAX_VALUE));
        assertEquals(0.5F, ShaftLamps.fade(2, Double.MAX_VALUE));
        assertEquals(1F, ShaftLamps.fade(30, Double.MAX_VALUE));
        assertEquals(0.5F, ShaftLamps.fade(30, 33));
        assertEquals(0F, ShaftLamps.fade(30, 30));
    }
}
