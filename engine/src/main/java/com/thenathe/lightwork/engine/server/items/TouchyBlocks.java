package com.thenathe.lightwork.engine.server.items;

import java.lang.reflect.Method;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks that do something with whatever lies in or on them, such as pressure plates, hoppers and water. Told by their
 * classes, so the blocks of other mods are covered too. In doubt a block counts as one of them.
 */
final class TouchyBlocks {
    private static final ClassValue<Boolean> REACTS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return overrides(type, "entityInside", BlockBehaviour.class) || overrides(type, "stepOn", Block.class);
        }
    };

    private TouchyBlocks() {
    }

    static boolean reacts(BlockState state) {
        // a block with more to it than its state may change its shape, or what it does, without anybody noticing
        return !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.getBlock().hasDynamicShape() || REACTS.get(state.getBlock().getClass());
    }

    /** Whether a class between {@code type} and {@code base} has its own version of the method. */
    static boolean overrides(Class<?> type, String method, Class<?> base) {
        for (Class<?> next = type; next != base; next = next.getSuperclass()) {
            if (next == null) {
                return true;
            }
            try {
                for (Method declared : next.getDeclaredMethods()) {
                    if (declared.getName().equals(method)) {
                        return true;
                    }
                }
            } catch (LinkageError unreadable) {
                return true;
            }
        }
        return false;
    }
}
