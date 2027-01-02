package com.thenathe.lightwork.lighting.storage;

import com.thenathe.lightwork.lighting.BlockLightType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The subtle lights of one section as they were when it was meshed. Nothing in here changes, so that any thread can read it. */
public final class SubtleLights {
    public static final SubtleLights NONE = new SubtleLights(new short[0], new BlockLightType.Subtle.Info[0]);

    private final short[] places;
    private final BlockLightType.Subtle.Info[] infos;

    private SubtleLights(short[] places, BlockLightType.Subtle.Info[] infos) {
        this.places = places;
        this.infos = infos;
    }

    /** Collects those of one section, by their place in it. */
    public static final class Builder {
        private short[] places = new short[16];
        private final List<BlockLightType.Subtle.Info> infos = new ArrayList<>();

        public void add(int x, int y, int z, BlockLightType.Subtle.Info info) {
            if (infos.size() == places.length) {
                places = Arrays.copyOf(places, places.length * 2);
            }

            places[infos.size()] = (short) (x << 8 | y << 4 | z);
            infos.add(info);
        }

        public SubtleLights build() {
            return infos.isEmpty() ? NONE : new SubtleLights(Arrays.copyOf(places, infos.size()), infos.toArray(BlockLightType.Subtle.Info[]::new));
        }
    }

    public boolean isEmpty() {
        return infos.length == 0;
    }

    public int size() {
        return infos.length;
    }

    public int x(int index) {
        return places[index] >> 8;
    }

    public int y(int index) {
        return places[index] >> 4 & 15;
    }

    public int z(int index) {
        return places[index] & 15;
    }

    public BlockLightType.Subtle.Info info(int index) {
        return infos[index];
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SubtleLights lights && Arrays.equals(places, lights.places) && Arrays.equals(infos, lights.infos);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(places) + Arrays.hashCode(infos);
    }
}
