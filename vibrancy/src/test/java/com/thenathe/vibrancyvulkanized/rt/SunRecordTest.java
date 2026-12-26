package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Vector3f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

class SunRecordTest {
    @Test
    @DisplayName("every field is where the shader's struct has it")
    void everyFieldIsWhereTheShaderHasIt() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long record = stack.nmalloc(16, SunRecord.BYTES);
            SunRecord.clear(record);
            for (int offset = 0; offset < SunRecord.BYTES; offset += Integer.BYTES) {
                assertEquals(0, MemoryUtil.memGetInt(record + offset));
            }

            SunRecord.write(record, 1L << 40, 2L, 17L << 33, 18L, 3L, 4L, new Vector3f(5, 6, 7), 0.5F, new Vector3f(-8, -9, -10), 64F, new Vector3f(11, 12, 13),
                    SunRecord.HAS_ALL_MOBS, 16, new Vector3f(14, 15, 16), 0.25F);
            assertEquals(1L << 40, MemoryUtil.memGetLong(record));
            assertEquals(4L, MemoryUtil.memGetLong(record + 24));
            assertEquals(7F, MemoryUtil.memGetFloat(record + 40));
            assertEquals(0.5F, MemoryUtil.memGetFloat(record + 44));
            assertEquals(-10F, MemoryUtil.memGetFloat(record + 56));
            assertEquals(64F, MemoryUtil.memGetFloat(record + 60));
            assertEquals(13F, MemoryUtil.memGetFloat(record + 72));
            assertEquals(1, MemoryUtil.memGetInt(record + 76));
            assertEquals(16, MemoryUtil.memGetInt(record + 80));
            assertEquals(14F, MemoryUtil.memGetFloat(record + 96));
            assertEquals(0.25F, MemoryUtil.memGetFloat(record + 108));
            assertEquals(17L << 33, MemoryUtil.memGetLong(record + 112));
            assertEquals(18L, MemoryUtil.memGetLong(record + 120));
        }
    }
}
