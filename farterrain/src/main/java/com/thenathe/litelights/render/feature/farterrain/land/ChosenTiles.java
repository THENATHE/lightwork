package com.thenathe.litelights.render.feature.farterrain.land;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The tiles chosen for their ground, nearest first, with each one's box beside it: every frame the camera moves, all of
 * them are tested against the view, and going to each tile's own objects for that took longer than the test.
 *
 * <p>The chooser's thread fills one of these while the render thread draws by the last, and compares the two, so the render
 * thread only has to deal with the tiles that came, went or changed ({@link #appeared}, {@link #left}, {@link #follow}).
 */
final class ChosenTiles {
    /** What {@link #box} holds of each tile: west, north, its span, lowest and highest y. */
    private static final int BOX_INTS = 5;

    /** Which choice this is; no two that are compared have the same. */
    int number;
    /** The tiles that weren't in the choice before, by place. */
    final IntArrayList appeared = new IntArrayList();
    /** The tiles of the choice before that aren't in this one. */
    final LongArrayList left = new LongArrayList();
    private int size;
    private @Nullable MeshEntry[] entries = new MeshEntry[0];
    private long[] keys = new long[0];
    private double[] distances = new double[0];
    private int[] boxes = new int[0];
    private long[] fadingUntil = new long[0];

    /**
     * Fills this with the tiles at {@code order} in {@code tiles}, on the chooser's thread. Fades carry on from
     * {@code before}; {@code meshes} are the meshes the walk went by.
     */
    void fill(List<MeshEntry> tiles, DoubleArrayList tileDistances, int[] order, ChosenTiles before, Long2ObjectOpenHashMap<MeshEntry> meshes) {
        number = before.number + 1;
        appeared.clear();
        left.clear();
        makeRoom(order.length);
        Arrays.fill(entries, order.length, Math.max(order.length, size), null);
        size = order.length;
        for (int i = 0; i < size; i++) {
            MeshEntry entry = tiles.get(order[i]);
            keys[i] = entry.key;
            distances[i] = tileDistances.getDouble(order[i]);
            put(i, entry);
            if (entry.choice == before.number) {
                fadingUntil[i] = before.fadingUntil[entry.place];
            } else {
                fadingUntil[i] = 0L;
                appeared.add(i);
            }
            entry.choice = number;
            entry.place = i;
        }
        for (int i = 0; i < before.size; i++) {
            MeshEntry entry = before.entries[i];
            if (entry != null && entry.choice == number) {
                continue;
            }
            // A mesh replaced since is the same tile, and chosen or not as its new mesh is.
            MeshEntry now = meshes.get(before.keys[i]);
            if (now == null || now.choice != number) {
                left.add(before.keys[i]);
            }
        }
    }

    /** Brings the chooser's own map of the meshes up to date with the meshes that came and went since the last walk, in order. */
    static void bringUpToDate(Long2ObjectOpenHashMap<MeshEntry> meshes, List<MeshEntry> changes) {
        for (MeshEntry entry : changes) {
            if (entry.letGo) {
                meshes.remove(entry.key);
                continue;
            }
            MeshEntry before = meshes.put(entry.key, entry);
            if (before != null) {
                entry.choice = before.choice;
                entry.place = before.place;
            }
        }
    }

    /**
     * Follows, on the render thread, the meshes that came and went while the walk ran: {@code walked} are those it went by,
     * {@code current} those there are now. A tile whose mesh is gone is no longer drawn.
     */
    void follow(List<MeshEntry> changes, Long2ObjectOpenHashMap<MeshEntry> walked, Long2ObjectOpenHashMap<MeshEntry> current) {
        for (MeshEntry change : changes) {
            MeshEntry before = walked.get(change.key);
            if (before == null || before.choice != number) {
                continue;
            }
            MeshEntry now = current.get(change.key);
            if (now == null || now.quads == 0) {
                entries[before.place] = null;
            } else {
                put(before.place, now);
                now.choice = number;
                now.place = before.place;
            }
        }
    }

    private void makeRoom(int tiles) {
        if (tiles <= entries.length) {
            return;
        }
        int room = Math.max(256, tiles + tiles / 4);
        entries = Arrays.copyOf(entries, room);
        keys = new long[room];
        distances = new double[room];
        boxes = new int[room * BOX_INTS];
        fadingUntil = new long[room];
    }

    private void put(int place, MeshEntry entry) {
        entries[place] = entry;
        int span = TileKey.span(TileKey.level(entry.key));
        int box = place * BOX_INTS;
        boxes[box] = TileKey.originX(entry.key);
        boxes[box + 1] = TileKey.originZ(entry.key);
        boxes[box + 2] = span;
        boxes[box + 3] = entry.lowestY;
        boxes[box + 4] = entry.highestY;
    }

    int size() {
        return size;
    }

    /** Null for a tile whose mesh has gone since it was chosen. */
    @Nullable MeshEntry entry(int place) {
        return entries[place];
    }

    long key(int place) {
        return keys[place];
    }

    /** From the camera to the tile when it was chosen. */
    double distance(int place) {
        return distances[place];
    }

    int minX(int place) {
        return boxes[place * BOX_INTS];
    }

    int minZ(int place) {
        return boxes[place * BOX_INTS + 1];
    }

    int span(int place) {
        return boxes[place * BOX_INTS + 2];
    }

    int lowestY(int place) {
        return boxes[place * BOX_INTS + 3];
    }

    int highestY(int place) {
        return boxes[place * BOX_INTS + 4];
    }

    long fadingUntil(int place) {
        return fadingUntil[place];
    }

    void fadeUntil(int place, long until) {
        fadingUntil[place] = until;
    }

    boolean contains(long key) {
        for (int i = 0; i < size; i++) {
            if (keys[i] == key) {
                return true;
            }
        }
        return false;
    }
}
