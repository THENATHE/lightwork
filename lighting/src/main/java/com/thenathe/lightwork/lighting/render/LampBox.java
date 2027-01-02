package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.SharedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The box around a lamp that shares its block space with others (Joinery). The rays to any other lamp end where they get to
 * the lamp's block, which would let its light through everything else that stands in that space. So these say how
 * large the lamp itself is, and its rays end there.
 */
public final class LampBox {
    /** For a lamp in a block of its own. */
    public static final int WHOLE_BLOCK = 0;
    /** Tells a box from the room around a lamp, which the shader finds in the same number ({@code lightwork_grid_lamp}). */
    private static final int IS_BOX = 1 << 31;
    private static final int BITS = 5;
    private static final int MOST = (1 << BITS) - 1;
    private static final int STEPS_PER_BLOCK = 16;

    private LampBox() {
    }

    /**
     * How far one block of a shared space reaches from its light on each side, in sixteenths of a block and five bits each:
     * towards less and more x, then y, then z. {@code x}, {@code y} and {@code z} are where the light is in the block, as if it
     * stood in its normal place.
     */
    public static int of(SharedBlocks.Piece lamp, double x, double y, double z) {
        VoxelShape outline = lamp.state().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

        if (outline.isEmpty()) {
            return IS_BOX;
        }

        var bounds = outline.bounds();
        // the ring or chain on top of a lantern isn't in its outline
        double top = lamp.state().getBlock() instanceof LanternBlock ? 1.0 : bounds.maxY;
        return IS_BOX | steps(x - bounds.minX) | steps(bounds.maxX - x) << BITS
                | steps(y - bounds.minY) << 2 * BITS | steps(top - y) << 3 * BITS
                | steps(z - bounds.minZ) << 4 * BITS | steps(bounds.maxZ - z) << 5 * BITS;
    }

    /** Rounded up, so that no face of the lamp is ever outside. A light can also be beside its block's shape, as over a candle. */
    private static int steps(double blocks) {
        return Math.clamp(Mth.ceil(blocks * STEPS_PER_BLOCK - 1.0e-3), 0, MOST);
    }
}
