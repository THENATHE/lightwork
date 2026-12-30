package com.thenathe.litelights.api;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block spaces that Joinery shares between several small blocks, for modules that look for blocks that shine. The world
 * only names one block of such a space, and the others, or that one itself, can stand away from their normal place. Core
 * asks Joinery; without it no section ever has any.
 */
public final class SharedBlocks {
    /** One block of a space and how far it stands from its normal place, in blocks. */
    public record Piece(BlockState state, float x, float y, float z) {
    }

    public interface Source {
        boolean mayBeIn(long section);

        List<Piece> at(Level level, BlockPos pos, BlockState host);
    }

    private static final Source NONE = new Source() {
        @Override
        public boolean mayBeIn(long section) {
            return false;
        }

        @Override
        public List<Piece> at(Level level, BlockPos pos, BlockState host) {
            return List.of();
        }
    };

    private static Source source = NONE;

    private SharedBlocks() {
    }

    /** Whether a chunk section of the client's world, by {@link SectionPos#asLong()}, can have such a space. On the render thread. */
    public static boolean mayBeIn(long section) {
        return source.mayBeIn(section);
    }

    /** The blocks that share a space, or none for an ordinary block. {@code host} is the one the world has there. */
    public static List<Piece> at(Level level, BlockPos pos, BlockState host) {
        return source.at(level, pos, host);
    }

    /** From core, once. */
    public static void setSource(Source newSource) {
        source = newSource;
    }
}
