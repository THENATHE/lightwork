package com.thenathe.headroom.meshterrain;

import org.jspecify.annotations.Nullable;

/** The lists of {@link FaceGroups} for one of Sodium's regions, one for its solid and one for its cutout faces. Only used on the render thread. */
final class RegionGroups {
    /** Solid and cutout, which are the first two of Sodium's passes. */
    private static final int PASSES = 2;

    /**
     * Good for as long as Sodium's own draws are.
     *
     * @param version of {@link CountedBatch}
     * @param isPossible false if Sodium has to draw the region
     * @param list null if nothing is visible
     */
    record Groups(int version, boolean isPossible, GroupLists.@Nullable GroupList list) {
    }

    private final @Nullable Groups[] groups = new Groups[PASSES];

    @Nullable Groups get(int pass) {
        return groups[pass];
    }

    void set(int pass, @Nullable Groups newGroups) {
        Groups old = groups[pass];
        if (old != null && old.list() != null) {
            old.list().release();
        }
        groups[pass] = newGroups;
    }

    void clear() {
        for (int pass = 0; pass < PASSES; pass++) {
            set(pass, null);
        }
    }
}
