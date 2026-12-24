package com.thenathe.vibrancyvulkanized.air;

import org.jspecify.annotations.Nullable;

/** A block and the pocket of air it is in, which is only looked for again once its section changed. */
final class AirSpot {
    final int x;
    final int y;
    final int z;
    AirMap.@Nullable Section section;
    int pocket;
    private @Nullable SectionAir air;

    AirSpot(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Returns false if it is outside of all sections there are. */
    boolean look(AirMap map) {
        if (section == null || section.isGone) {
            section = map.find(x >> 4, y >> 4, z >> 4);
            air = null;
        }

        if (section == null) {
            return false;
        }

        if (air != section.air) {
            air = section.air;
            pocket = air.pocketAt(x & 15, y & 15, z & 15);
        }

        return true;
    }
}
