package com.thenathe.vibrancyvulkanized.air;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/** A few sections of rock with holes in it, and the map of their air. */
final class TestAir {
    private static final long[] NO_TINT = new long[64];

    final AirMap map = new AirMap();
    private final Set<Long> open = new HashSet<>();
    private final Set<Long> tinted = new HashSet<>();
    private final int sections;

    /** {@code sections} along each axis, from the origin on. */
    TestAir(int sections) {
        this.sections = sections;
    }

    TestAir dig(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ).forEach(pos -> open.add(pos.asLong()));
        return this;
    }

    TestAir fill(int x, int y, int z) {
        open.remove(BlockPos.asLong(x, y, z));
        return this;
    }

    TestAir tint(int x, int y, int z) {
        tinted.add(BlockPos.asLong(x, y, z));
        return this;
    }

    boolean isOpen(int x, int y, int z) {
        return open.contains(BlockPos.asLong(x, y, z));
    }

    boolean isInside(int x, int y, int z) {
        int size = sections * 16;
        return x >= 0 && y >= 0 && z >= 0 && x < size && y < size && z < size;
    }

    TestAir load() {
        BlockPos.betweenClosed(0, 0, 0, sections - 1, sections - 1, sections - 1).forEach(pos -> {
            map.add(pos.getX(), pos.getY(), pos.getZ());
            build(pos.getX(), pos.getY(), pos.getZ());
        });
        return this;
    }

    /** As a mesh that was built with the blocks there are now. */
    void build(int sectionX, int sectionY, int sectionZ) {
        long[] tint = NO_TINT.clone();
        SectionAir air = SectionAir.of((x, y, z) -> !isOpen(sectionX * 16 + x, sectionY * 16 + y, sectionZ * 16 + z));

        for (long pos : tinted) {
            if (SectionPos.asLong(BlockPos.of(pos)) == SectionPos.asLong(sectionX, sectionY, sectionZ)) {
                int row = (BlockPos.getY(pos) & 15) * 16 + (BlockPos.getZ(pos) & 15);
                tint[row / 4] |= 1L << row % 4 * 16 + (BlockPos.getX(pos) & 15);
            }
        }

        map.set(sectionX, sectionY, sectionZ, air, tint);
    }

    void buildAt(int x, int y, int z) {
        build(x >> 4, y >> 4, z >> 4);
    }

    /** One frame, with the camera in the middle of a block. */
    void look(int x, int y, int z) {
        map.update(x + 0.4, y + 0.4, z + 0.4, x + 0.6, y + 0.6, z + 0.6, Long.MAX_VALUE / 4);
    }

    /** Frames until nothing is left to find out. */
    void settle(int x, int y, int z) {
        long end = System.nanoTime() + 20 * AirMap.REST_NANOS;

        do {
            look(x, y, z);

            if (System.nanoTime() > end) {
                throw new AssertionError("Never done");
            }

            Thread.onSpinWait();
        } while (!map.isSettled());
    }

    static LampAir lamp(int x, int y, int z) {
        return new LampAir(x, y, z, x + 0.5, y + 0.5, z + 0.5);
    }

    boolean isLampSeen(int x, int y, int z) {
        return lamp(x, y, z).isConnected(map);
    }
}
