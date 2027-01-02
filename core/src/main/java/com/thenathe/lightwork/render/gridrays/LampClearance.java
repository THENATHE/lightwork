package com.thenathe.lightwork.render.gridrays;

import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.render.compat.SharedSpaces;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.LongPredicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The room around each lamp that has nothing in it that casts a shadow: a box of blocks around the lamp's own. A
 * surface within that box sees the lamp whatever else there is, as the way from any point of a box to another stays
 * inside it, so its shader sends no ray through the blocks ({@code lightwork_grid_lamp_is_clear} in grid_rays.glsl).
 *
 * <p>A lamp's box is worked out when the lamp is first asked about and again after a block near it changed; never
 * because a frame went by. A box can have fifteen thousand blocks in it, so one lamp in the open can take a few
 * frames, and a flight over new land has as much to read in every frame as in any other. Until a box is there,
 * nothing is known about its lamp and the lamp's rays are sent.
 * Render thread only.
 */
public final class LampClearance {
    /** A box goes on past its lamp's block by at most this much on each side, which is as much as four bits hold. */
    static final int MOST = 12;
    private static final int UNKNOWN = 0;
    /** The bit that tells a box of the lamp's block alone, which is all zeroes, from a lamp nothing is known of. */
    private static final int KNOWN = 1 << 24;
    /** Blocks that are read in one frame, past which the layer that is being read is the last. A layer has 625 at most. */
    static final int MOST_BLOCKS_PER_FRAME = 3000;
    private static final int FRAMES_BETWEEN_SWEEPS = 1200;

    private final Long2IntOpenHashMap boxes = new Long2IntOpenHashMap();
    private final LongArrayFIFOQueue waiting = new LongArrayFIFOQueue();
    private final LongOpenHashSet queued = new LongOpenHashSet();
    private final LongOpenHashSet askedAbout = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
    /** The box that is being worked out, null between two lamps. */
    private @Nullable Growth growing;
    private int framesSinceSweep;

    /**
     * How far the empty room around a lamp's block goes: four bits each towards less and more x, then y, then z, as
     * the shader reads them. 0 while nothing is known, and for a lamp with something right beside it on every side.
     */
    public int around(int blockX, int blockY, int blockZ) {
        long lamp = BlockPos.asLong(blockX, blockY, blockZ);
        askedAbout.add(lamp);
        int box = boxes.get(lamp);
        if (box == UNKNOWN && queued.add(lamp)) {
            waiting.enqueue(lamp);
        }
        return box & ~KNOWN;
    }

    /**
     * Works out the boxes that were asked for, a few layers in a frame. {@code reachedInto} knows the blocks that something of a
     * shared block space beside them reaches into, which is in a ray's way there as well.
     */
    public void update(ClientLevel level, BlockKinds kinds, Casts reachedInto) {
        update((x, y, z) -> casts(level, kinds, x, y, z) || reachedInto.test(x, y, z));
        if (++framesSinceSweep >= FRAMES_BETWEEN_SWEEPS) {
            // lamps that are gone, or far away
            framesSinceSweep = 0;
            boxes.keySet().retainAll(askedAbout);
            askedAbout.clear();
        }
    }

    void update(Casts casts) {
        int read = 0;
        while (read < MOST_BLOCKS_PER_FRAME) {
            if (growing == null) {
                if (waiting.isEmpty()) {
                    break;
                }
                growing = new Growth(waiting.dequeueLong());
            }
            read += growing.next(casts);
            if (growing.isDone()) {
                queued.remove(growing.lamp);
                boxes.put(growing.lamp, KNOWN | growing.box());
                growing = null;
            }
        }
        FrameWork.count(FrameWork.Kind.CLEARANCE_BLOCKS, read);
    }

    /** Whether the block at a place in the world can be in a ray's way. */
    @FunctionalInterface
    interface Casts {
        boolean test(int blockX, int blockY, int blockZ);
    }

    private boolean casts(ClientLevel level, BlockKinds kinds, int blockX, int blockY, int blockZ) {
        // Land that isn't loaded reads as air, and the grid has nothing there either. Once it arrives the box is measured anew (columnChanged).
        BlockState state = level.getBlockState(position.set(blockX, blockY, blockZ));
        return !state.isAir() && (kinds.codeOf(state) != GridFormat.CODE_NOTHING || SharedSpaces.get().isShared(level, position, state));
    }

