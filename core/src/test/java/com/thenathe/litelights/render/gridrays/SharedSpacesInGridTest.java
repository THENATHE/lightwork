package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.gridrays.SpacesOfSection.Overhang;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Block spaces that several small blocks share, on their way into the grid: whole, in every block they reach into, and kept up. */
class SharedSpacesInGridTest {
    private static final long HERE = SectionPos.asLong(3, -4, 5);
    private static final long ABOVE = SectionPos.asLong(3, -3, 5);

    /** Kinds by their shapes, as the game's tables give them out, with a slab for what isn't air or stone. */
    private static final class TestKinds implements SpacesOfSection.Kinds {
        final KindTables tables = KindTables.after(new int[GridFormat.KIND_WORDS], new int[GridFormat.SHAPE_WORDS], new int[1], GridFormat.MOST_SHAPES_PER_SPACE);

        @Override
        public int codeOf(BlockShapes shapes, int sway) {
            int kind = shapes.isEmpty() ? -1 : tables.kind(shapes.faces(), shapes.boxes(), sway);
            return kind < 0 ? GridFormat.CODE_NOTHING : GridFormat.FIRST_KIND_CODE + kind;
        }

        @Override
        public int codeOfOrdinary(BlockState state) {
            return state.isAir() ? GridFormat.CODE_NOTHING : state.is(Blocks.STONE) ? GridFormat.CODE_SOLID : codeOf(ordinary(state, 0), 0);
        }

        @Override
        public BlockShapes ordinary(BlockState state, int block) {
            return state.isAir() ? BlockShapes.NONE : box(0.0f, 0.0f, 0.0f, 1.0f, 0.5f, 1.0f);
        }
    }

