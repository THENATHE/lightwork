package com.thenathe.vibrancyvulkanized.dynamic;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

/**
 * Whether a light that moves gets to things that are as bright all over, such as mobs and chests. Looked up once a tick for
 * each of them, and followed over a few ticks, so that nothing changes at once when it comes out from behind a corner.
 */
final class Sight {
    /** How much of the way there is done in a tick. */
    private static final float STEP = 0.25F;
    /** For how many ticks something is kept that nobody asked about. */
    private static final int KEPT = 5;

    private static final class Line {
        Vec3 place = Vec3.ZERO;
        float before;
        float now;
        int unused;

        Line(float now) {
            this.before = now;
            this.now = now;
        }
    }

    private final Long2ObjectOpenHashMap<Line> lines = new Long2ObjectOpenHashMap<>();

    /** From 0 to 1. {@code isClear} tells for a place whether nothing is in the way there. */
    float to(long key, Vec3 place, float partialTick, Predicate<Vec3> isClear) {
        Line line = lines.get(key);

        if (line == null) {
            line = new Line(isClear.test(place) ? 1.0F : 0.0F);
            lines.put(key, line);
        }

        line.place = place;
        line.unused = 0;
        return line.before + (line.now - line.before) * partialTick;
    }

    void tick(Predicate<Vec3> isClear) {
        lines.values().removeIf(line -> ++line.unused > KEPT);

        for (Line line : lines.values()) {
            line.before = line.now;
            float target = isClear.test(line.place) ? 1.0F : 0.0F;
            line.now += Math.clamp(target - line.now, -STEP, STEP);
        }
    }
}
