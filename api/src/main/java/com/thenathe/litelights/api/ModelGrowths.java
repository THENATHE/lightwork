package com.thenathe.litelights.api;

import java.util.function.Predicate;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether the model of a block can have small things in the block beside it, such as a branch on a trunk (3D Details). Whoever
 * reads quads and asks which block they belong to finds those outside of their block. On any thread.
 */
public final class ModelGrowths {
    private static volatile Predicate<BlockState> source = state -> false;

    private ModelGrowths() {
    }

    public static void setSource(Predicate<BlockState> growing) {
        source = growing;
    }

    public static boolean canGrowFrom(BlockState state) {
        return source.test(state);
    }
}