    private final TestKinds kinds = new TestKinds();

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static BlockShapes box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return new BlockShapes(List.of(), List.of(new KindTables.Box(minX, minY, minZ, maxX, maxY, maxZ)));
    }

    private static SharedKinds.Space space(BlockShapes shapes) {
        return new SharedKinds.Space(shapes, 0, GridFormat.BLOCK_SPECIAL);
    }

    /** What is put for each block. */
    private Map<Integer, Integer> put(SpacesOfSection spaces, Map<Integer, BlockState> blocks) {
        Map<Integer, Integer> codes = new HashMap<>();
        spaces.put(block -> blocks.getOrDefault(block, Blocks.AIR.defaultBlockState()), (block, code, sort) -> codes.put(block, code));
        return codes;
    }

    @Test
    void whatStaysInItsBlockIsOnlyThere() {
        SpacesOfSection spaces = new SpacesOfSection(kinds, HERE, List.of());
        BlockShapes corner = box(0.0f, 0.0f, 0.0f, 0.25f, 1.0f, 0.25f);
        int block = GridFormat.blockIndex(4, 5, 6);
        spaces.add(block, space(corner));

        assertEquals(Map.of(block, kinds.codeOf(corner, 0)), put(spaces, Map.of()));
        assertTrue(spaces.overhangs().isEmpty());
        assertFalse(spaces.isEmpty());
    }

    @Test
    void aPostOnASlabIsInTheBlockAboveToo() {
        SpacesOfSection spaces = new SpacesOfSection(kinds, HERE, List.of());
        BlockShapes post = box(0.375f, 0.5f, 0.375f, 0.625f, 1.5f, 0.625f);
        spaces.add(GridFormat.blockIndex(4, 5, 6), space(post));

        Map<Integer, Integer> codes = put(spaces, Map.of());
        int above = GridFormat.blockIndex(4, 6, 6);
        assertEquals(kinds.codeOf(box(0.375f, -0.5f, 0.375f, 0.625f, 0.5f, 0.625f), 0), codes.get(above));
        assertEquals(2, codes.size());
        assertEquals(1, spaces.overhangs().size());
        assertEquals(HERE, spaces.overhangs().getFirst().section());
    }

    @Test
    void whatReachesIntoAnOrdinaryBlockJoinsItAndASolidOneStaysSolid() {
        BlockShapes post = box(0.375f, 0.5f, 0.375f, 0.625f, 1.5f, 0.625f);
        int block = GridFormat.blockIndex(4, 5, 6);
        int above = GridFormat.blockIndex(4, 6, 6);

        SpacesOfSection underSlab = new SpacesOfSection(kinds, HERE, List.of());
        underSlab.add(block, space(post));
        BlockShapes both = box(0.0f, 0.0f, 0.0f, 1.0f, 0.5f, 1.0f).and(box(0.375f, -0.5f, 0.375f, 0.625f, 0.5f, 0.625f));
        assertEquals(kinds.codeOf(both, 0), put(underSlab, Map.of(above, Blocks.OAK_SLAB.defaultBlockState())).get(above));

        SpacesOfSection underStone = new SpacesOfSection(kinds, HERE, List.of());
        underStone.add(block, space(post));
        assertEquals(Set.of(block), put(underStone, Map.of(above, Blocks.STONE.defaultBlockState())).keySet());
    }

    @Test
    void whatReachesIntoAnotherSectionIsHandedToIt() {
        SpacesOfSection spaces = new SpacesOfSection(kinds, HERE, List.of());
        spaces.add(GridFormat.blockIndex(4, 15, 6), space(box(0.375f, 0.5f, 0.375f, 0.625f, 1.5f, 0.625f)));
        List<Overhang> overhangs = spaces.overhangs();
        assertEquals(1, overhangs.size());
        assertEquals(ABOVE, overhangs.getFirst().section());
        int there = GridFormat.blockIndex(4, 0, 6);
        assertEquals(there, overhangs.getFirst().block());

        SpacesOfSection other = new SpacesOfSection(kinds, ABOVE, overhangs);
        assertTrue(other.isEmpty(), "it has no space of its own");
        assertEquals(Map.of(there, overhangs.getFirst().code()), put(other, Map.of()));
        assertTrue(other.overhangs().isEmpty(), "and hands nothing on");
    }

    @Test
    void aFaceInTheSideOfABlockIsNotInTheNext() {
        BlockShapes whole = box(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f);
        assertTrue(whole.reachingInto(1, 0, 0).isEmpty());
        assertTrue(whole.reachingInto(0, -1, 0).isEmpty());
        // the underside of something that sticks out sideways lies in the side of the block below it, and still belongs beside
        KindTables.Face bottom = new KindTables.Face(new float[] {0.5f, 0.0f, 0.0f}, new float[] {1.0f, 0.0f, 0.0f}, new float[] {0.0f, 0.0f, 1.0f},
            new float[2], new float[2], new float[2], 0);
        BlockShapes faces = new BlockShapes(List.of(bottom), List.of());
        assertEquals(1, faces.reachingInto(1, 0, 0).faces().size());
        assertEquals(-0.5f, faces.reachingInto(1, 0, 0).faces().getFirst().corner()[0]);
        assertTrue(faces.reachingInto(1, -1, 0).isEmpty());
    }

    @Test
    void aSectionIsBuiltAgainOnlyWhenWhatReachesIntoItChanged() {
        SharedSpacesInGrid grid = new SharedSpacesInGrid();
        assertTrue(grid.isEmpty());
        Overhang post = new Overhang(ABOVE, 7, box(0, 0, 0, 1, 1, 1), 40);
        assertTrue(grid.update(HERE, true, List.of(post)).contains(ABOVE));
        assertTrue(grid.has(HERE));
        assertEquals(List.of(post), grid.into(ABOVE));
        assertTrue(grid.into(HERE).isEmpty());

        assertTrue(grid.update(HERE, true, List.of(new Overhang(ABOVE, 7, box(0, 0, 0, 1, 1, 1), 40))).isEmpty(), "the same again");
        assertTrue(grid.update(ABOVE, false, List.of()).isEmpty(), "the section above sends nothing back");
        assertEquals(new LongOpenHashSet(new long[] {ABOVE}), new LongOpenHashSet(grid.update(HERE, true, List.of(new Overhang(ABOVE, 7, box(0, 0, 0, 1, 1, 1), 41)))));

        assertEquals(new LongOpenHashSet(new long[] {ABOVE}), new LongOpenHashSet(grid.update(HERE, false, List.of())));
        assertTrue(grid.into(ABOVE).isEmpty());
        assertTrue(grid.isEmpty());
    }

    @Test
    void theRoomAroundALampKnowsWhatReachesIntoABlock() {
        SharedSpacesInGrid grid = new SharedSpacesInGrid();
        grid.update(HERE, true, List.of(new Overhang(HERE, GridFormat.blockIndex(1, 2, 3), box(0, 0, 0, 1, 1, 1), 5)));
        assertTrue(grid.reachesInto(3 * 16 + 1, -4 * 16 + 2, 5 * 16 + 3));
        assertFalse(grid.reachesInto(3 * 16 + 1, -4 * 16 + 3, 5 * 16 + 3));
        assertTrue(grid.into(HERE).isEmpty(), "its own section knows already");
    }

    @Test
    void tablesGoOnFromOthersAsIfTheyWereOne() {
        KindTables first = new KindTables();
        first.kind(List.of(), box(0, 0, 0, 1, 0.5f, 1).boxes());
        KindTables next = KindTables.after(first.kindWords(), first.shapeWords(), first.maskWords(), 128);
        KindTables.Added sent = next.addedSince(next.beginning());
        assertEquals(0, sent.kinds().length + sent.shapes().length + sent.masks().length);

        int mask = next.mask(new KindTables.Alpha(16, 16, new boolean[256]));
        assertEquals(first.maskWords().length, mask);
        assertEquals(1, next.kind(List.of(face(mask)), List.of()));
        assertDoesNotThrow(next::check);
        sent = next.addedSince(sent);
        assertEquals(GridFormat.KIND_WORDS, sent.kindsAt());
        assertEquals(1, sent.kinds()[0], "its first shape comes after the one there was");
        assertEquals(GridFormat.SHAPE_WORDS, sent.shapesAt());

        assertEquals(2, next.kind(List.of(), box(0, 0, 0, 1, 0.25f, 1).boxes()));
        KindTables.Added later = next.addedSince(sent);
        assertEquals(2 * GridFormat.KIND_WORDS, later.kindsAt());
        assertEquals(0, later.masks().length);
        KindTables.Added all = next.addedSince(next.beginning());
        int[] joined = new int[sent.kinds().length + later.kinds().length];
        System.arraycopy(sent.kinds(), 0, joined, 0, sent.kinds().length);
        System.arraycopy(later.kinds(), 0, joined, sent.kinds().length, later.kinds().length);
        assertArrayEquals(joined, all.kinds());
    }

    @Test
    void aSpaceMayHaveMoreShapesThanABlock() {
        List<KindTables.Box> boxes = new ArrayList<>();
        for (int i = 0; i < GridFormat.MOST_SHAPES_PER_SPACE; i++) {
            boxes.add(new KindTables.Box(0, 0, 0, 1, (i + 1) / 256.0f, 1));
        }
        assertEquals(-1, new KindTables().kind(List.of(), boxes));
        assertFalse(kinds.tables.isTooMuch(List.of(), boxes));
        assertTrue(kinds.codeOf(new BlockShapes(List.of(), boxes), 0) >= GridFormat.FIRST_KIND_CODE);
        boxes.add(new KindTables.Box(0, 0, 0, 0.5f, 1, 1));
        assertTrue(kinds.tables.isTooMuch(List.of(), boxes));
        assertEquals(GridFormat.CODE_NOTHING, kinds.codeOf(new BlockShapes(List.of(), boxes), 0));
    }

    @Test
    void ofTwoAtTheSamePlaceTheSecondCounts() {
        SectionEncoder encoder = new SectionEncoder();
        encoder.start();
        encoder.putSpecial(1, 2, 3, 500);
        encoder.putSpecial(1, 2, 3, 600, GridFormat.BLOCK_PLANT);
        encoder.putSpecial(2, 2, 3, 700);
        int[] record = encoder.finish();
        assertEquals(GridFormat.ENTRIES_AT + 2, record.length);
        assertEquals(600, record[GridFormat.ENTRIES_AT]);
        assertEquals(700, record[GridFormat.ENTRIES_AT + 1]);
    }

    private static KindTables.Face face(int mask) {
        return new KindTables.Face(new float[] {0, 0, 0.5f}, new float[] {1, 0, 0}, new float[] {0, 1, 0}, new float[2], new float[] {16, 0}, new float[] {0, 16}, mask);
    }
}
