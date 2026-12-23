package com.thenathe.litelights.render.feature.clouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.layeredclouds.LayeredFaces;
import org.junit.jupiter.api.Test;

/** The Layered clouds' face buffers: always whole faces, and never too small for the build they are made for. */
class LayeredBufferSizeTest {
    @Test
    void holdsWholeFaces() {
        // 1527180 bytes, from an odd number of faces, was a size Vulkan allows no view of.
        for (int faces : new int[] {0, 1, 2, 8_191, 8_192, 127_265, 127_266, 163_778, 1_000_001}) {
            long size = LayeredDraw.bufferSize(faces);
            assertEquals(0L, size % LayeredFaces.BYTES, faces + " faces");
            assertTrue(size >= (long) faces * LayeredFaces.BYTES, faces + " faces");
        }
    }
}
