package com.thenathe.lightwork.farterrain.seed;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * The roads and village streets planned on one cell of land, before any chunk there exists: what
 * predicted land draws them from (docs/FAR-TERRAIN.md, "Roads and village paths"). Plain data, as
 * Milestones tells it ({@code RoadPlans.within}), cut down to the cell so that a long road costs
 * each cell only its own stretch.
 *
 * <p>A cell is {@link #CELL} blocks square, the ground of one tile of the coarsest level roads are
 * drawn at ({@link #MAX_LEVEL}), so every tile that shows roads lies in exactly one cell. Its
 * roads reach {@link #MARGIN} blocks past its edges, for the banks of a road that runs just outside.
 *
 * @param runs    the stretches of road in or beside the cell, in the order they take precedence
 * @param streets the village streets in the cell
 */
public record CellRoads(List<Run> runs, List<Streets> streets) {
    public static final int CELL = 256;
    public static final int MARGIN = 8;
    /**
     * The coarsest level roads are drawn at: voxels of 8 blocks, of which a road three blocks wide
     * is still more than a third. Coarser than that a voxel would make the road many times its width.
     */
    public static final int MAX_LEVEL = 3;
    /** Positions along a road are in this many parts of a block. */
    public static final int UNITS = 8;
    public static final byte GROUND = 0;
    public static final byte BRIDGE = 1;
    public static final byte TUNNEL = 2;
    public static final CellRoads NOTHING = new CellRoads(List.of(), List.of());

    public CellRoads {
        runs = List.copyOf(runs);
        streets = List.copyOf(streets);
    }

    /**
     * A stretch of a planned road: its middle line, a station about every block.
     *
     * @param width         of the part people walk on, in blocks
     * @param first         which station of the whole road this stretch starts at
     * @param roadLength    how many stations the whole road has
     * @param xs            of each station, in {@link #UNITS}ths of a block
     * @param feet          the height someone walking there stands at, in half blocks; odd on a slab
     * @param kinds         {@link #GROUND}, {@link #BRIDGE} or {@link #TUNNEL} at each station
     * @param pavingAtStart the block id of the village street the road's first station lies on, or empty
     * @param shore         where the bridge this stretch starts in the middle of begins, or null if it doesn't
     */
    public record Run(int width, int first, int roadLength, int[] xs, int[] zs, int[] feet, byte[] kinds, String pavingAtStart, String pavingAtEnd,
                      @Nullable BlockPos shore) {
        public Run(int width, int first, int roadLength, int[] xs, int[] zs, int[] feet, byte[] kinds, String pavingAtStart, String pavingAtEnd) {
            this(width, first, roadLength, xs, zs, feet, kinds, pavingAtStart, pavingAtEnd, null);
        }

        public int length() {
            return xs.length;
        }

        public double x(int station) {
            return xs[station] / (double) UNITS;
        }

        public double z(int station) {
            return zs[station] / (double) UNITS;
        }

        /** The y of the topmost full block of the road at a station. */
        public int floor(int station) {
            return Math.floorDiv(feet[station], 2) - 1;
        }

        public boolean isSlab(int station) {
            return (feet[station] & 1) != 0;
        }

        /** The block someone at a station stands in. */
        public BlockPos walker(int station) {
            return BlockPos.containing(x(station), Math.floorDiv(feet[station] + 1, 2), z(station));
        }

        /** The station of this stretch that the bridge a station is on begins at, 0 if it begins before the stretch. */
        public int bridgeStart(int station) {
            int start = station;
            while (start > 0 && kinds[start - 1] == BRIDGE) {
                start--;
            }
            return start;
        }

        /** Where the bridge a station is on begins. Milestones builds all of it from the wood of the biome there. */
        public BlockPos bridgeShore(int station) {
            int start = bridgeStart(station);
            return start == 0 && shore != null ? shore : walker(start);
        }

        /** How far along the road a station is from the end that lies on a village's street; a large number if neither does. */
        public int blocksToStreet(int station) {
            int whole = first + station;
            int toStart = pavingAtStart.isEmpty() ? Integer.MAX_VALUE : whole;
            int toEnd = pavingAtEnd.isEmpty() ? Integer.MAX_VALUE : roadLength - 1 - whole;
            return Math.min(toStart, toEnd);
        }

        /** The paving of the street the nearer end lies on. */
        public String streetPaving(int station, int blend) {
            return first + station < blend && !pavingAtStart.isEmpty() ? pavingAtStart : pavingAtEnd;
        }
    }

    /**
     * A village's streets within the cell.
     *
     * @param boxes  four numbers a box (min x, min z, max x, max z, all inclusive), which together cover exactly the
     *               streets' columns
     * @param paving the id of the block most of it is paved with, or empty if that isn't known
     */
    public record Streets(int[] boxes, String paving) {
    }

    public boolean isEmpty() {
        return runs.isEmpty() && streets.isEmpty();
    }

    public static long key(int cellX, int cellZ) {
        return (long) cellX << 32 | cellZ & 0xFFFFFFFFL;
    }

    public static int cellX(long key) {
        return (int) (key >> 32);
    }

    public static int cellZ(long key) {
        return (int) key;
    }

    public static int cellOf(int block) {
        return Math.floorDiv(block, CELL);
    }

    /**
     * What of whole roads and whole villages' streets a cell keeps: each road's stations within
     * {@link #MARGIN} blocks and half its width of the cell, with one more at either side so the
     * line goes on to the edge, and each street box's part inside the cell.
     */
    public static CellRoads clip(int cellX, int cellZ, List<Run> roads, List<Streets> streets) {
        int minX = cellX * CELL;
        int minZ = cellZ * CELL;
        int maxX = minX + CELL - 1;
        int maxZ = minZ + CELL - 1;
        List<Run> runs = new ArrayList<>();
        for (Run road : roads) {
            int reach = (MARGIN + road.width() / 2 + 2) * UNITS;
            int lowX = minX * UNITS - reach;
            int highX = (maxX + 1) * UNITS + reach;
            int lowZ = minZ * UNITS - reach;
            int highZ = (maxZ + 1) * UNITS + reach;
            int from = -1;
            for (int station = 0; station <= road.length(); station++) {
                boolean near = station < road.length() && road.xs()[station] >= lowX && road.xs()[station] <= highX
                    && road.zs()[station] >= lowZ && road.zs()[station] <= highZ;
                if (near && from < 0) {
                    from = station;
                } else if (!near && from >= 0) {
                    runs.add(stretch(road, Math.max(0, from - 1), Math.min(road.length(), station + 1)));
                    from = -1;
                }
            }
        }
        List<Streets> inside = new ArrayList<>();
        for (Streets village : streets) {
            int[] boxes = village.boxes();
            int[] kept = new int[boxes.length];
            int count = 0;
            for (int box = 0; box + 3 < boxes.length; box += 4) {
                int x0 = Math.max(boxes[box], minX);
                int z0 = Math.max(boxes[box + 1], minZ);
                int x1 = Math.min(boxes[box + 2], maxX);
                int z1 = Math.min(boxes[box + 3], maxZ);
                if (x0 <= x1 && z0 <= z1) {
                    kept[count++] = x0;
                    kept[count++] = z0;
                    kept[count++] = x1;
                    kept[count++] = z1;
                }
            }
            if (count > 0) {
                inside.add(new Streets(Arrays.copyOf(kept, count), village.paving()));
            }
        }
        return runs.isEmpty() && inside.isEmpty() ? NOTHING : new CellRoads(runs, inside);
    }

    private static Run stretch(Run road, int from, int to) {
        if (from == 0 && to == road.length()) {
            return road;
        }
        return new Run(road.width(), road.first() + from, road.roadLength(), Arrays.copyOfRange(road.xs(), from, to),
            Arrays.copyOfRange(road.zs(), from, to), Arrays.copyOfRange(road.feet(), from, to),
            Arrays.copyOfRange(road.kinds(), from, to), road.pavingAtStart(), road.pavingAtEnd(),
            road.kinds()[from] == BRIDGE ? road.bridgeShore(from) : null);
    }

    /**
     * A number for what is drawn from this cell, 0 for nothing: another one when a road or a street
     * here changed since (other settings of Milestones, its plans made anew). It doesn't depend on
     * the order the roads are told in.
     */
    public long shape() {
        long sum = 0L;
        for (Run run : runs) {
            long hash = mixed(run.width() * 31L + run.first(), run.roadLength());
            hash = mixed(hash, Arrays.hashCode(run.xs()));
            hash = mixed(hash, Arrays.hashCode(run.zs()));
            hash = mixed(hash, Arrays.hashCode(run.feet()));
            hash = mixed(hash, Arrays.hashCode(run.kinds()));
            hash = mixed(hash, run.pavingAtStart().hashCode() * 31L + run.pavingAtEnd().hashCode());
            hash = mixed(hash, run.shore() == null ? 0L : run.shore().asLong());
            sum += hash;
        }
        for (Streets village : streets) {
            int[] boxes = village.boxes();
            for (int box = 0; box + 3 < boxes.length; box += 4) {
                long hash = mixed(village.paving().hashCode(), (long) boxes[box] << 32 | boxes[box + 1] & 0xFFFFFFFFL);
                sum += mixed(hash, (long) boxes[box + 2] << 32 | boxes[box + 3] & 0xFFFFFFFFL);
            }
        }
        return isEmpty() ? 0L : sum == 0L ? 1L : sum;
    }

    private static long mixed(long hash, long more) {
        return HashCommon.mix(hash * 0x9E3779B97F4A7C15L + more);
    }

    /** How many stations the cell holds, for the cache's size and the readings. */
    public int stations() {
        int stations = 0;
        for (Run run : runs) {
            stations += run.length();
        }
        return stations;
    }
}
