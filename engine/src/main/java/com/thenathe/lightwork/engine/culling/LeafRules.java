package com.thenathe.lightwork.engine.culling;

import net.minecraft.core.Direction;

/**
 * Which faces of leaves are left out, and which leaves are drawn without their holes. Positions are relative to the leaf
 * that is being drawn, and none is further away than two blocks.
 *
 * <p>In the solid modes a face is only left out where it lies against a leaf without holes, so nothing can be seen that
 * wasn't there before. {@link LeafMode#HOLLOW} thins out what is seen through the holes, and always leaves two layers of
 * leaves on every side of a crown.
 */
final class LeafRules {
    enum Kind {
        /** Anything that can be seen past. */
        OTHER,
        LEAVES,
        /** Leaves whose model isn't a plain full block, such as those of a resource pack with bushy leaves. Never drawn without holes. */
        LOOSE_LEAVES,
        /** A full block that can't be seen through. */
        SOLID;

        boolean isLeaves() {
            return this == LEAVES || this == LOOSE_LEAVES;
        }
    }

    @FunctionalInterface
    interface Surroundings {
        Kind at(int x, int y, int z);
    }

    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final Direction[] ENDS = {Direction.UP, Direction.DOWN};

    private LeafRules() {
    }

    /** Whether the leaf at this position is drawn without its holes. */
    static boolean isOpaque(LeafMode mode, Surroundings blocks, int x, int y, int z) {
        return switch (mode) {
            case NONE, HOLLOW -> false;
            case SOLID -> blocks.at(x, y, z) == Kind.LEAVES && isClosed(blocks, SIDES, x, y, z) && isClosed(blocks, ENDS, x, y, z);
            case SOLID_AGGRESSIVE -> blocks.at(x, y, z) == Kind.LEAVES && isClosed(blocks, SIDES, x, y, z);
        };
    }

    private static boolean isClosed(Surroundings blocks, Direction[] directions, int x, int y, int z) {
        for (Direction direction : directions) {
            if (blocks.at(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ()) == Kind.OTHER) {
                return false;
            }
        }
        return true;
    }

    /** Whether the leaf in the middle goes without this face. */
    static boolean isHidden(LeafMode mode, Surroundings blocks, Direction face) {
        int x = face.getStepX();
        int y = face.getStepY();
        int z = face.getStepZ();
        return switch (mode) {
            case NONE -> false;
            case HOLLOW -> blocks.at(x, y, z).isLeaves() && blocks.at(2 * x, 2 * y, 2 * z).isLeaves();
            case SOLID, SOLID_AGGRESSIVE -> isOpaque(mode, blocks, x, y, z);
        };
    }
}
