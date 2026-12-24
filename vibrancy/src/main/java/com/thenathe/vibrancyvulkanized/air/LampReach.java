package com.thenathe.vibrancyvulkanized.air;

import net.minecraft.util.Mth;

/** The blocks that the light of a lamp could get to, whichever way it goes, at the time this was made. */
public final class LampReach {
    private final AirMap map;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int size;
    private final OpenRows rows;

    LampReach(AirMap map, double x, double y, double z, double radius) {
        this.map = map;
        minX = Mth.floor(x - radius);
        minY = Mth.floor(y - radius);
        minZ = Mth.floor(z - radius);
        size = Math.max(Mth.floor(x + radius) - minX, Math.max(Mth.floor(y + radius) - minY, Mth.floor(z + radius) - minZ)) + 1;

        if (size > Long.SIZE) {
            throw new IllegalArgumentException("Too far: " + radius);
        }

        rows = new OpenRows(size, size);

        for (int sectionY = minY >> 4; sectionY <= minY + size - 1 >> 4; sectionY++) {
            for (int sectionZ = minZ >> 4; sectionZ <= minZ + size - 1 >> 4; sectionZ++) {
                for (int sectionX = minX >> 4; sectionX <= minX + size - 1 >> 4; sectionX++) {
                    AirMap.Section section = map.find(sectionX, sectionY, sectionZ);
                    open(section == null ? SectionAir.OPEN : section.air, sectionX * 16 - minX, sectionY * 16 - minY, sectionZ * 16 - minZ);
                }
            }
        }

        for (int row = 0; row < rows.open.length; row++) {
            double distanceY = distance(y - minY, row / size);
            double distanceZ = distance(z - minZ, row % size);
            double left = radius * radius - distanceY * distanceY - distanceZ * distanceZ;

            if (left < 0.0) {
                rows.open[row] = 0L;
            } else {
                double half = Math.sqrt(left);
                rows.open[row] &= bits(Mth.floor(x - half) - minX, Mth.floor(x + half) - minX);
            }
        }
    }

    /** From a point to the closest part of a block. */
    private static double distance(double point, int block) {
        return Math.max(0.0, Math.max(block - point, point - block - 1.0));
    }

    /** Those from {@code first} to {@code last}, as far as there are any. */
    private static long bits(int first, int last) {
        int from = Math.max(first, 0);
        int to = Math.min(last, Long.SIZE - 1);
        return from > to ? 0L : -1L << from & -1L >>> Long.SIZE - 1 - to;
    }

    private static long moved(long bits, int by) {
        if (by <= -Long.SIZE || by >= Long.SIZE) {
            return 0L;
        }

        return by < 0 ? bits >>> -by : bits << by;
    }

    private void open(SectionAir air, int startX, int startY, int startZ) {
        for (int y = Math.max(0, -startY); y < SectionAir.SIZE && startY + y < size; y++) {
            for (int z = Math.max(0, -startZ); z < SectionAir.SIZE && startZ + z < size; z++) {
                rows.open[(startY + y) * size + startZ + z] |= moved(air.row(y, z), startX);
            }
        }
    }

    void from(AirSpot spot) {
        if (spot.x >= minX && spot.x < minX + size) {
            rows.reachFrom(spot.x - minX, spot.y - minY, spot.z - minZ);
        }
    }

    boolean isReached(int x, int y, int z) {
        return (rowAt(y, z) & bits(x - minX, x - minX)) != 0L;
    }

    private long rowAt(int y, int z) {
        int rowY = y - minY;
        int rowZ = z - minZ;
        return rowY < 0 || rowZ < 0 || rowY >= size || rowZ >= size ? 0L : rows.reached[rowY * size + rowZ];
    }

    /**
     * Whether light gets into a section or up to one of its faces. What is lit is the solid block beside the air, which can
     * be in another section than the air is.
     */
    public boolean touches(int sectionX, int sectionY, int sectionZ) {
        long columns = bits(sectionX * 16 - 1 - minX, sectionX * 16 + 16 - minX);

        for (int y = sectionY * 16 - 1; y <= sectionY * 16 + 16; y++) {
            for (int z = sectionZ * 16 - 1; z <= sectionZ * 16 + 16; z++) {
                if ((rowAt(y, z) & columns) != 0L) {
                    return true;
                }
            }
        }

        return false;
    }

    /** Whether light gets to a face in a section that colours it. */
    public boolean touchesTint(int sectionX, int sectionY, int sectionZ) {
        AirMap.Section section = map.find(sectionX, sectionY, sectionZ);

        if (section == null || section.tinted == null) {
            return touches(sectionX, sectionY, sectionZ);
        }

        for (int row = 0; row < SectionAir.SIZE * SectionAir.SIZE; row++) {
            long tinted = section.tinted[row / 4] >>> row % 4 * SectionAir.SIZE & 0xFFFFL;

            if (tinted == 0L) {
                continue;
            }

            int y = sectionY * 16 + row / SectionAir.SIZE;
            int z = sectionZ * 16 + row % SectionAir.SIZE;
            long here = rowAt(y, z);
            long beside = here | here << 1 | here >>> 1 | rowAt(y - 1, z) | rowAt(y + 1, z) | rowAt(y, z - 1) | rowAt(y, z + 1);

            if ((beside & moved(tinted, sectionX * 16 - minX)) != 0L) {
                return true;
            }
        }

        return false;
    }
}
