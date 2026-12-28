package com.thenathe.litelights.render.feature.shapes;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Tells a tree from a post, a beam or a wall of the same logs. */
final class Trees {
    /** How far up from a log its leaves are looked for. The tallest trees are about as tall. */
    static final int HEIGHT = 31;
    /** How far to the side the wood can go on the way, as with acacias and large oaks. */
    static final int SIDEWAYS = 5;
    /** That many logs, and it is no tree but a wall. */
    private static final int MOST_LOGS = 64;
    /** Wart blocks have nothing on them that says who placed them, so one or two aren't enough. */
    private static final int WART_BLOCKS = 3;

    private Trees() {
    }

    /** Which pillars are logs isn't known before there is a world, as tags come with it. */
    static boolean isUpright(BlockState state) {
        return state.getBlock() instanceof RotatedPillarBlock && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y;
    }

    /**
     * Whether the wood of a log leads to leaves that grew: from log to log of the same kind, up, slantwise up or level, until one
     * touches a leaf block that nobody placed. The huge fungi of the Nether have wart blocks for leaves, some of which have to be around
     * the stem, and have to stand on the Nether's own ground. Stripped logs are no tree, as nothing strips them but a player.
     */
    static boolean isLiving(GrowthRules.World world, int x, int y, int z) {
        BlockState log = world.at(x, y, z);
        if (!world.hasTag(log, BlockTags.LOGS) || BuiltInRegistries.BLOCK.getKey(log.getBlock()).getPath().startsWith("stripped_")) {
            return false;
        }
        boolean isStem = log.is(Blocks.CRIMSON_STEM) || log.is(Blocks.WARPED_STEM);
        if (isStem && !standsOnNylium(world, x, y, z, log)) {
            return false;
        }
        int wartBlocks = 0;
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayList next = new LongArrayList();
        next.push(BlockPos.asLong(x, y, z));
        seen.add(BlockPos.asLong(x, y, z));
        for (int logs = 0; logs < MOST_LOGS && !next.isEmpty(); logs++) {
            long place = next.popLong();
            int logX = BlockPos.getX(place);
            int logY = BlockPos.getY(place);
            int logZ = BlockPos.getZ(place);
            for (Direction side : Direction.values()) {
                if (!isStem && isGrownLeaf(world.at(logX + side.getStepX(), logY + side.getStepY(), logZ + side.getStepZ()))) {
                    return true;
                }
            }
            if (isStem) {
                wartBlocks += wartBlocksAround(world, logX, logY, logZ);
                if (wartBlocks >= WART_BLOCKS) {
                    return true;
                }
            }
            // straight up comes last and so is taken first, as that is where most crowns are
            for (int up = 0; up <= 1; up++) {
                for (int east = -1; east <= 1; east++) {
                    for (int south = -1; south <= 1; south++) {
                        if (east != 0 || south != 0) {
                            follow(world, log, x, y, z, logX + east, logY + up, logZ + south, seen, next);
                        }
                    }
                }
            }
            follow(world, log, x, y, z, logX, logY + 1, logZ, seen, next);
        }
        return false;
    }

    /** The hat of a huge fungus hangs around its stem and mostly doesn't touch it: there is a block of air between them. */
    private static int wartBlocksAround(GrowthRules.World world, int x, int y, int z) {
        int found = world.hasTag(world.at(x, y + 1, z), BlockTags.WART_BLOCKS) ? 1 : 0;
        for (Direction side : Growth.sides()) {
            for (int away = 1; away <= 2; away++) {
                if (world.hasTag(world.at(x + side.getStepX() * away, y, z + side.getStepZ() * away), BlockTags.WART_BLOCKS)) {
                    found++;
                }
            }
        }
        return found;
    }

    private static void follow(GrowthRules.World world, BlockState log, int fromX, int fromY, int fromZ, int x, int y, int z, LongOpenHashSet seen,
                               LongArrayList next) {
        boolean isInReach = y - fromY <= HEIGHT && Math.abs(x - fromX) <= SIDEWAYS && Math.abs(z - fromZ) <= SIDEWAYS;
        if (isInReach && world.at(x, y, z).is(log.getBlock()) && seen.add(BlockPos.asLong(x, y, z))) {
            next.push(BlockPos.asLong(x, y, z));
        }
    }

    private static boolean standsOnNylium(GrowthRules.World world, int x, int y, int z, BlockState stem) {
        for (int down = 1; down <= HEIGHT; down++) {
            BlockState below = world.at(x, y - down, z);
            if (!below.is(stem.getBlock())) {
                return world.hasTag(below, BlockTags.NYLIUM) || world.hasTag(below, BlockTags.BASE_STONE_NETHER);
            }
        }
        return false;
    }

    static boolean isGrownLeaf(BlockState state) {
        return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
    }

    /** Whether a change of such a block can turn a tree into a post, or the other way round. */
    static boolean isPart(BlockState state) {
        return state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LOGS) || state.is(BlockTags.WART_BLOCKS);
    }
}
