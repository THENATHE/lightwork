package com.thenathe.lightwork.render.gridrays;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What grid rays read on the graphics card, read back here the way grid_rays.glsl does. */
class GridRecordsTest {
    @Test
    void aSectionOfOneSortNeedsNoRecord() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        assertSame(SectionEncoder.ALL_EMPTY, encoder.finish());

        encoder.start();
        for (int block = 0; block < GridFormat.BLOCKS; block++) {
            encoder.putSolid(block & 15, block >> 8, block >> 4 & 15);
        }
        assertSame(SectionEncoder.ALL_SOLID, encoder.finish());
    }

    @Test
    void everyBlockSaysHowFarTheNearestOneIs() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        encoder.putSolid(5, 9, 14);
        int[] record = encoder.finish();

        assertEquals(GridFormat.WORDS_WITHOUT_SPECIALS, record.length);
        for (int block = 0; block < GridFormat.BLOCKS; block++) {
            int x = block & 15;
            int y = block >> 8;
            int z = block >> 4 & 15;
            int away = Math.max(Math.abs(x - 5), Math.max(Math.abs(y - 9), Math.abs(z - 14)));
            int expected = away == 0 ? GridFormat.BLOCK_SOLID : GridFormat.FIRST_CLEAR + Math.min(away - 1, GridFormat.MOST_CLEAR);
            assertEquals(expected, record[GridFormat.BLOCKS_AT + (block >> 3)] >>> (block & 7) * 4 & 15, x + " " + y + " " + z);
        }
        assertEquals(0, encoder.sides(), "nothing at the section's edges");
    }

    /** From one block in a whole section to one missing, with every sort of block among them. */
    @Test
    void clearRoomIsThatToTheNearestBlockHoweverFullASectionIs() {
        SectionEncoder encoder = new SectionEncoder();
        Random random = new Random(27L);
        for (int filled : new int[] {1, 2, 5, 20, 100, 800, 2500, 4000, 4095}) {
            int[] expected = new int[GridFormat.BLOCKS];
            List<int[]> placed = new ArrayList<>();
            encoder.start();
            while (placed.size() < filled) {
                int block = random.nextInt(GridFormat.BLOCKS);
                int[] place = {block & 15, block >> 8, block >> 4 & 15};
                if (placed.stream().anyMatch(other -> Arrays.equals(other, place))) {
                    continue;
                }
                placed.add(place);
                expected[block] = random.nextInt(4);
                if (expected[block] == GridFormat.BLOCK_SOLID) {
                    encoder.putSolid(place[0], place[1], place[2]);
                } else {
                    encoder.putSpecial(place[0], place[1], place[2], block, expected[block]);
                }
            }
            boolean[] isPlaced = new boolean[GridFormat.BLOCKS];
            placed.forEach(place -> isPlaced[GridFormat.blockIndex(place[0], place[1], place[2])] = true);

            int[] record = encoder.finish();
            for (int block = 0; block < GridFormat.BLOCKS; block++) {
                if (!isPlaced[block]) {
                    int away = Integer.MAX_VALUE;
                    for (int[] place : placed) {
                        int across = Math.max(Math.abs(place[0] - (block & 15)), Math.abs(place[2] - (block >> 4 & 15)));
                        away = Math.min(away, Math.max(across, Math.abs(place[1] - (block >> 8))));
                    }
                    expected[block] = GridFormat.FIRST_CLEAR + Math.min(away - 1, GridFormat.MOST_CLEAR);
                }
                assertEquals(expected[block], record[GridFormat.BLOCKS_AT + (block >> 3)] >>> (block & 7) * 4 & 15, filled + " blocks, block " + block);
            }
        }
    }

    @Test
    void theSidesOfASectionWithBlocksAtItsEdgesAreKnown() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        encoder.putSolid(0, 7, 7);
        encoder.putSolid(8, 15, 7);
        encoder.putSpecial(8, 7, 15, 3);
        encoder.finish();
        assertEquals(1 << GridFormat.side(0, false) | 1 << GridFormat.side(1, true) | 1 << GridFormat.side(2, true), encoder.sides());
    }

    /** The shader finds a special block's word by counting the special blocks before it. */
    @Test
    void everySpecialBlockFindsItsOwnWord() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        List<int[]> placed = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            int x = i * 7 % 16;
            int y = i * 11 % 16;
            int z = i * 5 % 16;
            if (placed.stream().noneMatch(other -> other[0] == x && other[1] == y && other[2] == z)) {
                placed.add(new int[] {x, y, z, 1000 + i});
                encoder.putSpecial(x, y, z, 1000 + i);
            }
        }
        encoder.putSolid(0, 15, 15);
        int[] record = encoder.finish();

        assertEquals(GridFormat.ENTRIES_AT + placed.size(), record.length);
        for (int[] one : placed) {
            int block = GridFormat.blockIndex(one[0], one[1], one[2]);
            int bit = 1 << (block & 31);
            assertEquals(GridFormat.BLOCK_SPECIAL, record[GridFormat.BLOCKS_AT + (block >> 3)] >>> (block & 7) * 4 & 15);
            int specials = record[GridFormat.SPECIAL_AT + (block >> 5)];
            assertNotEquals(0, specials & bit);
            int ranks = record[GridFormat.RANKS_AT + (block >> 6)];
            int before = ((block >> 5 & 1) == 0 ? ranks & 0xFFFF : ranks >>> 16) + Integer.bitCount(specials & bit - 1);
            assertEquals(one[3], record[GridFormat.ENTRIES_AT + before]);
        }
    }

    @Test
    void leavesAndPlantsHaveValuesOfTheirOwn() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        encoder.putSpecial(1, 2, 3, 77, GridFormat.BLOCK_LEAVES);
        encoder.putSpecial(4, 2, 3, 78, GridFormat.BLOCK_PLANT);
        encoder.putSpecial(7, 2, 3, 79);
        int[] record = encoder.finish();
        int[][] expected = {{1, GridFormat.BLOCK_LEAVES, 77}, {4, GridFormat.BLOCK_PLANT, 78}, {7, GridFormat.BLOCK_SPECIAL, 79}};
        for (int i = 0; i < expected.length; i++) {
            int block = GridFormat.blockIndex(expected[i][0], 2, 3);
            assertEquals(expected[i][1], record[GridFormat.BLOCKS_AT + (block >> 3)] >>> (block & 7) * 4 & 15);
            // all three are special blocks with a word of their own, in the order of their places
            assertEquals(expected[i][2], record[GridFormat.ENTRIES_AT + i]);
        }
        // the block between two of them has nothing around it that is empty
        int between = GridFormat.blockIndex(2, 2, 3);
        assertEquals(GridFormat.FIRST_CLEAR, record[GridFormat.BLOCKS_AT + (between >> 3)] >>> (between & 7) * 4 & 15);
    }

    @Test
    void anAddressFromTheTopOfTheRangeSurvivesTheTable() {
        long low = 0x0000_7F12_3456_7800L;
        long high = 0xFFFF_8001_0040_0000L;
        assertTrue(GridFormat.fitsInTable(low));
        assertTrue(GridFormat.fitsInTable(high));
        assertFalse(GridFormat.fitsInTable(0x0001_0000_0000_0000L));
        assertEquals(low, GridFormat.addressOf(GridFormat.tableEntry(low, true)));
        assertEquals(high, GridFormat.addressOf(GridFormat.tableEntry(high, false)));
        // the flags of a section go above the address in the second word
        assertEquals(0L, GridFormat.tableEntry(high, false) >>> GridFormat.ADDRESS_BITS);
    }

    @Test
    void aModelsShiftSurvivesItsSixBits() {
        int entry = GridFormat.specialEntry(77, 0.25f, -0.1f, -0.5f);
        assertEquals(77, entry & GridFormat.MOST_KINDS - 1);
        assertEquals(15, entry << 12 >> 26, "x in 60ths");
        assertEquals(-30, entry >> 20 << 26 >> 26, "z");
        assertEquals(-6, entry >> 26, "y");
    }

    @Test
    void everyWayTheGameMovesAPlantAsideIsKeptExactly() {
        for (int step = 0; step < 16; step++) {
            float aside = (float) ((step / 15.0f - 0.5) * 0.5);
            int entry = GridFormat.specialEntry(0, aside, 0.0f, 0.0f);
            assertEquals(aside, (entry << 12 >> 26) / (float) GridFormat.SHIFT_STEPS_PER_BLOCK, 1.0e-6f, "step " + step);
        }
    }

    @Test
    void freedRoomIsOnlyGivenOutAgainAfterTheFramesThatMayStillReadIt() {
        GridPool pool = new GridPool();
        int first = pool.allocate(130);
        assertEquals(0, GridPool.pageOf(first));
        pool.free(first, 130);
        for (int frame = 0; frame < GridPool.FRAMES_UNTIL_REUSE - 1; frame++) {
            pool.endFrame();
            assertNotEquals(first, pool.allocate(130));
        }
        pool.endFrame();
        assertEquals(first, pool.allocate(130));
    }

    @Test
    void aFullPageStartsTheNext() {
        GridPool pool = new GridPool();
        int perPage = GridFormat.PAGE_WORDS / 1024;
        for (int i = 0; i < perPage; i++) {
            pool.allocate(1024);
        }
        assertEquals(1, pool.pages());
        assertEquals(1, GridPool.pageOf(pool.allocate(1024)));
        assertEquals(2, pool.pages());
    }

    @Test
    void theSameShapesAreOneKind() {
        KindTables tables = new KindTables();
        List<KindTables.Box> post = List.of(new KindTables.Box(0.375f, 0.0f, 0.375f, 0.625f, 1.0f, 0.625f));
        int first = tables.kind(List.of(), post);
        int other = tables.kind(List.of(), List.of(new KindTables.Box(0.0f, 0.0f, 0.0f, 1.0f, 0.5f, 1.0f)));
        assertEquals(first, tables.kind(List.of(), post));
        assertNotEquals(first, other);
        assertEquals(tables.kindCount() * GridFormat.KIND_WORDS, tables.kindWords().length);
        assertEquals(0, tables.shapeWords().length % GridFormat.SHAPE_WORDS);
    }

    /** Leaves: a ray finds the two faces it can meet by the sides it comes in and leaves by. */
    @Test
    void sixFacesThatCloseABlockComeInTheOrderOfItsSides() {
        KindTables tables = new KindTables();
        int mask = tables.mask(new KindTables.Alpha(2, 2, new boolean[] {true, false, false, true}));
        List<KindTables.Face> faces = new ArrayList<>();
        // towards more first, so that the order has to be made
        for (int axis = 2; axis >= 0; axis--) {
            for (int more = 1; more >= 0; more--) {
                float[] corner = new float[3];
                float[] alongU = new float[3];
                float[] alongV = new float[3];
                corner[axis] = more;
                alongU[(axis + 1) % 3] = 1.0f;
                alongV[(axis + 2) % 3] = 1.0f;
                faces.add(new KindTables.Face(corner, alongU, alongV, new float[2], new float[] {2.0f, 0.0f}, new float[] {0.0f, 2.0f}, mask));
            }
        }
        int kind = tables.kind(faces, List.of());
        int count = tables.kindWords()[kind * GridFormat.KIND_WORDS + 1];
        assertEquals(6, count & GridFormat.KIND_COUNT_MASK);
        assertNotEquals(0, count & GridFormat.KIND_IS_CUBE);
        assertNotEquals(0, count & GridFormat.KIND_HAS_HOLES);
        int first = tables.kindWords()[kind * GridFormat.KIND_WORDS];
        for (int side = 0; side < GridFormat.SIDES; side++) {
            float at = Float.intBitsToFloat(tables.shapeWords()[(first + side) * GridFormat.SHAPE_WORDS + (side >> 1)]);
            assertEquals(side & 1, at, 1.0e-6f, "the face of side " + side + " lies on it");
        }

        int post = tables.kind(List.of(), List.of(new KindTables.Box(0.375f, 0.0f, 0.375f, 0.625f, 1.0f, 0.625f)));
        assertEquals(1, tables.kindWords()[post * GridFormat.KIND_WORDS + 1], "a box is neither a cube of faces nor has it holes");
    }

    @Test
    void moversAreGroupedWithABoxAroundEachGroup() {
        List<MoverBoxes.Box> boxes = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            boxes.add(new MoverBoxes.Box(i * 9.0f, 0.0f, 0.0f, i * 9.0f + 1.0f, 2.0f, 1.0f));
        }
        MoverBoxes.Packed packed = MoverBoxes.pack(boxes, 0.0f, 1.0f, 0.0f);
        int[] words = packed.words();
        assertEquals(2, packed.groups());
        assertEquals(MoverBoxes.GROUPS_AT + 2 * MoverBoxes.GROUP_WORDS, words.length);

        int real = 0;
        for (int group = 0; group < 2; group++) {
            int at = MoverBoxes.GROUPS_AT + group * MoverBoxes.GROUP_WORDS;
            for (int member = 0; member < MoverBoxes.GROUP_SIZE; member++) {
                int boxAt = at + 8 + member * 6;
                float minX = Float.intBitsToFloat(words[boxAt]);
                float maxX = Float.intBitsToFloat(words[boxAt + 3]);
                if (minX > 1.0e20f) {
                    continue;
                }
                real++;
                assertEquals(1.0f - 2.0f * MoverBoxes.INSET, maxX - minX, 1.0e-4f, "a little inside its edges");
                assertTrue(Float.intBitsToFloat(words[at]) <= minX && maxX <= Float.intBitsToFloat(words[at + 3]));
            }
        }
        assertEquals(11, real);
    }

    @Test
    void onlyTheNearestMoversAreKept() {
        List<MoverBoxes.Box> boxes = new ArrayList<>();
        for (int i = 0; i < MoverBoxes.MOST_BOXES + 40; i++) {
            boxes.add(new MoverBoxes.Box(i, 0.0f, 0.0f, i + 0.5f, 1.0f, 0.5f));
        }
        assertEquals(MoverBoxes.MOST_BOXES / MoverBoxes.GROUP_SIZE, MoverBoxes.pack(boxes, 0.0f, 1.0f, 0.0f).groups());
        assertEquals(0, MoverBoxes.pack(List.of(), 0.0f, 1.0f, 0.0f).words().length);
    }

    /** As lightwork_grid_sun_movers reads the first picture. */
    private static boolean sunMeets(MoverBoxes.Packed packed, float x, float y, float z) {
        int column = (int) Math.floor(x * packed.across()[0] + y * packed.across()[1] + z * packed.across()[2] + packed.across()[3]);
        int row = (int) Math.floor(x * packed.along()[0] + y * packed.along()[1] + z * packed.along()[2] + packed.along()[3]);
        if (column < 0 || row < 0 || column >= MoverBoxes.FOOTPRINT_SIZE || row >= MoverBoxes.FOOTPRINT_SIZE) {
            return false;
        }
        return (packed.words()[row * (MoverBoxes.FOOTPRINT_SIZE / 32) + (column >> 5)] >>> (column & 31) & 1) != 0;
    }

    @Test
    void theSunsPictureOfTheBoxesHasEveryPlaceBehindOne() {
        List<MoverBoxes.Box> boxes = List.of(new MoverBoxes.Box(10.0f, 0.0f, 4.0f, 11.0f, 2.0f, 5.0f), new MoverBoxes.Box(-30.0f, 5.0f, -20.0f, -29.0f, 6.0f, -19.0f));
        float[] toLight = {0.6f, 0.64f, 0.48f};
        MoverBoxes.Packed packed = MoverBoxes.pack(boxes, toLight[0], toLight[1], toLight[2]);
        java.util.Random random = new java.util.Random(7);
        for (MoverBoxes.Box box : boxes) {
            for (int i = 0; i < 500; i++) {
                // a place in the box, and then somewhere down the light from it
                float back = random.nextFloat() * 40.0f;
                float x = box.minX() + random.nextFloat() * (box.maxX() - box.minX()) - toLight[0] * back;
                float y = box.minY() + random.nextFloat() * (box.maxY() - box.minY()) - toLight[1] * back;
                float z = box.minZ() + random.nextFloat() * (box.maxZ() - box.minZ()) - toLight[2] * back;
                assertTrue(sunMeets(packed, x, y, z), "a place in a box's shadow");
            }
        }
        int met = 0;
        for (int i = 0; i < 2000; i++) {
            met += sunMeets(packed, random.nextFloat() * 80.0f - 40.0f, random.nextFloat() * 10.0f, random.nextFloat() * 80.0f - 40.0f) ? 1 : 0;
        }
        assertTrue(met < 200, "most places are in no box's shadow: " + met);
    }

    @Test
    void aLampFarFromEveryBoxHasNoBitInItsCell() {
        MoverBoxes.Packed packed = MoverBoxes.pack(List.of(new MoverBoxes.Box(10.0f, 0.0f, 4.0f, 11.0f, 2.0f, 5.0f)), 0.0f, 1.0f, 0.0f);
        assertTrue(lampMeets(packed, 20.0f, 3.0f, 8.0f));
        assertTrue(lampMeets(packed, 10.5f + 16.0f, 1.0f, 4.5f), "as far as a lamp shines");
        assertTrue(!lampMeets(packed, 80.0f, 1.0f, 4.5f));
        assertTrue(!lampMeets(packed, 10.5f, 60.0f, 4.5f));
    }

    private static boolean lampMeets(MoverBoxes.Packed packed, float x, float y, float z) {
        int cell = lampCell(x) + (lampCell(z) + lampCell(y) * MoverBoxes.LAMP_CELLS) * MoverBoxes.LAMP_CELLS;
        return (packed.words()[MoverBoxes.FOOTPRINT_WORDS + (cell >> 5)] >>> (cell & 31) & 1) != 0;
    }

    private static int lampCell(float position) {
        return Math.clamp((int) Math.floor(position / MoverBoxes.LAMP_CELL) + MoverBoxes.LAMP_CELLS / 2, 0, MoverBoxes.LAMP_CELLS - 1);
    }

    /** The bits of the groups for a place, as lightwork_grid_sun_movers reads them once the first picture has said yes. */
    private static long sunGroups(MoverBoxes.Packed packed, float x, float y, float z) {
        int column = (int) Math.floor(x * packed.across()[0] + y * packed.across()[1] + z * packed.across()[2] + packed.across()[3]);
        int row = (int) Math.floor(x * packed.along()[0] + y * packed.along()[1] + z * packed.along()[2] + packed.along()[3]);
        int at = MoverBoxes.SUN_GROUPS_AT + (row / MoverBoxes.SUN_GROUPS_CELL * MoverBoxes.SUN_GROUPS_SIZE + column / MoverBoxes.SUN_GROUPS_CELL) * 2;
        return packed.words()[at] & 0xFFFFFFFFL | (long) packed.words()[at + 1] << 32;
    }

    /** As lightwork_grid_lamp_movers reads them near the camera. */
    private static long lampGroups(MoverBoxes.Packed packed, float x, float y, float z) {
        int half = MoverBoxes.LAMP_GROUPS_CELLS / 2;
        int cellX = (int) Math.floor(x / MoverBoxes.LAMP_GROUPS_CELL) + half;
        int cellY = (int) Math.floor(y / MoverBoxes.LAMP_GROUPS_CELL) + half;
        int cellZ = (int) Math.floor(z / MoverBoxes.LAMP_GROUPS_CELL) + half;
        int at = MoverBoxes.LAMP_GROUPS_AT + (cellX + (cellZ + cellY * MoverBoxes.LAMP_GROUPS_CELLS) * MoverBoxes.LAMP_GROUPS_CELLS) * 2;
        return packed.words()[at] & 0xFFFFFFFFL | (long) packed.words()[at + 1] << 32;
    }

    /** Forty mobs in a row, far enough apart that each group of eight is a stretch of its own. */
    private static List<MoverBoxes.Box> aRowOfMobs() {
        List<MoverBoxes.Box> boxes = new ArrayList<>();
        for (int mob = 0; mob < 40; mob++) {
            float x = -60.0f + mob * 3.0f;
            boxes.add(new MoverBoxes.Box(x, 0.0f, 0.0f, x + 0.6f, 1.8f, 0.6f));
        }
        return boxes;
    }

    @Test
    void aRayOnlyHearsOfTheGroupsNearItsWay() {
        List<MoverBoxes.Box> boxes = aRowOfMobs();
        MoverBoxes.Packed packed = MoverBoxes.pack(boxes, 0.0f, 1.0f, 0.0f);
        assertEquals(5, packed.groups());
        for (MoverBoxes.Box box : boxes) {
            int group = groupWith(packed, box);
            float x = (box.minX() + box.maxX()) * 0.5f;
            assertTrue((sunGroups(packed, x, -3.0f, 0.3f) >>> group & 1) != 0, "the group of a box above a place");
            assertTrue((lampGroups(packed, x + 4.0f, 4.0f, 6.0f) >>> group & 1) != 0, "the group of a box a lamp reaches");
        }
        // under the first mob of the row the last ones are 100 blocks away
        assertEquals(1, Long.bitCount(sunGroups(packed, -59.7f, -3.0f, 0.3f)));
        assertTrue(Long.bitCount(lampGroups(packed, -59.7f, 1.0f, 0.3f)) <= 2);
        assertEquals(0L, sunGroups(packed, -59.7f, -3.0f, 40.0f));
    }

    private static int groupWith(MoverBoxes.Packed packed, MoverBoxes.Box box) {
        MoverBoxes.Box inset = box.inset();
        for (int group = 0; group < packed.groups(); group++) {
            for (int member = 0; member < MoverBoxes.GROUP_SIZE; member++) {
                int at = MoverBoxes.GROUPS_AT + group * MoverBoxes.GROUP_WORDS + 8 + member * 6;
                if (Float.intBitsToFloat(packed.words()[at]) == inset.minX() && Float.intBitsToFloat(packed.words()[at + 2]) == inset.minZ()) {
                    return group;
                }
            }
        }
        throw new AssertionError("the box is in no group");
    }

    @Test
    void aLightThatMobsDoNotShadeHasAnEmptyPicture() {
        List<MoverBoxes.Body> bodies = aRowOfMobs().stream().map(MoverBoxes.Body::of).toList();
        MoverBoxes.Packed sunOnly = MoverBoxes.packBodies(bodies, body -> true, true, false, 0.0f, 1.0f, 0.0f);
        MoverBoxes.Packed lampsOnly = MoverBoxes.packBodies(bodies, body -> true, false, true, 0.0f, 1.0f, 0.0f);
        assertTrue(sunMeets(sunOnly, 0.3f, -3.0f, 0.3f));
        assertTrue(!lampMeets(sunOnly, 0.3f, 1.0f, 0.3f));
        assertEquals(0L, lampGroups(sunOnly, 0.3f, 1.0f, 0.3f));
        assertTrue(lampMeets(lampsOnly, 0.3f, 1.0f, 0.3f));
        for (int word = 0; word < MoverBoxes.FOOTPRINT_WORDS; word++) {
            assertEquals(0, lampsOnly.words()[word]);
        }
    }
}
