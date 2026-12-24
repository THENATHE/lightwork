package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Set;
import java.util.TreeSet;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/** Written by Sodium's own encoder, so that a change of its format shows here. */
class MeshContentsTest {
    private static ByteBuffer quad(int skyLevel, float[]... corners) {
        ChunkVertexEncoder.Vertex[] vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();

        for (int i = 0; i < vertices.length; i++) {
            vertices[i].x = corners[i][0];
            vertices[i].y = corners[i][1];
            vertices[i].z = corners[i][2];
            vertices[i].light = skyLevel * 16 << 16 | 15 * 16;
        }

        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * CompactChunkVertex.STRIDE).order(ByteOrder.nativeOrder());
        new CompactChunkVertex().getEncoder().write(MemoryUtil.memAddress(buffer), 0, vertices, 0);
        return buffer;
    }

    /** The upper side of a block, or as much of it as is asked for. */
    private static ByteBuffer top(float x, float y, float z, float width, int skyLevel) {
        return quad(skyLevel, new float[] {x, y, z}, new float[] {x, y, z + width}, new float[] {x + width, y, z + width}, new float[] {x + width, y, z});
    }

    private static Set<String> touched(ByteBuffer buffer) {
        long[] bits = MeshContents.touchedBy(buffer);
        Set<String> blocks = new TreeSet<>();

        for (int i = 0; i < 4096; i++) {
            if ((bits[i / 64] >>> i % 64 & 1L) != 0L) {
                blocks.add((i & 15) + " " + (i >> 8) + " " + (i >> 4 & 15));
            }
        }

        return blocks;
    }

    @Test
    void lightOfTheSkyIsFound() {
        assertFalse(MeshContents.isSkylit(top(3, 4, 5, 1, 0)));
        assertTrue(MeshContents.isSkylit(top(3, 4, 5, 1, 1)));
        assertTrue(MeshContents.isSkylit(top(3, 4, 5, 1, 15)));
    }

    @Test
    void faceBetweenTwoBlocksTouchesBoth() {
        assertEquals(Set.of("3 3 5", "3 4 5"), touched(top(3, 4, 5, 1, 0)));
    }

    @Test
    void surfaceOfWaterIsInItsBlock() {
        assertEquals(Set.of("3 3 5"), touched(top(3, 3.875F, 5, 1, 0)));
    }

    @Test
    void facesAtTheBorderCountForTheBlockInside() {
        assertEquals(Set.of("0 15 0"), touched(top(0, 16, 0, 1, 0)));
        assertEquals(Set.of("15 0 15"), touched(top(15, 0, 15, 1, 0)));
    }

    @Test
    void nothingIsTouchedWithoutFaces() {
        assertEquals(Set.of(), touched(null));
    }
}
