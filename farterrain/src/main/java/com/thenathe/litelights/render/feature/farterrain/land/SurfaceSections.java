package com.thenathe.litelights.render.feature.farterrain.land;

import java.util.Arrays;
import net.minecraft.core.BlockPos;

/**
 * The sections a chunk's surface runs through: more than one on a slope, at a shore or where a tree stands
 * beside a field. The near renderer builds each of them by itself, so the seam has to know of all.
 */
final class SurfaceSections {
    /** How far apart the line of sight is looked at, in blocks across the ground. */
    private static final double STEP = 4.0;

    private SurfaceSections() {
    }

    /** The top block of a block column (Heightmap.Types.WORLD_SURFACE), below the world's lowest for an empty one. */
    interface Heights {
        int at(int x, int z);
    }

    /** Of each section that holds the top block of any of the chunk's columns, the highest of them ({@link BlockPos#asLong}). */
    static long[] of(int minY, int originX, int originZ, Heights heights) {
        long[] tops = new long[0];
        for (int column = 0; column < 256; column++) {
            int x = originX + (column & 15);
            int z = originZ + (column >> 4);
            int y = Math.max(heights.at(x, z), minY);
            int place = 0;
            while (place < tops.length && BlockPos.getY(tops[place]) >> 4 != y >> 4) {
                place++;
            }
            if (place == tops.length) {
                tops = Arrays.copyOf(tops, place + 1);
                tops[place] = BlockPos.asLong(x, y, z);
            } else if (y > BlockPos.getY(tops[place])) {
                tops[place] = BlockPos.asLong(x, y, z);
            }
        }
        return tops;
    }

    /** Whether the straight line from the camera to just over the top block runs over the ground all the way. */
    static boolean inSight(double cameraX, double cameraY, double cameraZ, long top, Heights heights) {
        double dx = BlockPos.getX(top) + 0.5 - cameraX;
        double dy = BlockPos.getY(top) + 1.5 - cameraY;
        double dz = BlockPos.getZ(top) + 0.5 - cameraZ;
        int steps = (int) (Math.sqrt(dx * dx + dz * dz) / STEP);
        for (int step = 1; step < steps; step++) {
            double along = (double) step / steps;
            if (cameraY + dy * along < 1 + heights.at((int) Math.floor(cameraX + dx * along), (int) Math.floor(cameraZ + dz * along))) {
                return false;
            }
        }
        return true;
    }
}
