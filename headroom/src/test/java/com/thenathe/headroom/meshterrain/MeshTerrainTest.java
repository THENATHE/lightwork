package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MeshTerrainTest {
    @Test
    @DisplayName("the draws of a region are cut into groups that have every face once and in order")
    void cutsDrawsIntoGroups() {
        FaceGroups groups = new FaceGroups();
        groups.begin();
        // Sodium's sections can begin at any vertex
        groups.put(0, 70 * 6, 4001, 0);
        groups.put(1, 32 * 6, 8000, 0);
        groups.put(2, 0, 9000, 0);
        groups.put(3, 6, 0, 0);
        assertArrayEquals(new int[] {4001 | 31 << 27, 4129 | 31 << 27, 4257 | 5 << 27, 8000 | 31 << 27, 0}, groups.toArray());
        assertTrue(groups.areComplete());

        groups.begin();
        assertEquals(0, groups.count());
        for (int i = 0; i < 300; i++) {
            groups.put(i, 200 * 6, i * 800, 0);
        }
        int next = 0;
        for (int word : groups.toArray()) {
            assertEquals(next, word & (1 << 27) - 1);
            next += ((word >>> 27) + 1) * 4;
        }
        assertEquals(300 * 800, next);
    }

    @Test
    @DisplayName("a draw that a group can't name leaves the region to Sodium, until the next list")
    void refusesOddDraws() {
        FaceGroups groups = new FaceGroups();
        for (int[] draw : new int[][] {{3, 4}, {6, -4}, {6, (1 << 27) - 3}}) {
            groups.begin();
            groups.put(0, draw[0], draw[1], 0);
            assertFalse(groups.areComplete());
        }
        groups.begin();
        assertTrue(groups.areComplete());
    }

    @Test
    @DisplayName("pipelines for Sodium's vertices are found by what they draw, whoever made them")
    void findsTerrainPipelines() {
        VertexFormat terrain = ChunkMeshFormats.getCurrent().getVertexFormat();
        assertTrue(TerrainPipeline.hasTerrainVertices(pipeline(terrain, PrimitiveTopology.QUADS)));
        assertFalse(TerrainPipeline.hasTerrainVertices(pipeline(terrain, PrimitiveTopology.TRIANGLES)));
        assertFalse(TerrainPipeline.hasTerrainVertices(pipeline(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS)));
        assertFalse(TerrainPipeline.hasTerrainVertices(pipeline(null, PrimitiveTopology.QUADS)));
    }

    private static RenderPipeline pipeline(VertexFormat format, PrimitiveTopology topology) {
        return RenderPipeline.builder().withLocation("test").withVertexShader("test").withFragmentShader("test")
                .withVertexBinding(0, format).withPrimitiveTopology(topology).build();
    }

    @Test
    @DisplayName("the installed Sodium stores its terrain the way the shaders read it")
    void knowsSodiumsFormat() throws Exception {
        for (var file : SodiumFormat.KNOWN.entrySet()) {
            try (var stream = MeshTerrainTest.class.getResourceAsStream("/" + SodiumFormat.FOLDER + file.getKey())) {
                assertEquals(file.getValue(), SodiumFormat.hash(new String(stream.readAllBytes())), file.getKey());
            }
        }
        assertEquals(SodiumFormat.hash("int a; // first\n  int b;"), SodiumFormat.hash("int a;\nint b; // second"));
    }
}
