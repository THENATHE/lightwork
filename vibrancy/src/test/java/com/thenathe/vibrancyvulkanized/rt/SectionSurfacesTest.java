package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/** What global illumination knows about blocks, and the memory layout that traced_surfaces.glsl expects. */
class SectionSurfacesTest {
    private static final float[] UVS = {0.25F, 0, 0.25F, 0.5F, 0.5F, 0.5F, 0.5F, 0};

    /** A quad and the block it belongs to. */
    private record Quad(int x, int y, int z, float[] corners) {
    }

    /** Corners of a level square, seen from above. */
    private static float[] level(float x, float y, float z, float size) {
        return new float[] {x, y, z, x, y, z + size, x + size, y, z + size, x + size, y, z};
    }

    private static float[] level(float x, float y, float z) {
        return level(x, y, z, 1);
    }

    /** The same as {@link #level(float, float, float)}, seen from below. */
    private static float[] levelDown(float x, float y, float z) {
        return new float[] {x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, x, y, z};
    }

    @Test
    @DisplayName("what casts no shadow is a quad without an area in the scene of rays")
    void aQuadThatCastsNothingHasNoArea() {
        float[] collapsed = SectionMesh.collapsed(level(3, 4, 5), new float[12]);
        assertArrayEquals(new float[] {3, 4, 5, 3, 4, 5, 3, 4, 5, 3, 4, 5}, collapsed);
        assertFalse(SectionSurfaces.canBeSurface(collapsed));
    }

    private static SectionSurfaces build(Quad... quads) {
        SectionSurfaces.Builder builder = new SectionSurfaces.Builder();
        for (Quad quad : quads) {
            builder.add(quad.x, quad.y, quad.z, quad.corners, UVS, 0x112233, 0);
        }
        return builder.build();
    }

    private static SectionSurfaces.Surface single(SectionSurfaces surfaces) {
        assertEquals(1, surfaces.surfaces.length);
        return surfaces.surfaces[0];
    }

    @Test
    @DisplayName("sides of a block are told apart by where they face")
    void sidesOfABlockAreToldApartByWhereTheyFace() {
        SectionSurfaces.Surface[] surfaces = build(new Quad(3, 4, 5, level(3, 5, 5)), new Quad(3, 4, 5, levelDown(3, 4, 5))).surfaces;

        assertArrayEquals(new int[] {0, 1}, Arrays.stream(surfaces).mapToInt(surface -> surface.side).toArray());
        for (SectionSurfaces.Surface surface : surfaces) {
            assertEquals(4 << 8 | 5 << 4 | 3, surface.cell);
            assertEquals(0, surface.depth);
            assertFalse(surface.isInside());
        }
    }

    @Test
    @DisplayName("the top of a slab is inside of its block")
    void theTopOfASlabIsInsideOfItsBlock() {
        SectionSurfaces.Surface top = single(build(new Quad(0, 0, 0, level(0, 0.5F, 0))));

        assertEquals(1, top.direction());
        assertTrue(top.isInside());
        assertEquals(128, top.depth);
    }

    @Test
    @DisplayName("crooked, small and distant quads are left out")
    void crookedSmallAndDistantQuadsAreLeftOut() {
        float[] crooked = level(0, 1, 0);
        crooked[1] = 0;
        assertTrue(build(new Quad(0, 0, 0, crooked)).isEmpty());
        assertTrue(build(new Quad(0, 0, 0, level(0, 1, 0, 0.4F))).isEmpty());
        assertTrue(build(new Quad(0, 0, 0, level(0, 2, 0))).isEmpty());
    }

    @Test
    @DisplayName("plants are kept apart from what light can fall on")
    void plantsAreKeptApartFromWhatLightCanFallOn() {
        float[] blade = {0.1F, 1, 0.1F, 0.1F, 0, 0.1F, 0.9F, 0, 0.9F, 0.9F, 1, 0.9F};

        assertFalse(SectionSurfaces.canBeSurface(blade));
        assertFalse(SectionSurfaces.canBeSurface(level(0, 0.5F, 0, 0.2F)));
        assertTrue(SectionSurfaces.canBeSurface(level(0, 0.5F, 0)));
    }

    @Test
    @DisplayName("the largest quad stands for all on the same side")
    void theLargestQuadStandsForAllOnTheSameSide() {
        Quad large = new Quad(0, 0, 0, level(0, 1, 0));
        SectionSurfaces.Builder builder = new SectionSurfaces.Builder();
        builder.add(0, 0, 0, level(0, 1, 0, 0.5F), UVS, 1, 0);
        builder.add(0, 0, 0, large.corners, UVS, 2, 0);
        builder.add(0, 0, 0, large.corners, UVS, 3, 0);

        assertEquals(2, single(builder.build()).tint);
        assertTrue(build(large).looksLike(build(large)));
        assertFalse(build(large).looksLike(builder.build()));
    }

