package com.thenathe.litelights.render.feature.water;

import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Finds the ground under the thin things rain falls past: fences, walls, panes and bars, chains, signs, doors and the like. The
 * game's heightmap stops at them as it does at a roof, but the ground they stand on gets as wet as the ground beside them. What
 * counts as thin is how much of its block a shape covers seen from above, so other mods' fences are found as well.
 */
final class RainGaps {
    /** How far down from the highest block the ground is looked for (three bits in {@link RainTopGrid}). */
    static final int REACH = RainTopGrid.MOST_THIN;
    private static final int PIXELS = 16;
    /** A wall that joins four others covers 160 of its block's 256 pixels, a chest or a cactus 196. */
    private static final int MOST_COVERED = PIXELS * PIXELS * 2 / 3;

    private final Reference2BooleanOpenHashMap<BlockState> thin = new Reference2BooleanOpenHashMap<>();

    /**
     * How many blocks under the highest one of a column the ground lies that rain reaches past thin things, or 0 if the highest
     * block is the ground, keeps what is under it dry, or has nothing under it within reach.
     */
    int groundBelow(BlockGetter level, BlockPos.MutableBlockPos cursor, int x, int top, int z, int minY) {
        for (int below = 0; below <= REACH && top - below >= minY; below++) {
            BlockState state = level.getBlockState(cursor.set(x, top - below, z));
            if (!state.getFluidState().isEmpty()) {
                return 0;
            }
            if (!isThin(state, level, cursor)) {
                return below;
            }
        }
        return 0;
    }

    /** Whether rain falls past a block: air, and whatever covers little of the ground under it. */
    boolean isThin(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) {
            return true;
        }
        if (thin.containsKey(state)) {
            return thin.getBoolean(state);
        }
        boolean answer = covered(state.getShape(level, pos)) <= MOST_COVERED;
        thin.put(state, answer);
        return answer;
    }

    /** How many of the 256 pixels of its block's floor a shape covers, seen from above. */
    private static int covered(VoxelShape shape) {
        boolean[] pixels = new boolean[PIXELS * PIXELS];
        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
            for (int z = 0; z < PIXELS; z++) {
                for (int x = 0; x < PIXELS; x++) {
                    double middleX = (x + 0.5) / PIXELS;
                    double middleZ = (z + 0.5) / PIXELS;
                    pixels[z * PIXELS + x] |= middleX > minX && middleX < maxX && middleZ > minZ && middleZ < maxZ;
                }
            }
        });
        int covered = 0;
        for (boolean pixel : pixels) {
            covered += pixel ? 1 : 0;
        }
        return covered;
    }
}
