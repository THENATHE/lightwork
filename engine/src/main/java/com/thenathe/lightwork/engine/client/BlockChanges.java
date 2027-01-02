package com.thenathe.lightwork.engine.client;

import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;

/**
 * Tells whether blocks may have changed around a place in the client's world. Counts changes by chunk, with chunks far apart
 * sharing a count, so a change is never missed but may be reported where there was none. Render thread only.
 */
public final class BlockChanges {
    private static final int SIDE = 32;

    private static final int[] COUNTS = new int[SIDE * SIDE];
    private static int everywhere;

    private BlockChanges() {
    }

    public static void changed(int chunkX, int chunkZ) {
        COUNTS[index(chunkX, chunkZ)]++;
    }

    public static void changedEverywhere() {
        everywhere++;
    }

    /** Counts only ever grow, so the same number twice means that nothing changed in between. */
    public static long stamp(AABB box) {
        long stamp = everywhere;
        int lastX = SectionPos.blockToSectionCoord(box.maxX);
        int lastZ = SectionPos.blockToSectionCoord(box.maxZ);
        for (int x = SectionPos.blockToSectionCoord(box.minX); x <= lastX; x++) {
            for (int z = SectionPos.blockToSectionCoord(box.minZ); z <= lastZ; z++) {
                stamp += COUNTS[index(x, z)];
            }
        }
        return stamp;
    }

    private static int index(int chunkX, int chunkZ) {
        return (chunkX & SIDE - 1) * SIDE + (chunkZ & SIDE - 1);
    }
}
