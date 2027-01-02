package com.thenathe.litelights.render.feature.farterrain.land;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import org.jspecify.annotations.Nullable;

/**
 * The voxels of all but the coarsest tiles, used again for the next one. A tile of blocks takes 2 MB, and predicting, refining and meshing
 * land goes through hundreds of them a minute. Java puts arrays of that size into memory of their own that only a
 * larger collection clears, so making them anew had the whole game stop for it every second or two.
 *
 * <p>Whoever took a tile may give it back once nobody else has it. A tile that isn't given back is only garbage, as it was.
 */
public final class TilePool {
    /** Of less, Java makes and forgets them easily. */
    static final int LEAST_VOXELS = 40 * TileVoxels.COLUMNS;
    /**
     * Of each size, what the workers have in hand at once, about: 47 MB of tiles of blocks, and half as much of each size
     * after it. Counted together up to 2.2.1, a run of one size left no room for the next, which was made anew each time.
     */
    static final int MOST_KEPT = 24;

    private record Voxels(int[] states, byte[] light) {
    }

    /** By how many voxels they are. */
    private static final Int2ObjectMap<Deque<Voxels>> KEPT = new Int2ObjectOpenHashMap<>();

    private TilePool() {
    }

    /** A tile of air that nobody has seen. */
    public static TileVoxels blank(int level, int minY, int height) {
        Voxels voxels = take(height);
        if (voxels == null) {
            return new TileVoxels(level, minY, height);
        }
        Arrays.fill(voxels.states, 0);
        Arrays.fill(voxels.light, (byte) 0);
        return new TileVoxels(level, minY, height, voxels.states, voxels.light);
    }

    /** The same with anything at all for voxels, for whoever writes every one of them. */
    static TileVoxels unfilled(int level, int minY, int height) {
        Voxels voxels = take(height);
        return voxels == null ? new TileVoxels(level, minY, height) : new TileVoxels(level, minY, height, voxels.states, voxels.light);
    }

    /** The tile must not be read or written after this. */
    static void giveBack(@Nullable TileVoxels tile) {
        if (tile == null || tile.states.length < LEAST_VOXELS) {
            return;
        }
        synchronized (KEPT) {
            Deque<Voxels> kept = KEPT.computeIfAbsent(tile.states.length, voxels -> new ArrayDeque<>());
            if (kept.size() < MOST_KEPT) {
                kept.addFirst(new Voxels(tile.states, tile.light));
            }
        }
    }

    /** Far terrain has closed. */
    static void clear() {
        synchronized (KEPT) {
            KEPT.clear();
        }
    }

    static int kept() {
        synchronized (KEPT) {
            return KEPT.values().stream().mapToInt(Deque::size).sum();
        }
    }

    private static @Nullable Voxels take(int height) {
        int voxels = height * TileVoxels.COLUMNS;
        if (voxels < LEAST_VOXELS) {
            return null;
        }
        synchronized (KEPT) {
            Deque<Voxels> kept = KEPT.get(voxels);
            return kept == null ? null : kept.pollFirst();
        }
    }
}
