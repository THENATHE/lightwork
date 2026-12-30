package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class LampLightTest {
    /** As {@code lampOf}, {@code lampCloserShade}, {@code lampSourceOf} and {@code lampSlotOf} in {@code lamp_grid.glsl} take it apart. */
    @Test
    void oneReadHasWhatEveryPixelNeeds() {
        ByteBuffer data = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        int shadows = 255 << LampsTogether.SHADOWS_SHIFT;
        LampsTogether.putLight(data, new Vector3f(1.5F, 0.75F, 0.25F), 0.5F, 14.0F, 1.0F, 64 | shadows);
        assertEquals(16, data.position());

        assertEquals(1.5F, low(data.getInt(0)));
        assertEquals(0.75F, high(data.getInt(0)));
        assertEquals(0.25F, low(data.getInt(4)));
        assertEquals(0.5F, high(data.getInt(4)));
        assertEquals(14.0F, low(data.getInt(8)));
        assertEquals(1.0F, high(data.getInt(8)));
        assertEquals(64, data.getInt(12) & 255);
        assertEquals(255, data.getInt(12) >> 16 & 255);
    }

    // unpackHalf2x16

    private static float low(int word) {
        return Float.float16ToFloat((short) word);
    }

    private static float high(int word) {
        return Float.float16ToFloat((short) (word >> 16));
    }
}
