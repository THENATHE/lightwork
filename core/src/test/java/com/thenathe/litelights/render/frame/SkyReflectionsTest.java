package com.thenathe.litelights.render.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.litelights.api.SkyReflections;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class SkyReflectionsTest {
    @Test
    void theFrameHasThemInTheShadersOrder() {
        FrameState frame = new FrameState();
        new SkyReflections(0.5f, new Vector3f(1, 2, 3), new Vector3f(4, 5, 6), new Vector4f(7, 8, 9, 10), new Vector3f(11, 12, 13)).write(frame.shine);
        assertEquals(new Vector4f(1, 2, 3, 0.5f), frame.shine[0]);
        assertEquals(new Vector4f(4, 5, 6, 0), frame.shine[1]);
        assertEquals(new Vector4f(7, 8, 9, 10), frame.shine[2]);
        assertEquals(new Vector4f(11, 12, 13, 0), frame.shine[3]);
    }

    @Test
    void nothingIsReflectedWithoutThem() {
        FrameState frame = new FrameState();
        SkyReflections.NONE.write(frame.shine);
        assertEquals(0.0f, frame.shine[0].w);
    }
}
