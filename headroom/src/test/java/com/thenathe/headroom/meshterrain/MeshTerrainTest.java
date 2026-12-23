package com.thenathe.headroom.meshterrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MeshTerrainTest {
    private static int[] entries(DrawTasks tasks) {
        int[] words = tasks.toArray();
        return Arrays.copyOfRange(words, DrawTasks.HEADER_WORDS, words.length);
    }

    @Test
    @DisplayName("a section's meshlets are split between tasks without a gap")
    void splitsIntoTasks() {
        DrawTasks tasks = new DrawTasks();
        tasks.begin(-128, -64, 256);
        tasks.add(7, 4000, 10, 130);
        tasks.add(9, 8000, 140, 64);
        tasks.add(11, 9000, 204, 0);
        assertArrayEquals(new int[] {4000, 10, 64, 7, 4000, 74, 64, 7, 4000, 138, 2, 7, 8000, 140, 64, 9}, entries(tasks));
        assertArrayEquals(new int[] {-128, -64, 256}, Arrays.copyOf(tasks.toArray(), 3));
        assertEquals(4, tasks.count());
        assertEquals(194, tasks.meshletCount());

        tasks.begin(0, 0, 0);
        assertEquals(0, tasks.count());
        for (int section = 0; section < 256; section++) {
            tasks.add(section, section, section * 200, 200);
        }
        assertEquals(1024, tasks.count());
        assertEquals(255, entries(tasks)[1023 * DrawTasks.WORDS + 3]);
    }

    @Test
    @DisplayName("directions that can't be seen are left out, and what is left keeps its order")
    void leavesOutDirections() {
        // 3 meshlets facing 0, 2 facing 4, 1 facing 2 and 5 facing 6
        Meshlets meshlets = new Meshlets(new int[11 * MeshletBuilder.WORDS], 0, new int[] {3, 0, 5, 4, 6, 2, 11, 6}, null);
        DrawTasks tasks = new DrawTasks();
        tasks.begin(0, 0, 0);
        tasks.addSection(1, 40, 100, meshlets, 0x7F);
        assertArrayEquals(new int[] {40, 100, 11, 1}, entries(tasks));

        tasks.begin(0, 0, 0);
        tasks.addSection(1, 40, 100, meshlets, 1 << 0 | 1 << 2 | 1 << 6);
        assertArrayEquals(new int[] {40, 100, 3, 1, 40, 105, 6, 1}, entries(tasks));

        tasks.begin(0, 0, 0);
        tasks.addSection(1, 40, 100, meshlets, 1 << 4);
        assertArrayEquals(new int[] {40, 103, 2, 1}, entries(tasks));

        tasks.begin(0, 0, 0);
        tasks.addSection(1, 40, 100, meshlets, 0);
        assertEquals(0, tasks.count());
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
