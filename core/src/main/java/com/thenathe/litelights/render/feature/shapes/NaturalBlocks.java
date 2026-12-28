package com.thenathe.litelights.render.feature.shapes;

import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What the world is made of before anybody builds in it. A block that isn't known here counts as built, and one of those is enough
 * to keep the small things on the ground away, so that a mod's blocks only ever make fewer of them.
 */
final class NaturalBlocks {
    /** How far around a place nothing may be built. */
    private static final int AROUND = 2;

    private static final Set<Block> STONES = Set.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE,
        Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.SULFUR, Blocks.CINNABAR, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.BLACKSTONE,
        Blocks.END_STONE);

    private static final Set<Block> SOILS = Set.of(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.MYCELIUM, Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.PALE_MOSS_BLOCK, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM);

    private static final Set<Block> LOOSE = Set.of(Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.CLAY, Blocks.TERRACOTTA, Blocks.NETHERRACK,
        Blocks.SOUL_SAND, Blocks.SOUL_SOIL);

    /** Nothing lies on these, but they are no sign of a building either. */
    private static final Set<Block> OTHERS = Set.of(Blocks.BEDROCK, Blocks.OBSIDIAN, Blocks.MAGMA_BLOCK, Blocks.BASALT, Blocks.SMOOTH_BASALT,
        Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK, Blocks.POWDER_SNOW, Blocks.SNOW, Blocks.SCULK, Blocks.SCULK_VEIN,
        Blocks.AMETHYST_BLOCK, Blocks.BUDDING_AMETHYST, Blocks.AMETHYST_CLUSTER, Blocks.LARGE_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD,
        Blocks.SMALL_AMETHYST_BUD, Blocks.MANGROVE_ROOTS, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.CACTUS, Blocks.SUGAR_CANE, Blocks.BAMBOO,
        Blocks.KELP, Blocks.KELP_PLANT, Blocks.SEA_PICKLE, Blocks.LILY_PAD, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.SHELF_MUSHROOM,
        Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM, Blocks.CRIMSON_FUNGUS, Blocks.WARPED_FUNGUS,
        Blocks.SHROOMLIGHT, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT,
        Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Blocks.SWEET_BERRY_BUSH, Blocks.FIREFLY_BUSH, Blocks.AZALEA, Blocks.FLOWERING_AZALEA,
        Blocks.MOSS_CARPET, Blocks.PALE_MOSS_CARPET, Blocks.PALE_HANGING_MOSS, Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM,
        Blocks.SMALL_DRIPLEAF, Blocks.GLOWSTONE, Blocks.BEE_NEST);

    private NaturalBlocks() {
    }

    /** A whole block that something can lie on, or hang from. */
    static boolean isGround(Block block) {
        return STONES.contains(block) || SOILS.contains(block) || LOOSE.contains(block);
    }

    static boolean isStone(BlockState state) {
        return STONES.contains(state.getBlock());
    }

    /** What trees stand in. */
    static boolean isSoil(GrowthRules.World world, BlockState state) {
        return SOILS.contains(state.getBlock()) || world.hasTag(state, BlockTags.SUBSTRATE_OVERWORLD) || world.hasTag(state, BlockTags.NYLIUM);
    }

    static boolean isWater(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    /** Logs aren't here: whether those are of a tree takes a look at more than one of them. */
    private static boolean isNatural(GrowthRules.World world, BlockState state) {
        Block block = state.getBlock();
        return state.isAir() || isGround(block) || OTHERS.contains(block) || world.hasTag(state, BlockTags.REPLACEABLE) || Trees.isGrownLeaf(state)
            || world.hasTag(state, BlockTags.FLOWERS) || world.hasTag(state, BlockTags.ORES) || world.hasTag(state, BlockTags.BADLANDS_TERRACOTTA) || world.hasTag(state, BlockTags.SPELEOTHEMS)
            || world.hasTag(state, BlockTags.CORALS) || world.hasTag(state, BlockTags.WALL_CORALS) || world.hasTag(state, BlockTags.CORAL_BLOCKS) || world.hasTag(state, BlockTags.WART_BLOCKS);
    }

    /**
     * Whether nothing around a block is built: all of the blocks up to two away to the sides, up to two on the side {@code open}
     * and one on the other are what the world makes, and logs are of living trees.
     */
    static boolean isUntouched(GrowthRules.World world, int x, int y, int z, Direction open) {
        for (int layer = 2; layer >= -1; layer--) {
            int height = y + layer * open.getStepY();
            for (int east = -AROUND; east <= AROUND; east++) {
                for (int south = -AROUND; south <= AROUND; south++) {
                    BlockState state = world.at(x + east, height, z + south);
                    if (!isNatural(world, state) && !Trees.isLiving(world, x + east, height, z + south)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether a floor or a ceiling is level and of one kind of block as far as {@link #isUntouched} looks, as a room's is and a cave's seldom. */
    static boolean isLevelFloor(GrowthRules.World world, int x, int y, int z, Direction open) {
        Block floor = world.at(x, y, z).getBlock();
        for (int east = -AROUND; east <= AROUND; east++) {
            for (int south = -AROUND; south <= AROUND; south++) {
                if (!world.at(x + east, y, z + south).is(floor) || NaturalBlocks.isGround(world.at(x + east, y + open.getStepY(), z + south).getBlock())) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The stone that pebbles on a block are of: its own, or some that comes out of the ground nearby. Null without any. */
    static @Nullable BlockState stoneNearby(GrowthRules.World world, int x, int y, int z) {
        BlockState host = world.at(x, y, z);
        if (isStone(host)) {
            return broken(host);
        }
        if (host.is(Blocks.GRAVEL)) {
            return Blocks.COBBLESTONE.defaultBlockState();
        }
        for (int layer = 1; layer >= 0; layer--) {
            for (int east = -AROUND; east <= AROUND; east++) {
                for (int south = -AROUND; south <= AROUND; south++) {
                    BlockState state = world.at(x + east, y + layer, z + south);
                    if (isStone(state)) {
                        return broken(state);
                    }
                }
            }
        }
        return null;
    }

    /** Stone on the same stone could hardly be seen. */
    private static BlockState broken(BlockState stone) {
        if (stone.is(Blocks.STONE)) {
            return Blocks.COBBLESTONE.defaultBlockState();
        }
        return stone.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : stone;
    }

    /** Moss under moss and roots under soil. Pale moss has the game's own. */
    static @Nullable BlockState threadsUnder(BlockState state) {
        if (state.is(Blocks.MOSS_BLOCK)) {
            return state;
        }
        boolean hasRoots = SOILS.contains(state.getBlock()) && !state.is(Blocks.PALE_MOSS_BLOCK) && !state.is(Blocks.CRIMSON_NYLIUM) && !state.is(Blocks.WARPED_NYLIUM)
            && !state.is(Blocks.MUD);
        return hasRoots ? Blocks.OAK_LOG.defaultBlockState() : null;
    }
}
