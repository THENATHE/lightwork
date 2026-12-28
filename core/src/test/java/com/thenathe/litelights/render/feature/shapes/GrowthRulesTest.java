package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettings.Scattered;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GrowthRulesTest {
    private static final RenderSettings.Extras ALL = extras(1.0F);
    /** Far enough apart that nothing in one place is near to another. */
    private static final int APART = 40;

    private final Blocky world = new Blocky();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RenderSettings.Extras extras(float share) {
        Scattered row = new Scattered(true, share);
        return new RenderSettings.Extras(row, row, row, row, row, row, row, row, row, row, row);
    }

    /** Air with some blocks in it, and the tags that the rules ask for. */
    private static final class Blocky implements GrowthRules.World {
        private final Map<Long, BlockState> blocks = new HashMap<>();
        private boolean isFreezing;
        private boolean isSea;

        void set(int x, int y, int z, Block block) {
            set(x, y, z, block.defaultBlockState());
        }

        void set(int x, int y, int z, BlockState state) {
            blocks.put(BlockPos.asLong(x, y, z), state);
        }

        /** A square of ground, five blocks to each side of its middle. */
        void ground(int x, int y, int z, Block block) {
            for (int east = -5; east <= 5; east++) {
                for (int south = -5; south <= 5; south++) {
                    set(x + east, y, z + south, block);
                    set(x + east, y - 1, z + south, block);
                }
            }
        }

        /** A trunk from the ground at {@code y} on, with leaves around its top. */
        void tree(int x, int y, int z, int height, boolean isPlaced) {
            BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, isPlaced);
            set(x, y, z, Blocks.DIRT);
            for (int up = 1; up <= height; up++) {
                set(x, y + up, z, Blocks.OAK_LOG);
            }
            for (Direction side : Growth.sides()) {
                set(x + side.getStepX(), y + height, z + side.getStepZ(), leaves);
            }
            set(x, y + height + 1, z, leaves);
        }

        @Override
        public BlockState at(int x, int y, int z) {
            return blocks.getOrDefault(BlockPos.asLong(x, y, z), Blocks.AIR.defaultBlockState());
        }

        @Override
        public boolean isFreezing(int x, int y, int z) {
            return isFreezing;
        }

        @Override
        public boolean isSea(int x, int y, int z) {
            return isSea;
        }

        @Override
        public int seaLevel() {
            return 63;
        }

        @Override
        public boolean isDark(int x, int y, int z) {
            return true;
        }

        @Override
        public boolean hasTag(BlockState state, TagKey<Block> tag) {
            String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (tag == BlockTags.LOGS) {
                return name.endsWith("_log") || name.endsWith("_stem") && !name.contains("mushroom");
            }
            return tag == BlockTags.WART_BLOCKS && name.endsWith("wart_block") || tag == BlockTags.NYLIUM && name.endsWith("nylium")
                || tag == BlockTags.REPLACEABLE && state.canBeReplaced();
        }
    }

    private List<GrowthRules.Placed> at(int x, int y, int z, RenderSettings.Extras extras) {
        List<GrowthRules.Placed> found = GrowthRules.growths(world, x, y, z, extras, false);
        assertEquals(found, GrowthRules.growths(world, x, y, z, extras, false), "the same place has the same growths");
        return found;
    }

    private List<Growth> kinds(int x, int y, int z) {
        return at(x, y, z, ALL).stream().map(GrowthRules.Placed::growth).toList();
    }

    // --- Cacti --------------------------------------------------------------------------------------

    @Test
    void aTallCactusHasAsManyArmsAsTheRowSays() {
        List<GrowthRules.Placed> arms = new ArrayList<>();
        for (int place = 0; place < 800; place++) {
            world.set(place * 4, 64, 0, Blocks.CACTUS);
            world.set(place * 4, 65, 0, Blocks.CACTUS);
            assertTrue(at(place * 4, 64, 0, ALL).isEmpty(), "not at the ground");
            arms.addAll(at(place * 4, 65, 0, extras(0.5F)));
        }
        assertEquals(400, arms.size(), 60);
        assertEquals(4, arms.stream().map(GrowthRules.Placed::side).distinct().count());
        assertEquals(Growth.VARIANTS, arms.stream().map(GrowthRules.Placed::variant).distinct().count());
    }

    @Test
    void aHigherShareOnlyAdds() {
        int before = 0;
        for (int place = 0; place < 300; place++) {
            world.set(place * 4, 64, 0, Blocks.CACTUS);
            world.set(place * 4, 65, 0, Blocks.CACTUS);
            List<GrowthRules.Placed> few = at(place * 4, 65, 0, extras(0.3F));
            assertTrue(at(place * 4, 65, 0, extras(0.7F)).containsAll(few));
            before += few.size();
        }
        assertTrue(before > 50);
    }

    @Test
    void neverWhereABlockIsOrAnotherCactusReaches() {
        for (int place = 0; place < 200; place++) {
            int x = place * 8;
            world.set(x, 64, 0, Blocks.CACTUS);
            world.set(x, 65, 0, Blocks.CACTUS);
            world.set(x + 1, 65, 0, Blocks.TORCH);
            world.set(x - 2, 65, 0, Blocks.CACTUS);
            for (GrowthRules.Placed arm : at(x, 65, 0, ALL)) {
                assertEquals(Direction.Axis.Z, arm.side().getAxis());
            }
        }
    }

    // --- Trees --------------------------------------------------------------------------------------

    @Test
    void onlyWoodWithLeavesThatGrewHasAnything() {
        world.ground(0, 64, 0, Blocks.GRASS_BLOCK);
        world.tree(0, 64, 0, 6, false);
        world.ground(APART, 64, 0, Blocks.GRASS_BLOCK);
        world.tree(APART, 64, 0, 6, true);
        world.set(2 * APART, 64, 0, Blocks.DIRT);
        for (int up = 1; up <= 6; up++) {
            world.set(2 * APART, 64 + up, 0, Blocks.OAK_LOG);
        }
        assertTrue(kinds(0, 65, 0).contains(Growth.ROOT));
        assertTrue(kinds(0, 67, 0).stream().anyMatch(growth -> growth == Growth.BRANCH || growth == Growth.FUNGUS || growth == Growth.KNOT));
        for (int up = 1; up <= 6; up++) {
            assertTrue(at(APART, 64 + up, 0, ALL).isEmpty(), "leaves that a player placed");
            assertTrue(at(2 * APART, 64 + up, 0, ALL).isEmpty(), "a post");
        }
    }

    @Test
    void theWoodHasToLeadToTheLeaves() {
        // the post of a house right under the crown of a tree beside it
        world.tree(0, 64, 0, 9, false);
        for (int up = 1; up <= 6; up++) {
            world.set(2, 64 + up, 0, Blocks.OAK_LOG);
        }
        assertFalse(Trees.isLiving(world, 2, 66, 0));
        assertTrue(Trees.isLiving(world, 0, 66, 0));
        // an acacia's trunk goes up slantwise
        for (int up = 0; up < 3; up++) {
            world.set(APART + up, 65 + up, 0, Blocks.ACACIA_LOG);
        }
        assertFalse(Trees.isLiving(world, APART, 65, 0));
        world.set(APART + 3, 67, 0, Blocks.ACACIA_LEAVES);
        assertTrue(Trees.isLiving(world, APART, 65, 0));
    }

    @Test
    void theTallestTreesAreTreesDownToTheirFoot() {
        world.ground(0, 64, 0, Blocks.GRASS_BLOCK);
        world.tree(0, 64, 0, 30, false);
        assertTrue(kinds(0, 65, 0).contains(Growth.ROOT));
    }

    @Test
    void strippedLogsAreNoTree() {
        world.tree(0, 64, 0, 5, false);
        for (int up = 1; up <= 5; up++) {
            world.set(0, 64 + up, 0, Blocks.STRIPPED_OAK_LOG);
        }
        assertFalse(Trees.isLiving(world, 0, 66, 0));
    }

    @Test
    void hugeFungiAreTreesOfTheNether() {
        for (int x : new int[] {0, APART}) {
            world.set(x, 64, 0, x == 0 ? Blocks.CRIMSON_NYLIUM : Blocks.STONE_BRICKS);
            for (int up = 1; up <= 6; up++) {
                world.set(x, 64 + up, 0, Blocks.CRIMSON_STEM);
            }
            world.set(x, 71, 0, Blocks.NETHER_WART_BLOCK);
            assertFalse(Trees.isLiving(world, x, 66, 0), "one wart block is no crown");
            // the hat hangs around the stem with air between them
            for (Direction side : Growth.sides()) {
                world.set(x + 2 * side.getStepX(), 69, 2 * side.getStepZ(), Blocks.NETHER_WART_BLOCK);
            }
        }
        assertTrue(Trees.isLiving(world, 0, 66, 0));
        assertFalse(Trees.isLiving(world, APART, 66, 0), "the pillar of a room");
    }

    @Test
    void leavesHaveNothingInThem() {
        world.tree(0, 64, 0, 5, false);
        for (Direction side : Growth.sides()) {
            assertTrue(at(side.getStepX(), 69, side.getStepZ(), ALL).isEmpty());
        }
    }

    // --- On the ground, under ceilings, in water ---------------------------------------------------

    @Test
    void pebblesAreNotNearAnythingBuilt() {
        world.ground(0, 70, 0, Blocks.STONE);
        world.set(1, 70, 1, Blocks.GRASS_BLOCK);
        assertEquals(List.of(Growth.PEBBLES), kinds(0, 70, 0));
        world.set(-2, 71, 2, Blocks.TORCH);
        assertTrue(kinds(0, 70, 0).isEmpty());
        world.set(-2, 71, 2, Blocks.SHORT_GRASS);
        assertEquals(List.of(Growth.PEBBLES), kinds(0, 70, 0));
        world.set(0, 71, 0, Blocks.STONE);
        assertTrue(kinds(0, 70, 0).isEmpty(), "covered");
    }

    @Test
    void aLevelFloorOfOneKindIsNoPlaceForPebbles() {
        world.ground(0, 70, 0, Blocks.STONE);
        assertTrue(kinds(0, 70, 0).isEmpty());
        world.set(2, 71, 0, Blocks.STONE);
        assertEquals(List.of(Growth.PEBBLES), kinds(0, 70, 0));
    }

    @Test
    void pebblesOnGrassNeedStoneNearby() {
        world.ground(0, 70, 0, Blocks.GRASS_BLOCK);
        world.set(2, 70, 0, Blocks.DIRT);
        assertTrue(kinds(0, 70, 0).isEmpty());
        world.set(2, 70, 0, Blocks.GRANITE);
        assertTrue(at(0, 70, 0, ALL).getFirst().looks().is(Blocks.GRANITE));
    }

    @Test
    void twigsLieByLivingTreesOnly() {
        world.ground(0, 70, 0, Blocks.GRASS_BLOCK);
        world.tree(2, 70, 0, 6, true);
        assertTrue(kinds(0, 70, 0).isEmpty());
        world.tree(2, 70, 0, 6, false);
        assertEquals(List.of(Growth.TWIG), kinds(0, 70, 0));
        assertTrue(kinds(1, 70, 0).isEmpty(), "that is where its roots are");
        world.set(0, 71, 2, Blocks.OAK_LOG);
        assertTrue(kinds(0, 70, 0).isEmpty(), "a log that somebody put there");
    }

    @Test
    void iciclesHangAtColdEdges() {
        world.set(0, 80, 0, Blocks.STONE);
        world.set(1, 80, 0, Blocks.STONE);
        world.set(-1, 80, 0, Blocks.STONE);
        world.set(0, 80, 1, Blocks.STONE);
        assertFalse(kinds(0, 80, 0).contains(Growth.ICICLES));
        world.isFreezing = true;
        GrowthRules.Placed icicles = at(0, 80, 0, ALL).stream().filter(placed -> placed.growth() == Growth.ICICLES).findFirst().orElseThrow();
        assertEquals(Direction.NORTH, icicles.turn());
        world.set(0, 80, -1, Blocks.STONE);
        assertFalse(kinds(0, 80, 0).contains(Growth.ICICLES), "not in the middle of a ceiling");
        world.set(0, 80, -1, Blocks.AIR);
        world.set(1, 80, 0, Blocks.STONE_BRICKS);
        assertFalse(kinds(0, 80, 0).contains(Growth.ICICLES), "not on a building");
    }

    @Test
    void cobwebsNeedACornerUnderground() {
        world.ground(0, 41, 0, Blocks.STONE);
        world.set(1, 39, 0, Blocks.STONE);
        assertTrue(kinds(0, 40, 0).isEmpty(), "one wall is no corner");
        world.set(0, 39, 1, Blocks.STONE);
        GrowthRules.Placed web = at(0, 40, 0, ALL).getFirst();
        assertEquals(Growth.COBWEB, web.growth());
        assertEquals(Set.of(Direction.EAST, Direction.SOUTH), Set.of(web.turn(), web.turn().getClockWise()));
        world.set(-1, 38, -1, Blocks.OAK_PLANKS);
        assertTrue(kinds(0, 40, 0).isEmpty());
    }

    @Test
    void seaLifeIsInTheSeaOnly() {
        Set<Growth> found = new HashSet<>();
        for (int place = 0; place < 40; place++) {
            int x = place * 10;
            for (int east = -3; east <= 3; east++) {
                for (int south = -3; south <= 3; south++) {
                    for (int up = -3; up <= 3; up++) {
                        world.set(x + east, 55 + up, south, Blocks.WATER);
                    }
                }
            }
            world.set(x, 55, 0, Blocks.STONE);
            world.isSea = false;
            assertTrue(kinds(x, 55, 0).stream().noneMatch(growth -> growth == Growth.BARNACLES || growth == Growth.SEA_STAR));
            world.isSea = true;
            found.addAll(kinds(x, 55, 0));
        }
        assertTrue(found.contains(Growth.BARNACLES) && found.contains(Growth.SEA_STAR));
    }

    @Test
    void nothingIsThereWithAllRowsOff() {
        world.tree(0, 64, 0, 6, false);
        world.ground(APART, 70, 0, Blocks.STONE);
        world.set(APART + 1, 71, 0, Blocks.GRAVEL);
        for (int up = 0; up <= 7; up++) {
            assertTrue(at(0, 64 + up, 0, RenderSettings.Extras.DEFAULTS).isEmpty());
        }
        assertTrue(at(APART, 70, 0, RenderSettings.Extras.DEFAULTS).isEmpty());
        assertFalse(RenderSettings.Extras.DEFAULTS.isAnyOn());
    }

    // --- Shapes -------------------------------------------------------------------------------------

    @Test
    void everyShapeStaysInItsBlockButForWhereItGrowsFrom() {
        for (Growth growth : Growth.values()) {
            for (Direction side : Direction.values()) {
                for (Direction turn : Growth.sides()) {
                    for (int variant = 0; variant < Growth.VARIANTS; variant++) {
                        for (float[] box : growth.boxes(side, turn, variant)) {
                            for (int axis = 0; axis < 3; axis++) {
                                assertTrue(box[axis] < box[axis + 3], growth + " " + side);
                                boolean isTowardsHost = axis == side.getAxis().ordinal();
                                float room = isTowardsHost ? 1.0F / 16.0F : 0.0F;
                                assertTrue(box[axis] >= -room && box[axis + 3] <= 1.0F + room, growth + " " + side);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void whatGrowsOutOfABlockTouchesItOnEverySide() {
        for (Growth growth : List.of(Growth.KNOT, Growth.BARNACLES, Growth.SEA_STAR)) {
            for (Direction side : Direction.values()) {
                float[] box = growth.boxes(side, Direction.SOUTH, 0)[0];
                int axis = side.getAxis().ordinal();
                boolean isPositive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                assertEquals(isPositive ? 0.0F : 1.0F, box[isPositive ? axis : axis + 3], growth + " " + side);
            }
        }
    }

    /** The game's icicle block is at least five pixels wide and thirteen long. */
    @Test
    void iciclesAreMuchSmallerThanTheBlock() {
        for (int variant = 0; variant < Growth.VARIANTS; variant++) {
            for (float[] box : Growth.ICICLES.boxes(Direction.DOWN, Direction.EAST, variant)) {
                assertTrue(box[3] - box[0] <= 2.0F / 16.0F && box[5] - box[2] <= 2.0F / 16.0F);
                assertTrue(box[1] >= 10.0F / 16.0F);
            }
        }
    }
}
