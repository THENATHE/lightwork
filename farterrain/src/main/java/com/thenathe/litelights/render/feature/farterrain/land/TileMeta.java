package com.thenathe.litelights.render.feature.farterrain.land;

/**
 * What is known about a stored tile without decoding it: the rows its land spans (for culling),
 * its edge columns' tops (for the neighbours' border faces) and a revision that grows with every
 * write, so a mesh can tell it is out of date.
 *
 * @param lowestRow  the lowest voxel row holding anything but air, or 0 for a tile of air only
 * @param highestRow the highest, or -1 for a tile of air only
 */
public record TileMeta(int lowestRow, int highestRow, EdgeTops edges, long revision) {
    public boolean empty() {
        return highestRow < lowestRow;
    }

    /** Which of a level-0 tile's four chunks have been seen, a bit each (x in bit 0 of its number, z in bit 1): each has columns along two of the tile's edges. */
    int chunksKnown() {
        int known = 0;
        for (int chunk = 0; chunk < 4; chunk++) {
            int edge = chunk >> 1 == 0 ? EdgeTops.NORTH : EdgeTops.SOUTH;
            if (edges.top(edge, (chunk & 1) * 16 + 8) != TileVoxels.UNKNOWN_TOP) {
                known |= 1 << chunk;
            }
        }
        return known;
    }

    public static TileMeta of(TileVoxels tile, BlockKinds blockKinds, long revision) {
        int lowest = Integer.MAX_VALUE;
        int highest = -1;
        for (int y = 0; y < tile.height; y++) {
            int lastState = -1;
            for (int column = 0; column < TileVoxels.COLUMNS; column++) {
                int state = tile.states[column + y * TileVoxels.COLUMNS];
                if (state == lastState) {
                    continue;
                }
                lastState = state;
                if (blockKinds.kind(state) != BlockKinds.AIR) {
                    lowest = Math.min(lowest, y);
                    highest = y;
                    break;
                }
            }
        }
        return new TileMeta(highest < 0 ? 0 : lowest, highest, tile.edgeTops(blockKinds), revision);
    }
}
