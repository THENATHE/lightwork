package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.api.FrameWork;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where mobs are and were in the last few frames, for a lamp to ask which of them are near it
 * ({@link MoverDirections}).
 *
 * <p>The frames before count because of Shadow refresh: an answer of a lamp's ray that is kept may be from as many
 * frames ago as a round of the refresh takes, and it has to be found again wherever a mob was in the way then or is
 * now. With the places a mob has left in the list, the boxes need no room around them for how far a mob may have
 * moved, and a mob that stands still is the one box it is.
 */
final class MoversLately {
    /**
     * A round of the refresh is four frames at most for the sun, and eight for lamps with "Torches take turns half as
     * often". With fewer frames than a round has, a square whose answer is older than the list kept the shadow of a
     * mob that had walked on until its own turn came, which showed as squares trailing a moving shadow.
     */
    static final int FRAMES = 9;
    private static final int CELL = 32;
    /** A lamp's reach and what a box may count for past its sides, generously. */
    private static final float NEAR = MoverBoxes.LAMP_REACH + 2.0f;

    /** Where a box is in the world, in steps too small to see. The same box seen from another corner is rounded another way. */
    record Place(long minX, long minY, long minZ, long maxX, long maxY, long maxZ) {
        private static final double STEPS = 256.0;

        static Place of(MoverBoxes.Box box, int cornerX, int cornerY, int cornerZ) {
            return new Place(steps(box.minX(), cornerX), steps(box.minY(), cornerY), steps(box.minZ(), cornerZ),
                steps(box.maxX(), cornerX), steps(box.maxY(), cornerY), steps(box.maxZ(), cornerZ));
        }

        private static long steps(float position, int corner) {
            return Math.round((position + (double) corner) * STEPS);
        }
    }

    private record Frame(List<MoverBoxes.Box> boxes, int cornerX, int cornerY, int cornerZ) {
    }

    private final ArrayDeque<Frame> frames = new ArrayDeque<>();
    /**
     * For each cell of {@link #CELL} blocks, the boxes in it, relative to the latest corner. A lamp looks at the few cells
     * around it: there are more boxes to sort in than lamps to ask, with every mob in here from nine frames.
     */
    private final Long2ObjectOpenHashMap<List<MoverBoxes.Box>> byCell = new Long2ObjectOpenHashMap<>();
    private final List<MoverBoxes.Box> near = new ArrayList<>();
    private int cornerX;
    private int cornerY;
    private int cornerZ;

    /** Once a frame: the boxes relative to a corner, which is a block of the world. */
    void add(List<MoverBoxes.Box> boxes, int cornerX, int cornerY, int cornerZ) {
        frames.addLast(new Frame(boxes, cornerX, cornerY, cornerZ));
        if (frames.size() > FRAMES) {
            frames.removeFirst();
        }
        this.cornerX = cornerX;
        this.cornerY = cornerY;
        this.cornerZ = cornerZ;
        byCell.clear();
        Set<Place> placed = new HashSet<>();
        for (Frame frame : frames) {
            int x = frame.cornerX - cornerX;
            int y = frame.cornerY - cornerY;
            int z = frame.cornerZ - cornerZ;
            for (MoverBoxes.Box box : frame.boxes) {
                if (placed.add(Place.of(box, frame.cornerX, frame.cornerY, frame.cornerZ))) {
                    place(x == 0 && y == 0 && z == 0 ? box
                        : new MoverBoxes.Box(box.minX() + x, box.minY() + y, box.minZ() + z, box.maxX() + x, box.maxY() + y, box.maxZ() + z));
                    FrameWork.count(FrameWork.Kind.MOVER_BOXES_PLACED, 1);
                }
            }
        }
    }

    void clear() {
        frames.clear();
        byCell.clear();
    }

    private void place(MoverBoxes.Box box) {
        int lastX = cell(box.maxX());
        int lastY = cell(box.maxY());
        int lastZ = cell(box.maxZ());
        for (int y = cell(box.minY()); y <= lastY; y++) {
            for (int z = cell(box.minZ()); z <= lastZ; z++) {
                for (int x = cell(box.minX()); x <= lastX; x++) {
                    byCell.computeIfAbsent(key(x, y, z), cell -> new ArrayList<>()).add(box);
                }
            }
        }
    }

    /** What a lamp at a place in the world has of mobs around it; {@code around} is how far past its box a mob counts. */
    MoverDirections.Seen seenFrom(double x, double y, double z, float around) {
        float lampX = (float) (x - cornerX);
        float lampY = (float) (y - cornerY);
        float lampZ = (float) (z - cornerZ);
        near.clear();
        if (!byCell.isEmpty()) {
            for (int cellY = cell(lampY - NEAR); cellY <= cell(lampY + NEAR); cellY++) {
                for (int cellZ = cell(lampZ - NEAR); cellZ <= cell(lampZ + NEAR); cellZ++) {
                    for (int cellX = cell(lampX - NEAR); cellX <= cell(lampX + NEAR); cellX++) {
                        near.addAll(byCell.getOrDefault(key(cellX, cellY, cellZ), List.of()));
                    }
                }
            }
        }
        return near.isEmpty() ? MoverDirections.NOTHING : MoverDirections.seenFrom(near, lampX, lampY, lampZ, around, MoverBoxes.LAMP_REACH);
    }

    private static int cell(float position) {
        return (int) Math.floor(position / CELL);
    }

    private static long key(int x, int y, int z) {
        return (x & 0x1FFFFFL) | (z & 0x1FFFFFL) << 21 | (y & 0x1FFFFFL) << 42;
    }
}
