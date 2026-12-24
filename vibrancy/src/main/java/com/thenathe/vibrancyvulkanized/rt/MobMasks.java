package com.thenathe.vibrancyvulkanized.rt;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps mobs out of the light they carry themselves. A mob that lamps can reach has all bits of a mask that rays are compared
 * with, except for those of the lights it is hidden from. There are six to give, and lights share one as long as none of them
 * gets to a mob that another leaves out. All other lights have the one of every such mob. The sun has the last one and hides
 * nobody.
 */
final class MobMasks {
    static final int EVERYONE = AccelerationStructures.MASK_ENTITIES;
    private static final int SUN = AccelerationStructures.MASK_SUN_ENTITIES;
    private static final int LIGHTS = 0xFF & ~SUN;

    /** What a light leaves out and what it gets to, both by the numbers of entities. */
    private record Hiding(IntSet hidden, IntSet reached) {
        /** Whether one of the two would miss somebody who should block it. */
        boolean isInTheWayOf(Hiding other) {
            return misses(other) || other.misses(this);
        }

        private boolean misses(Hiding other) {
            return reached.intStream().anyMatch(entity -> other.hidden.contains(entity) && !hidden.contains(entity));
        }
    }

    private static final class Bit {
        final int bit;
        final List<Hiding> lights = new ArrayList<>();

        Bit(int bit) {
            this.bit = bit;
        }

        boolean hides(int entityId) {
            return lights.stream().anyMatch(light -> light.hidden.contains(entityId));
        }
    }

    private final List<Bit> bits = new ArrayList<>();
    private final Reference2IntOpenHashMap<Object> bitsOfLights = new Reference2IntOpenHashMap<>();

    MobMasks() {
        for (int bit = 1; bit <= LIGHTS; bit <<= 1) {
            if ((bit & LIGHTS & ~EVERYONE) != 0) {
                bits.add(new Bit(bit));
            }
        }
        bitsOfLights.defaultReturnValue(EVERYONE);
    }

    void clear() {
        bits.forEach(bit -> bit.lights.clear());
        bitsOfLights.clear();
    }

    /** Gives a bit to a light that leaves out {@code hidden}, as long as there is one. {@code reached} is every mob it gets to. */
    void hide(Object light, IntSet hidden, IntSet reached) {
        if (hidden.isEmpty()) {
            return;
        }
        Hiding hiding = new Hiding(new IntOpenHashSet(hidden), reached);
        for (Bit bit : bits) {
            if (bit.lights.stream().noneMatch(hiding::isInTheWayOf)) {
                bit.lights.add(hiding);
                bitsOfLights.put(light, bit.bit);
                return;
            }
        }
    }

    /** Whether rays of a light that leaves out {@code hidden} can do so. */
    boolean canHide(Object light, IntSet hidden) {
        return hidden.isEmpty() || bitsOfLights.containsKey(light);
    }

    int ofLight(Object light) {
        return bitsOfLights.getInt(light);
    }

    /** {@code reaching} is which of {@link #EVERYONE} and the sun get to it. */
    int ofMob(int entityId, int reaching) {
        int mask = reaching & SUN;
        if ((reaching & EVERYONE) == 0) {
            return mask;
        }
        mask |= LIGHTS;
        for (Bit bit : bits) {
            if (bit.hides(entityId)) {
                mask &= ~bit.bit;
            }
        }
        return mask;
    }
}
