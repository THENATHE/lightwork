package com.thenathe.litelights.render.feature.weather.snow;

import com.thenathe.litelights.render.compat.SharedSpaces;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The snow of a space that several blocks share (Joinery). Snow on the ground belongs to the space and lies there once, in
 * its place, however far its pieces stand from theirs. The snow on top of a piece goes where the piece does, except under
 * another one: of two slabs in one space only the upper one has any.
 *
 * @param pieces the first is the block that the world has there
 */
record SharedSnow(List<Piece> pieces) {
    private static final double SIXTEENTHS = SnowSurfaces.GRID;
    private static final double EPSILON = 1.0e-3;

    /** A block and how far it stands from its normal place, in blocks. */
    record Piece(BlockState state, float x, float y, float z) {
        boolean isMoved() {
            return x != 0.0f || y != 0.0f || z != 0.0f;
        }

        private VoxelShape outline() {
            return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }
    }

    /** The space at {@code pos}, or null for an ordinary block. */
    static @Nullable SharedSnow at(@Nullable Level level, BlockPos pos, BlockState state) {
        SharedSpaces spaces = SharedSpaces.get();
        if (level == null || !spaces.mayBeShared(state)) {
            return null;
        }
        List<Piece> pieces = new ArrayList<>(4);
        spaces.forEachPiece(level, pos, state, (piece, x, y, z) -> pieces.add(new Piece(piece, x, y, z)));
        return pieces.isEmpty() ? null : new SharedSnow(pieces);
    }

    Piece host() {
        return pieces.getFirst();
    }

    /** The piece of that state. Where there are several, they stand equally high in nearly every space, which is all that counts here. */
    @Nullable Piece pieceOf(BlockState state) {
        return pieces.stream().filter(piece -> piece.state == state).findFirst().orElse(null);
    }

    /** What the other pieces leave of the top of one, or null if they cover all of it. */
    @Nullable SnowSurfaces reached(SnowSurfaces tops, @Nullable Piece of) {
        VoxelShape below = of == null ? null : of.outline();
        if (below == null || below.isEmpty()) {
            return tops;
        }
        double top = below.bounds().maxY + of.y - EPSILON;
        long[] open = new long[SnowSurfaces.GRID * SnowSurfaces.GRID / Long.SIZE];
        Arrays.fill(open, -1L);
        for (Piece piece : pieces) {
            VoxelShape shape = piece.outline();
            if (piece == of || shape.isEmpty() || shape.bounds().minY + piece.y < top) {
                continue;
            }
            shape.toAabbs().forEach(box -> cover(open, box.move(piece.x - of.x, 0.0, piece.z - of.z)));
        }
        SnowSurfaces reached = tops.within(open);
        return reached.isEmpty() ? null : reached;
    }

    private static void cover(long[] open, AABB box) {
        int fromX = Math.max((int) Math.floor(box.minX * SIXTEENTHS + EPSILON), 0);
        int toX = Math.min((int) Math.ceil(box.maxX * SIXTEENTHS - EPSILON), SnowSurfaces.GRID);
        int fromZ = Math.max((int) Math.floor(box.minZ * SIXTEENTHS + EPSILON), 0);
        int toZ = Math.min((int) Math.ceil(box.maxZ * SIXTEENTHS - EPSILON), SnowSurfaces.GRID);
        for (int z = fromZ; z < toZ; z++) {
            for (int x = fromX; x < toX; x++) {
                int cell = z * SnowSurfaces.GRID + x;
                open[cell >>> 6] &= ~(1L << (cell & 63));
            }
        }
    }
}