    @Test
    @DisplayName("surfaces are found by the number and sides in their block")
    void surfacesAreFoundByTheNumberAndSidesInTheirBlock() {
        SectionSurfaces surfaces = build(
                new Quad(2, 0, 0, level(2, 1, 0)),
                new Quad(1, 0, 0, level(1, 1, 0)),
                new Quad(1, 0, 0, levelDown(1, 0, 0)));
        for (int i = 0; i < surfaces.surfaces.length; i++) {
            surfaces.surfaces[i].page = 10 + i;
        }
        surfaces.surfaces[2].sky = 15;

        long memory = MemoryUtil.nmemAlloc(surfaces.bytes());
        surfaces.write(memory);

        assertEquals(0, MemoryUtil.memGetInt(memory));
        assertEquals(0b11, MemoryUtil.memGetInt(memory + 4));
        assertEquals(2 << 12 | 0b10, MemoryUtil.memGetInt(memory + 8));

        long record = memory + SectionSurfaces.CELLS * 4L + 2 * SectionSurfaces.BYTES_PER_SURFACE;
        assertEquals(12, MemoryUtil.memGetInt(record));
        assertEquals(16384, MemoryUtil.memGetInt(record + 4));
        assertEquals(32768 | 32768 << 16, MemoryUtil.memGetInt(record + 8));
        assertEquals(0x112233, MemoryUtil.memGetInt(record + 12));
        assertEquals(15 << 24, MemoryUtil.memGetInt(record + 16));
        MemoryUtil.nmemFree(memory);
    }

    @Test
    @DisplayName("every block's entry has its first surface and all of its sides")
    void everyBlocksEntryHasItsFirstSurfaceAndAllOfItsSides() {
        java.util.Random random = new java.util.Random(7);
        SectionSurfaces.Builder builder = new SectionSurfaces.Builder();
        for (int i = 0; i < 3000; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            int z = random.nextInt(16);
            // the top or the bottom of the block, or a level in the middle of it seen from either side
            float height = y + random.nextInt(3) * 0.5F;
            builder.add(x, y, z, random.nextBoolean() ? level(x, height, z) : levelDown(x, height, z), UVS, i, 0);
        }
        SectionSurfaces surfaces = builder.build();

        long memory = MemoryUtil.nmemAlloc(surfaces.bytes());
        MemoryUtil.memSet(memory, -1, surfaces.bytes());
        surfaces.write(memory);

        int[] expected = new int[SectionSurfaces.CELLS];
        for (int i = 0; i < surfaces.surfaces.length; i++) {
            SectionSurfaces.Surface surface = surfaces.surfaces[i];
            if (expected[surface.cell] == 0) {
                expected[surface.cell] = i << SectionSurfaces.SIDES;
            }
            expected[surface.cell] |= 1 << surface.side;
            long record = memory + SectionSurfaces.CELLS * 4L + (long) i * SectionSurfaces.BYTES_PER_SURFACE;
            assertEquals(surface.tint | surface.depth << 24, MemoryUtil.memGetInt(record + 12));
        }
        for (int cell = 0; cell < SectionSurfaces.CELLS; cell++) {
            assertEquals(expected[cell], MemoryUtil.memGetInt(memory + cell * 4L), "block " + cell);
        }
        assertTrue(surfaces.surfaces.length > 1500);
        MemoryUtil.nmemFree(memory);
    }

    @Test
    @DisplayName("what grows out of a block has the light of the side it is on")
    void whatGrowsOutOfABlockHasTheLightOfTheSideItIsOn() {
        SectionSurfaces.Builder builder = new SectionSurfaces.Builder();
        builder.add(3, 4, 5, level(3, 5, 5), UVS, 0, 0);
        // a pebble on it, one in the middle of nowhere, and one on the ground of the section's last layer
        builder.addGrowth(3, 4, 5, level(3.4F, 5.1F, 5.4F, 0.1F));
        builder.addGrowth(9, 4, 5, level(9.4F, 5.1F, 5.4F, 0.1F));
        builder.add(1, 15, 1, level(1, 16, 1), UVS, 0, 0);
        builder.addGrowth(1, 15, 1, level(1.4F, 16.1F, 1.4F, 0.1F));
        SectionSurfaces surfaces = builder.build();
        assertEquals(4, surfaces.surfaces.length);
        for (int i = 0; i < surfaces.surfaces.length; i++) {
            if (surfaces.surfaces[i].isLit()) {
                surfaces.surfaces[i].page = 20 + i;
            }
        }

        long memory = MemoryUtil.nmemAlloc(surfaces.bytes());
        surfaces.write(memory);
        long records = memory + SectionSurfaces.CELLS * 4L;
        int above = MemoryUtil.memGetInt(memory + (5 << 8 | 5 << 4 | 3) * 4L);
        assertEquals(1 << SectionSurfaces.GROWN_FROM, above & 0xFFF);
        long growth = records + (long) (above >> 12) * SectionSurfaces.BYTES_PER_SURFACE;
        assertEquals(20, MemoryUtil.memGetInt(growth), "the page of the block's top");
        assertEquals(0xFF000001, MemoryUtil.memGetInt(growth + 16), "marked, with the axis of that side");
        assertEquals(0, MemoryUtil.memGetInt(memory + (5 << 8 | 5 << 4 | 9) * 4L));
        assertEquals(1 << SectionSurfaces.GROWN_FROM | 1 << 1, MemoryUtil.memGetInt(memory + (15 << 8 | 1 << 4 | 1) * 4L) & 0xFFF);
        MemoryUtil.nmemFree(memory);
    }
}
