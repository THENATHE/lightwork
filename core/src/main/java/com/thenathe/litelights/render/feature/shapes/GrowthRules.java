package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.RenderSettings;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What grows out of a block, by where it stands and by the blocks around it, so that it is the same each time. The chunk mesh and
 * the grid of the shadow rays are made at different times, and both ask here.
 *
 * <p>Whether a block is picked goes by its place alone, and what it gets by the blocks around it. So a change nearby takes
 * something away or brings it back, and never moves it, and a higher share only adds to what is there.
 *
 * <p>Two rules keep all of this off what players build. Everything on a tree needs {@link Trees#isLiving}: leaves that grew there,
 * on wood that goes up to them. Everything on the ground, on ceilings and under water needs {@link NaturalBlocks#isUntouched}: not
 * one block nearby that the world doesn't make by itself.
 */
public final class GrowthRules {
    /** How far around a block those are that decide about it, but for trees. */
    static final int REACH = 3;
    /** How far a twig can fall from its tree. */
    private static final int FALLS = 3;
    /** Under the water's surface that is, where there is light and surf. */
    private static final int SEA_LIFE_DEPTH = 32;
    private static final int ICICLE_DEPTH = 10;
    private static final float SEA_STARS = 0.35F;

    private GrowthRules() {
    }

    /** The world as far as the rules look, by places in the world. Asked on any thread. */
    public interface World {
        BlockState at(int x, int y, int z);

        /** Whether water is frozen and rain is snow there. */
        boolean isFreezing(int x, int y, int z);

        /** Whether the sea or its beach is there. */
        boolean isSea(int x, int y, int z);

        int seaLevel();

        /** Whether neither the sky nor a lamp reaches the place. */
        boolean isDark(int x, int y, int z);

        /** Tags come with a world, so that is what is asked for them. */
        default boolean hasTag(BlockState state, TagKey<Block> tag) {
            return state.is(tag);
        }
    }

    /**
     * {@code side} is where it is, seen from its block, and {@code turn} which way it is turned if that is above or below.
     * {@code looks} is the block whose pictures it has.
     */
    public record Placed(Growth growth, Direction side, Direction turn, int variant, BlockState looks) {
    }

    /** Whether anything can grow out of such a block at all, as far as that can be told without a world. */
    static boolean canGrowFrom(BlockState state) {
        Block block = state.getBlock();
        return block instanceof CactusBlock || block instanceof LeavesBlock || Trees.isUpright(state) || NaturalBlocks.isGround(block);
    }

    /** What grows out of the block there. With {@code isForShadows} only what grid rays know of. */
    public static List<Placed> growths(World world, int x, int y, int z, RenderSettings.Extras extras, boolean isForShadows) {
        BlockState state = world.at(x, y, z);
        Block block = state.getBlock();
        if (state.isAir()) {
            return List.of();
        }
        Finder finder = new Finder(world, x, y, z, state, extras, isForShadows);
        if (block instanceof CactusBlock) {
            finder.onCactus();
        } else if (Trees.isUpright(state)) {
            finder.onTrunk();
        } else if (block instanceof LeavesBlock) {
            finder.underLeaves();
        } else if (NaturalBlocks.isGround(block)) {
            finder.onGround();
        }
        return finder.found;
    }

    /** Different for each thing at the same place. */
    static long seedOf(int x, int y, int z, int what) {
        return HashCommon.mix(HashCommon.mix(Mth.getSeed(x, y, z)) + what);
    }

    /** The same places for a small share as for a larger one, and more. */
    static boolean isChosen(long seed, float share) {
        return (seed >>> 40) < share * (1 << 24);
    }

    static Direction sideOf(long seed) {
        return Growth.sides().get((int) (seed >> 8) & 3);
    }

    private static int variantOf(long seed) {
        return (int) Math.floorMod(seed >> 20, (long) Growth.VARIANTS);
    }

    private static final class Finder {
        private final World world;
        private final int x;
        private final int y;
        private final int z;
        private final BlockState state;
        private final RenderSettings.Extras extras;
        private final boolean isForShadows;
        private final List<Placed> found = new ArrayList<>();

        Finder(World world, int x, int y, int z, BlockState state, RenderSettings.Extras extras, boolean isForShadows) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.state = state;
            this.extras = extras;
            this.isForShadows = isForShadows;
        }

        void onCactus() {
            long seed = seed(Growth.CACTUS_ARM);
            if (isWanted(Growth.CACTUS_ARM, seed) && world.at(x, y - 1, z).getBlock() instanceof CactusBlock) {
                addBeside(Growth.CACTUS_ARM, sideOf(seed), seed, state);
            }
        }

        void onTrunk() {
            BlockState below = world.at(x, y - 1, z);
            boolean isOnTrunk = Trees.isUpright(below);
            boolean isFoot = !isOnTrunk && NaturalBlocks.isSoil(world, below);
            boolean canHaveRoots = isFoot && isWanted(Growth.ROOT);
            boolean hasBranch = isOnTrunk && isWanted(Growth.BRANCH, seed(Growth.BRANCH));
            boolean hasFungus = isOnTrunk && isWanted(Growth.FUNGUS, seed(Growth.FUNGUS));
            boolean hasKnot = isOnTrunk && isWanted(Growth.KNOT, seed(Growth.KNOT));
            // last, as it looks at the most blocks
            if (!canHaveRoots && !hasBranch && !hasFungus && !hasKnot || !Trees.isLiving(world, x, y, z)) {
                return;
            }
            if (canHaveRoots) {
                for (Direction side : Growth.sides()) {
                    long seed = seedOf(x, y, z, Growth.values().length + side.ordinal());
                    if (isChosen(seed, Growth.ROOT.share(extras)) && at(side, -1).isSolidRender()) {
                        addBeside(Growth.ROOT, side, seed, state);
                    }
                }
            }
            if (hasBranch) {
                addBeside(Growth.BRANCH, sideOf(seed(Growth.BRANCH)), seed(Growth.BRANCH), state);
            }
            if (hasFungus) {
                addBeside(Growth.FUNGUS, sideOf(seed(Growth.FUNGUS)), seed(Growth.FUNGUS), Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
            }
            if (hasKnot) {
                addBeside(Growth.KNOT, sideOf(seed(Growth.KNOT)), seed(Growth.KNOT), state);
            }
        }

        void underLeaves() {
            if (Trees.isGrownLeaf(state)) {
                addIcicles();
            }
        }

        void onGround() {
            addOnTop();
            addBelow();
            addSeaLife();
        }

        private void addOnTop() {
            boolean hasTwig = isWanted(Growth.TWIG, seed(Growth.TWIG)) && NaturalBlocks.isSoil(world, state);
            boolean hasPebbles = isWanted(Growth.PEBBLES, seed(Growth.PEBBLES));
            if (!hasTwig && !hasPebbles) {
                return;
            }
            BlockState above = world.at(x, y + 1, z);
            // a trunk or a cactus beside the place has things of its own that reach into it
            if (!above.isAir() && !NaturalBlocks.isWater(above) || isBesideTrunk(x, y + 1, z)) {
                return;
            }
            if (hasTwig && above.isAir()) {
                BlockState tree = treeNearby();
                if (tree != null && NaturalBlocks.isUntouched(world, x, y, z, Direction.UP)) {
                    addUpright(Growth.TWIG, Direction.UP, sideOf(seed(Growth.TWIG)), seed(Growth.TWIG), tree);
                    return;
                }
            }
            if (hasPebbles) {
                BlockState stone = NaturalBlocks.stoneNearby(world, x, y, z);
                if (stone != null && !NaturalBlocks.isLevelFloor(world, x, y, z, Direction.UP) && NaturalBlocks.isUntouched(world, x, y, z, Direction.UP)) {
                    addUpright(Growth.PEBBLES, Direction.UP, sideOf(seed(Growth.PEBBLES)), seed(Growth.PEBBLES), stone);
                }
            }
        }

        private void addBelow() {
            addIcicles();
            if (!found.isEmpty() && found.getLast().side() == Direction.DOWN || !world.at(x, y - 1, z).isAir()) {
                return;
            }
            BlockState threads = NaturalBlocks.threadsUnder(state);
            if (threads != null && isWanted(Growth.THREADS, seed(Growth.THREADS)) && world.at(x, y - 2, z).isAir()
                && !NaturalBlocks.isLevelFloor(world, x, y, z, Direction.DOWN) && NaturalBlocks.isUntouched(world, x, y, z, Direction.DOWN)) {
                addUpright(Growth.THREADS, Direction.DOWN, sideOf(seed(Growth.THREADS)), seed(Growth.THREADS), threads);
                return;
            }
            addCobweb();
        }

        /** In the corner of two walls under a ceiling, where it is dark. */
        private void addCobweb() {
            long seed = seed(Growth.COBWEB);
            if (!isWanted(Growth.COBWEB, seed) || y >= world.seaLevel() || !NaturalBlocks.isStone(state) || !world.at(x, y - 2, z).isAir()) {
                return;
            }
            Direction turn = sideOf(seed);
            for (int tried = 0; tried < Growth.sides().size(); tried++) {
                if (NaturalBlocks.isGround(at(turn, -1).getBlock()) && NaturalBlocks.isGround(at(turn.getClockWise(), -1).getBlock())) {
                    if (world.isDark(x, y - 1, z) && NaturalBlocks.isUntouched(world, x, y, z, Direction.DOWN)) {
                        addUpright(Growth.COBWEB, Direction.DOWN, turn, seed, Blocks.COBWEB.defaultBlockState());
                    }
                    return;
                }
                turn = turn.getClockWise();
            }
        }

        /** Along an edge that sticks out over open air, in the cold. */
        private void addIcicles() {
            long seed = seed(Growth.ICICLES);
            if (!isWanted(Growth.ICICLES, seed) || y < world.seaLevel() - ICICLE_DEPTH || !world.at(x, y - 1, z).isAir()) {
                return;
            }
            Direction edge = sideOf(seed);
            for (int tried = 0; tried < Growth.sides().size(); tried++) {
                if (at(edge, 0).isAir() && at(edge, -1).isAir()) {
                    if (world.isFreezing(x, y, z) && !isBesideTrunk(x, y - 1, z) && NaturalBlocks.isUntouched(world, x, y, z, Direction.DOWN)) {
                        addUpright(Growth.ICICLES, Direction.DOWN, edge, seed, Blocks.PACKED_ICE.defaultBlockState());
                    }
                    return;
                }
                edge = edge.getClockWise();
            }
        }

        private void addSeaLife() {
            long seed = seed(Growth.BARNACLES);
            if (!isWanted(Growth.BARNACLES, seed) || y >= world.seaLevel() || y < world.seaLevel() - SEA_LIFE_DEPTH) {
                return;
            }
            boolean isStar = isChosen(HashCommon.mix(seed), SEA_STARS);
            // a star can lie on sand, barnacles need rock
            Direction side = isStar && NaturalBlocks.isWater(world.at(x, y + 1, z)) ? Direction.UP : sideOf(seed);
            BlockState beside = side == Direction.UP ? world.at(x, y + 1, z) : at(side, 0);
            if (!isStar && !NaturalBlocks.isStone(state) || !NaturalBlocks.isWater(beside) || !world.isSea(x, y, z)
                || !NaturalBlocks.isUntouched(world, x, y, z, Direction.UP)) {
                return;
            }
            Block[] looks = isStar
                ? new Block[] {Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK}
                : new Block[] {Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.DEAD_TUBE_CORAL_BLOCK, Blocks.DEAD_HORN_CORAL_BLOCK};
            BlockState picture = looks[(int) Math.floorMod(seed >> 12, (long) looks.length)].defaultBlockState();
            found.add(new Placed(isStar ? Growth.SEA_STAR : Growth.BARNACLES, side, sideOf(seed), variantOf(seed), picture));
        }

        private boolean isWanted(Growth growth) {
            return growth.share(extras) > 0.0F && (growth.hasShadow() || !isForShadows);
        }

        private boolean isWanted(Growth growth, long seed) {
            return isWanted(growth) && isChosen(seed, growth.share(extras));
        }

        private long seed(Growth growth) {
            return seedOf(x, y, z, growth.ordinal());
        }

        private BlockState at(Direction side, int up) {
            return world.at(x + side.getStepX(), y + up, z + side.getStepZ());
        }

        private void addUpright(Growth growth, Direction side, Direction turn, long seed, BlockState looks) {
            found.add(new Placed(growth, side, turn, variantOf(seed), looks));
        }

        /** If there is air on that side, and nothing else that grows into it. */
        private void addBeside(Growth growth, Direction side, long seed, BlockState looks) {
            for (Placed other : found) {
                if (other.side() == side) {
                    return;
                }
            }
            if (!at(side, 0).isAir()) {
                return;
            }
            for (Direction other : Growth.sides()) {
                if (other != side.getOpposite() && hasThingsBeside(at(side, 0, other))) {
                    return;
                }
            }
            found.add(new Placed(growth, side, side, variantOf(seed), looks));
        }

        private BlockState at(Direction side, int up, Direction further) {
            return world.at(x + side.getStepX() + further.getStepX(), y + up, z + side.getStepZ() + further.getStepZ());
        }

        private boolean isBesideTrunk(int placeX, int placeY, int placeZ) {
            for (Direction side : Growth.sides()) {
                if (hasThingsBeside(world.at(placeX + side.getStepX(), placeY, placeZ + side.getStepZ()))) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasThingsBeside(BlockState state) {
            return state.getBlock() instanceof CactusBlock || Trees.isUpright(state) && world.hasTag(state, BlockTags.LOGS);
        }

        /** The trunk of a living tree that a twig can have come from. */
        private @Nullable BlockState treeNearby() {
            for (int east = -FALLS; east <= FALLS; east++) {
                for (int south = -FALLS; south <= FALLS; south++) {
                    BlockState trunk = world.at(x + east, y + 1, z + south);
                    if (Trees.isUpright(trunk) && Trees.isLiving(world, x + east, y + 1, z + south)) {
                        return trunk;
                    }
                }
            }
            return null;
        }
    }
}