    /**
     * A box that grows from a lamp's block, a layer at a time on each side in turn, for as long as the layer is empty.
     */
    static final class Growth {
        final long lamp;
        private final int[] middle;
        /** How far the box goes towards less and more along each axis, in the order of GridFormat.side. */
        private final int[] reach = new int[GridFormat.SIDES];
        private final boolean[] isOpen = {true, true, true, true, true, true};
        private int openSides = GridFormat.SIDES;
        private int side;

        Growth(long lamp) {
            this.lamp = lamp;
            middle = new int[] {BlockPos.getX(lamp), BlockPos.getY(lamp), BlockPos.getZ(lamp)};
        }

        boolean isDone() {
            return openSides == 0;
        }

        /** Tries one more layer on the side whose turn it is. Returns how many blocks it read. */
        int next(Casts casts) {
            while (!isOpen[side]) {
                side = (side + 1) % GridFormat.SIDES;
            }
            int read = readBeyond(casts);
            if (read > 0) {
                reach[side]++;
            }
            if (read <= 0 || reach[side] == MOST) {
                isOpen[side] = false;
                openSides--;
            }
            side = (side + 1) % GridFormat.SIDES;
            return Math.abs(read);
        }

        /** How many blocks the next layer on this side has, all empty, or how many were read up to one that isn't, below 0. */
        private int readBeyond(Casts casts) {
            int axis = side >> 1;
            int[] low = {middle[0] - reach[0], middle[1] - reach[2], middle[2] - reach[4]};
            int[] high = {middle[0] + reach[1], middle[1] + reach[3], middle[2] + reach[5]};
            int layer = (side & 1) == 1 ? high[axis] + 1 : low[axis] - 1;
            low[axis] = layer;
            high[axis] = layer;
            int read = 0;
            for (int y = low[1]; y <= high[1]; y++) {
                for (int z = low[2]; z <= high[2]; z++) {
                    for (int x = low[0]; x <= high[0]; x++) {
                        read++;
                        if (casts.test(x, y, z)) {
                            return -read;
                        }
                    }
                }
            }
            return read;
        }

        /** Four bits for each side, as the shader reads them. */
        int box() {
            int box = 0;
            for (int at = 0; at < GridFormat.SIDES; at++) {
                box |= reach[at] << at * 4;
            }
            return box;
        }
    }

    /** A block changed: every lamp it is near enough to matter to is measured again before its box is used. */
    public void blockChanged(int blockX, int blockY, int blockZ) {
        forgetWithin(blockX, blockY, blockZ, blockX, blockY, blockZ);
    }

    /** The same for a chunk section whose blocks arrived or changed together. */
    public void sectionChanged(int sectionX, int sectionY, int sectionZ) {
        forgetWithin(sectionX << 4, sectionY << 4, sectionZ << 4, (sectionX << 4) + 15, (sectionY << 4) + 15, (sectionZ << 4) + 15);
    }

    /** A chunk arrived. */
    public void columnChanged(int chunkX, int chunkZ) {
        forgetWithin(chunkX << 4, Integer.MIN_VALUE / 2, chunkZ << 4, (chunkX << 4) + 15, Integer.MAX_VALUE / 2, (chunkZ << 4) + 15);
    }

    private void forgetWithin(int lowX, int lowY, int lowZ, int highX, int highY, int highZ) {
        // a block one past the furthest a box can go is what may have stopped it there
        int near = MOST + 1;
        LongPredicate isNear = lamp -> {
            int x = BlockPos.getX(lamp);
            int y = BlockPos.getY(lamp);
            int z = BlockPos.getZ(lamp);
            return x >= lowX - near && x <= highX + near && y >= lowY - near && y <= highY + near && z >= lowZ - near && z <= highZ + near;
        };
        boxes.keySet().removeIf(isNear);
        if (growing != null && isNear.test(growing.lamp)) {
            // some of what it has read may not be so any more
            growing = new Growth(growing.lamp);
        }
    }

    /** Another world, or other shapes for the blocks. */
    public void clear() {
        boxes.clear();
        waiting.clear();
        queued.clear();
        askedAbout.clear();
        growing = null;
    }
}
