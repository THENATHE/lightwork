package com.thenathe.lightwork.farterrain.seed;

import org.jspecify.annotations.Nullable;

/** Where a sampler learns which roads and village streets are planned on a tile's ground. Any thread. */
@FunctionalInterface
public interface RoadLookup {
    /**
     * The roads of the cell a tile lies in, or null while they aren't known (not asked yet, not
     * answered yet, switched off, or nothing here plans roads): the tile is then made without
     * them, and made again once they are known and cross it.
     */
    @Nullable CellRoads roads(long tileKey);
}
