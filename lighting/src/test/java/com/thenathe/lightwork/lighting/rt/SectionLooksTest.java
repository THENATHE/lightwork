package com.thenathe.lightwork.lighting.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class SectionLooksTest {
    private static final int HEADER = 8;
    private static final int TABLE = SectionLooks.CELLS * 4;
    private static final float[] UVS = {0, 0, 0, 1, 1, 1, 1, 0};

    @BeforeAll
    static void bootStrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The top of a block from {@code from} to {@code to} along x and z, seen from above. */
    private static float[] top(float x, float y, float z, float from, float to) {
        return new float[] {x + from, y, z + from, x + from, y, z + to, x + to, y, z + to, x + to, y, z + from};
    }

    private static float[] turnedOver(float[] quad) {
        float[] turned = new float[12];
        for (int corner = 0; corner < 4; corner++) {
            System.arraycopy(quad, (3 - corner) * 3, turned, corner * 3, 3);
        }
        return turned;
    }

    @Test
    void quadsFaceTheWayTheyAreSeenFrom() {
        float[] top = top(0, 1, 0, 0, 1);
        assertEquals(1, SectionLooks.directionOf(top));
        assertEquals(0, SectionLooks.directionOf(turnedOver(top)));
        // the south side: x to the right, seen from larger z
        float[] south = {0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1};
        assertEquals(3, SectionLooks.directionOf(south));
        assertEquals(2, SectionLooks.directionOf(turnedOver(south)));
        // the east side: z to the left, seen from larger x
        float[] east = {1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0};
        assertEquals(5, SectionLooks.directionOf(east));
        assertEquals(4, SectionLooks.directionOf(turnedOver(east)));
        assertEquals(SectionLooks.NO_SIDE, SectionLooks.directionOf(new float[] {0, 0, 0, 0, 1, 0, 1, 1, 1, 1, 0, 1}), "like the leaves of a plant");
    }

    @Test
    void lightKeepsOneValueForSolidBlocks() {
        assertEquals(0xF0, SectionLooks.pack(15, 0));
        assertEquals(0x0E, SectionLooks.pack(0, 14));
        assertEquals(SectionLooks.SOLID - 1, SectionLooks.pack(15, 15));
    }

    @Test
    void aBlockIsFoundByItsPlaceAndSide() {
        SectionLooks looks = new SectionLooks();
        looks.add(Blocks.STONE.defaultBlockState(), 3, 2, 5, top(3, 3, 5, 0, 1), UVS, 0xFF102030);
        // half way up the next one, like a slab
        looks.add(Blocks.GLOWSTONE.defaultBlockState(), 4, 2, 5, top(4, 2.5F, 5, 0, 1), UVS, 0xFFFFFFFF);
        // outside of the section
        looks.add(Blocks.STONE.defaultBlockState(), 16, 2, 5, top(16, 3, 5, 0, 1), UVS, -1);

        long bytes = looks.bytes(5);
        assertEquals(HEADER + TABLE + 2 * SectionLooks.BYTES_PER_LOOK + 8, bytes);
        long memory = MemoryUtil.nmemCalloc(1, bytes);
        try {
            looks.write(memory, 5, new byte[] {1, 1, 7, 15, 0});
            assertEquals(2, MemoryUtil.memGetInt(memory));
            assertEquals(5, MemoryUtil.memGetInt(memory + 4));

            int stone = MemoryUtil.memGetInt(memory + HEADER + cell(3, 2, 5) * 4L);
            int glowstone = MemoryUtil.memGetInt(memory + HEADER + cell(4, 2, 5) * 4L);
            assertEquals(1 << 1, stone & 0xFFF, "the top");
            assertEquals(1 << 7, glowstone & 0xFFF, "a top inside of the block");
            assertEquals(0, MemoryUtil.memGetInt(memory + HEADER + cell(5, 2, 5) * 4L));

            long record = memory + HEADER + TABLE + (long) (stone >>> SectionLooks.SIDES) * SectionLooks.BYTES_PER_LOOK;
            assertEquals(0x00102030, MemoryUtil.memGetInt(record + 16), "a tint and no light of its own");
            record = memory + HEADER + TABLE + (long) (glowstone >>> SectionLooks.SIDES) * SectionLooks.BYTES_PER_LOOK;
            assertEquals(15, MemoryUtil.memGetInt(record + 16) >>> 24);

            long sides = memory + HEADER + TABLE + 2L * SectionLooks.BYTES_PER_LOOK;
            assertEquals(7, MemoryUtil.memGetByte(sides + 2));
            assertEquals(0, MemoryUtil.memGetByte(sides + 4));
        } finally {
            MemoryUtil.nmemFree(memory);
        }
    }

    @Test
    void theLargestQuadStandsForASide() {
        SectionLooks looks = new SectionLooks();
        looks.add(Blocks.STONE.defaultBlockState(), 0, 0, 0, top(0, 1, 0, 0.25F, 0.75F), UVS, 0x111111);
        looks.add(Blocks.STONE.defaultBlockState(), 0, 0, 0, top(0, 1, 0, 0, 1), UVS, 0x222222);
        looks.add(Blocks.STONE.defaultBlockState(), 0, 0, 0, top(0, 1, 0, 0, 1), UVS, 0x333333);

        long memory = MemoryUtil.nmemCalloc(1, looks.bytes(0));
        try {
            looks.write(memory, 0, new byte[0]);
            assertEquals(1, MemoryUtil.memGetInt(memory));
            assertEquals(0x222222, MemoryUtil.memGetInt(memory + HEADER + TABLE + 16));
            assertEquals(0xFFFF0000, MemoryUtil.memGetInt(memory + HEADER + TABLE + 12), "all of the block's side");
        } finally {
            MemoryUtil.nmemFree(memory);
        }
    }

    @Test
    void theShaderHasTheSameNumbers() throws java.io.IOException {
        try (var in = SectionLooksTest.class.getResourceAsStream("/assets/lightwork/shaders/include/traced_reflections.glsl")) {
            String shader = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(shader.contains(String.valueOf(SectionLooks.CELLS)));
            assertTrue(shader.contains(String.valueOf(SectionLooks.LIGHT_SIZE)));
        }
    }

    private static int cell(int x, int y, int z) {
        return y << 8 | z << 4 | x;
    }
}
