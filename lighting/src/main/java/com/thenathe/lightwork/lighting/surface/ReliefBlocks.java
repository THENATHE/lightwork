package com.thenathe.lightwork.lighting.surface;

import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

/**
 * What {@code relief.glsl} knows of the blocks around the camera, to tell where grooves can go on around an edge: two bits for
 * each of them. A block stays at its place while the camera moves, so only what comes into reach is looked up.
 */
final class ReliefBlocks {
    static final int SIZE = 32;
    static final int BYTES = SIZE * SIZE * SIZE / 4;
    /** From anywhere in the camera's block, with one block more on each side for the neighbours. */
    static final float REACH = SIZE / 2 - 2;

    static final int NOTHING = 0;
    /** Not a whole block, or not known. */
    static final int SOMETHING = 1;
    static final int WHOLE_BLOCK = 2;
    /** Something whose underside covers that of a whole block, such as a slab or stairs that aren't upside down. */
    static final int WHOLE_BELOW = 3;

    /** Finds out what is at a place. */
    interface Source {
        int at(int x, int y, int z);
    }

    private final byte[] blocks = new byte[BYTES];
    private final Map<BlockState, Integer> known = new IdentityHashMap<>();
    private @Nullable Level level;
    private int minX;
    private int minY;
    private int minZ;
    private boolean isFilled;
    private boolean isChanged;

    /** Looks up what has come into reach since the last time. */
    void follow(Level current, double x, double y, double z) {
        if (level != current) {
            level = current;
            isFilled = false;
        }

        follow(source(current), Mth.floor(x), Mth.floor(y), Mth.floor(z));
    }

    void follow(Source source, int x, int y, int z) {
        int oldX = minX;
        int oldY = minY;
        int oldZ = minZ;
        minX = x - SIZE / 2;
        minY = y - SIZE / 2;
        minZ = z - SIZE / 2;
        boolean isNear = Math.abs(minX - oldX) < SIZE && Math.abs(minY - oldY) < SIZE && Math.abs(minZ - oldZ) < SIZE;

        if (!isFilled || !isNear) {
            isFilled = true;
            read(source, minX, minY, minZ, minX + SIZE - 1, minY + SIZE - 1, minZ + SIZE - 1);
            return;
        }

        int maxX = minX + SIZE - 1;
        int maxY = minY + SIZE - 1;
        int maxZ = minZ + SIZE - 1;

        if (minX != oldX) {
            read(source, minX > oldX ? oldX + SIZE : minX, minY, minZ, minX > oldX ? maxX : oldX - 1, maxY, maxZ);
        }

        if (minY != oldY) {
            read(source, minX, minY > oldY ? oldY + SIZE : minY, minZ, maxX, minY > oldY ? maxY : oldY - 1, maxZ);
        }

        if (minZ != oldZ) {
            read(source, minX, minY, minZ > oldZ ? oldZ + SIZE : minZ, maxX, maxY, minZ > oldZ ? maxZ : oldZ - 1);
        }
    }

    void blocksChanged(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        if (level != null) {
            blocksChanged(source(level), fromX, fromY, fromZ, toX, toY, toZ);
        }
    }

    void blocksChanged(Source source, int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        if (isFilled) {
            read(source, Math.max(fromX, minX), Math.max(fromY, minY), Math.max(fromZ, minZ),
                    Math.min(toX, minX + SIZE - 1), Math.min(toY, minY + SIZE - 1), Math.min(toZ, minZ + SIZE - 1));
        }
    }

    private void read(Source source, int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        for (int y = fromY; y <= toY; y++) {
            for (int z = fromZ; z <= toZ; z++) {
                for (int x = fromX; x <= toX; x++) {
                    int index = index(x, y, z);
                    int shift = (index & 3) * 2;
                    byte before = blocks[index >> 2];
                    byte after = (byte) (before & ~(3 << shift) | source.at(x, y, z) << shift);
                    blocks[index >> 2] = after;
                    isChanged |= before != after;
                }
            }
        }
    }

    int at(int x, int y, int z) {
        int index = index(x, y, z);
        return blocks[index >> 2] >> (index & 3) * 2 & 3;
    }

    /** As {@code reliefBlock} in the shader has it. */
    private static int index(int x, int y, int z) {
        int last = SIZE - 1;
        return (y & last) << 10 | (z & last) << 5 | x & last;
    }

    /** Whether anything is different from what was last written. */
    boolean isChanged() {
        return isChanged;
    }

    /** Four blocks in a byte and the lowest first, which in the shader makes sixteen in a number. */
    void write(ByteBuffer data) {
        data.put(blocks);
        isChanged = false;
    }

    private Source source(Level level) {
        var pos = new BlockPos.MutableBlockPos();

        return new Source() {
            private int chunkX = Integer.MIN_VALUE;
            private int chunkZ = Integer.MIN_VALUE;
            private @Nullable ChunkAccess chunk;

            @Override
            public int at(int x, int y, int z) {
                int atX = SectionPos.blockToSectionCoord(x);
                int atZ = SectionPos.blockToSectionCoord(z);

                if (atX != chunkX || atZ != chunkZ) {
                    chunkX = atX;
                    chunkZ = atZ;
                    chunk = level.getChunk(atX, atZ, ChunkStatus.FULL, false);
                }

                return chunk == null ? SOMETHING : known.computeIfAbsent(chunk.getBlockState(pos.set(x, y, z)), ReliefBlocks::of);
            }
        };
    }

    /**
     * What a groove opens into has to be seen through and must not hide any side of the block: snow that covers the top of it
     * has no collision either. The side of water that touches a block isn't drawn, so there would be air in it.
     *
     * <p>What stands out in front of an edge closes it as well, where it lies on that edge and can't be seen through.
     */
    static int of(BlockState state) {
        if (state.isSolidRender()) {
            return WHOLE_BLOCK;
        }

        boolean isEmpty = state.isAir() || state.getFluidState().isEmpty() && state.getOcclusionShape().isEmpty()
                && state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();

        if (isEmpty) {
            return NOTHING;
        }

        return state.canOcclude() && Block.isFaceFull(state.getOcclusionShape(), Direction.DOWN) ? WHOLE_BELOW : SOMETHING;
    }
}
