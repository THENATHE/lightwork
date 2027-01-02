package com.thenathe.litelights.render.feature.farterrain.land;

import java.util.Arrays;

/**
 * The open hollows along a tile's four edges: in each edge column, the air under the column's top
 * that isn't a closed cave (a lit cave, the shade under an overhang, an arch or a canopy) with the
 * light it holds. A tile knows only the tops of the columns across its edges ({@link EdgeTops}),
 * so it drew its side faces there only from the neighbour's top up: rock beside a hollow across the
 * edge had no face, and through the hollow one saw through the land. With these the rock's face
 * toward the hollow is drawn. A closed cave's dark air needs none: the tile holding it walls it off
 * at its own edge. The water of a sea or a lake is a hollow too, from the column's top down to its
 * bed, kept as the bed's row alone: its light follows from its depth.
 *
 * <p>Worked out from a tile as stored ({@link FarMesher#edgeHollows}), never stored itself. Each
 * column with a hollow holds its rows from its lowest hollow up to its highest only.
 */
public final class EdgeHollows {
    /** No hollows anywhere: a tile meshed as it was before these were known. */
    public static final EdgeHollows NONE = new EdgeHollows(new short[4 * TileVoxels.SIZE][], noWater());

    /** An edge column with no open water. */
    private static final short NO_WATER = Short.MAX_VALUE;
    private static final short FILLED = -2;

    /** Tells air and water open to view from a closed cave's, by column and row. */
    interface OpenToView {
        boolean open(int column, int y);
    }

    /**
     * Per edge column (edge * 32 + place along it): null with no hollow, else {@code [lowest
     * hollow row, then per row from there up: 0 where it isn't hollow, else the air's light + 1]}.
     */
    private final short[][] rows;
    /**
     * Per edge column, the row of the bed under its open water (-1 with none under it); {@link #FILLED}
     * less the row for water under ice or an iceberg, solid from that row down; {@link #NO_WATER} for no water.
     */
    private final short[] beds;

    private EdgeHollows(short[][] rows, short[] beds) {
        this.rows = rows;
        this.beds = beds;
    }

    private static short[] noWater() {
        short[] beds = new short[4 * TileVoxels.SIZE];
        Arrays.fill(beds, NO_WATER);
        return beds;
    }

    /**
     * The hollows along the tile's own edges ({@link EdgeTops} order), from its kinds, its columns'
     * tops, the ground under each (lower than the top under open water), the row each is filled up to
     * under water (-1 for none) and what is open to view.
     */
    static EdgeHollows of(TileVoxels tile, byte[] kinds, int[] tops, int[] grounds, int[] fills, OpenToView view) {
        short[][] rows = new short[4 * TileVoxels.SIZE][];
        short[] beds = noWater();
        boolean any = false;
        for (int edge = 0; edge < 4; edge++) {
            for (int along = 0; along < TileVoxels.SIZE; along++) {
                int x = edge == EdgeTops.WEST ? 0 : edge == EdgeTops.EAST ? TileVoxels.SIZE - 1 : along;
                int z = edge == EdgeTops.NORTH ? 0 : edge == EdgeTops.SOUTH ? TileVoxels.SIZE - 1 : along;
                int column = TileVoxels.column(x, z);
                int at = edge * TileVoxels.SIZE + along;
                rows[at] = hollowsOf(tile, kinds, grounds[column], view, column);
                if (grounds[column] < tops[column]) {
                    beds[at] = (short) grounds[column];
                } else if (fills[column] >= 0) {
                    beds[at] = (short) (FILLED - fills[column]);
                }
                any |= rows[at] != null || beds[at] != NO_WATER;
            }
        }
        return any ? new EdgeHollows(rows, beds) : NONE;
    }

    private static short[] hollowsOf(TileVoxels tile, byte[] kinds, int ground, OpenToView view, int column) {
        int top = Math.min(ground, tile.height);
        int lowest = -1;
        int highest = -1;
        for (int y = top - 1; y >= 0; y--) {
            if (open(kinds, view, column, y)) {
                highest = highest < 0 ? y : highest;
                lowest = y;
            }
        }
        if (lowest < 0) {
            return null;
        }
        short[] found = new short[highest - lowest + 2];
        found[0] = (short) lowest;
        for (int y = lowest; y <= highest; y++) {
            if (open(kinds, view, column, y)) {
                int index = column + y * TileVoxels.COLUMNS;
                // Water under rock is unlit; a coarse voxel of it holds its inset there.
                found[1 + y - lowest] = (short) (kinds[index] == BlockKinds.WATER ? 1 : (tile.light[index] & 0xFF) + 1);
            }
        }
        return found;
    }

    private static boolean open(byte[] kinds, OpenToView view, int column, int y) {
        return kinds[column + y * TileVoxels.COLUMNS] != BlockKinds.SOLID && view.open(column, y);
    }

    /**
     * What a tile sees across its edges: for each of its edges, the hollows of the neighbour's edge
     * facing it ({@code null} for a neighbour not known).
     */
    public static EdgeHollows across(EdgeHollows north, EdgeHollows south, EdgeHollows west, EdgeHollows east) {
        EdgeHollows across = new EdgeHollows(new short[4 * TileVoxels.SIZE][], noWater());
        across.copyEdge(north, EdgeTops.SOUTH, EdgeTops.NORTH);
        across.copyEdge(south, EdgeTops.NORTH, EdgeTops.SOUTH);
        across.copyEdge(west, EdgeTops.EAST, EdgeTops.WEST);
        across.copyEdge(east, EdgeTops.WEST, EdgeTops.EAST);
        return across;
    }

    private void copyEdge(EdgeHollows from, int fromEdge, int intoEdge) {
        if (from != null) {
            System.arraycopy(from.rows, fromEdge * TileVoxels.SIZE, rows, intoEdge * TileVoxels.SIZE, TileVoxels.SIZE);
            System.arraycopy(from.beds, fromEdge * TileVoxels.SIZE, beds, intoEdge * TileVoxels.SIZE, TileVoxels.SIZE);
        }
    }

    /** Whether the edge column's top is open water, or ice over it. */
    boolean water(int edge, int along) {
        int bed = beds[edge * TileVoxels.SIZE + along];
        return bed != NO_WATER && bed > FILLED;
    }

    /** Whether this row of an edge column, one under its top, is its open water. */
    boolean waterAt(int edge, int along, int row) {
        return water(edge, along) && row > beds[edge * TileVoxels.SIZE + along];
    }

    /**
     * The row the edge column's deep water has its floor at, where that is {@code deepest} or lower, or
     * the row it is filled up to under ice; else -1.
     */
    int deepFloor(int edge, int along, int deepest) {
        int bed = beds[edge * TileVoxels.SIZE + along];
        return bed <= FILLED ? FILLED - bed : bed <= deepest ? bed : -1;
    }

    /** The light of the hollow at this row of an edge column (0 to 255), or -1 where there is none. */
    public int light(int edge, int along, int row) {
        short[] column = rows[edge * TileVoxels.SIZE + along];
        if (column == null) {
            return -1;
        }
        int at = 1 + row - column[0];
        if (at < 1 || at >= column.length || column[at] == 0) {
            return -1;
        }
        return column[at] - 1;
    }

    /** Whether any edge has a hollow or open water. */
    public boolean any() {
        for (short[] column : rows) {
            if (column != null) {
                return true;
            }
        }
        for (short bed : beds) {
            if (bed != NO_WATER) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EdgeHollows hollows && Arrays.deepEquals(rows, hollows.rows) && Arrays.equals(beds, hollows.beds);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.deepHashCode(rows) + Arrays.hashCode(beds);
    }
}
