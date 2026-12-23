package com.thenathe.vibrancyvulkanized.rt;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

/**
 * Keeps mobs out of the light they carry themselves. A mob that lamps can reach has all bits of a mask that rays are compared
 * with, except for those of the lights it is hidden from. There are six to give, all other lights share the one of every such
 * mob. The sun has the last one and hides nobody.
 */
final class MobMasks {
    static final int EVERYONE = AccelerationStructures.MASK_ENTITIES;
    private static final int SUN = AccelerationStructures.MASK_SUN_ENTITIES;
    private static final int LIGHTS = 0xFF & ~SUN;

    /** By what a light leaves out, which several can have in common. */
    private final Object2IntOpenHashMap<IntSet> bits = new Object2IntOpenHashMap<>();
    private int used = EVERYONE;

    void clear() {
        bits.clear();
        used = EVERYONE;
    }

    /** Gives a bit to the light that leaves out some entities, as long as there are any. */
    void hide(IntSet entities) {
        if (!entities.isEmpty() && !bits.containsKey(entities) && used != LIGHTS) {
            int bit = Integer.lowestOneBit(LIGHTS & ~used);
            bits.put(new IntOpenHashSet(entities), bit);
            used |= bit;
        }
    }

    /** Whether rays of a light that leaves out {@code entities} can do so. */
    boolean canHide(IntSet entities) {
        return entities.isEmpty() || bits.containsKey(entities);
    }

    int ofLight(IntSet hiddenEntities) {
        return bits.getOrDefault(hiddenEntities, EVERYONE);
    }

    /** {@code reaching} is which of {@link #EVERYONE} and the sun get to it. */
    int ofMob(int entityId, int reaching) {
        int mask = reaching & SUN;
        if ((reaching & EVERYONE) == 0) {
            return mask;
        }
        mask |= LIGHTS;
        for (var entry : bits.object2IntEntrySet()) {
            if (entry.getKey().contains(entityId)) {
                mask &= ~entry.getIntValue();
            }
        }
        return mask;
    }
}
