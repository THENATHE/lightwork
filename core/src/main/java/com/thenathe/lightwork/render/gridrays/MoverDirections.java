package com.thenathe.lightwork.render.gridrays;

import java.util.List;

/**
 * Which ways from a lamp a mob is, and how far the nearest one: what a ray from a surface to the lamp goes by to know
 * that it can't pass a mob, without reading anything of the mobs. Then it neither looks at their boxes nor is it sent
 * again for one.
 *
 * <p>The directions are 64 bits: 32 parts of the circle around the lamp as seen from above, once for what is level
 * with the lamp or below it and once for what is higher. Most of what a lamp lights lies about level with it, so the
 * way around tells more than the way up. {@code lightwork_grid_lamp_faces_movers} in grid_rays.glsl finds a direction's
 * bit the same way as {@link #placeOf}.
 *
 * <p>A box counts as the ball around it, which marks a little too much and never too little.
 */
public final class MoverDirections {
    public static final int AROUND_THE_CIRCLE = 32;
    /** The sine of how far above level the higher half starts. */
    public static final float HIGHER_FROM = 0.17f;
    /** What is known of a lamp with no mob near: a ray from anywhere is free. */
    public static final Seen NOTHING = new Seen(0L, 0.0f);
    /** For a lamp nothing is known of. */
    public static final Seen EVERYWHERE = new Seen(-1L, 0.0f);

    /** More than rounding can put a direction in the part beside its own, in radians. */
    private static final double SLACK = 0.01;
    private static final double HIGHER_FROM_ANGLE = Math.asin(HIGHER_FROM);

    /**
     * @param directions a bit for each part of the directions that a mob is in
     * @param nearest    no mob is nearer to the lamp than this, in blocks
     */
    public record Seen(long directions, float nearest) {
    }

    private MoverDirections() {
    }

    /** The bit of the direction from the lamp, as the shader finds it. */
    public static int placeOf(float x, float y, float z) {
        int part = Math.min((int) (turnOf(x, z) * (AROUND_THE_CIRCLE / 4)), AROUND_THE_CIRCLE - 1);
        boolean isHigher = y > HIGHER_FROM * Math.sqrt(x * x + y * y + z * z);
        return part + (isHigher ? AROUND_THE_CIRCLE : 0);
    }

    /** How far around the circle a level direction is, from 0 to 4: it rises with the angle and needs no arc tangent. */
    private static float turnOf(float x, float z) {
        float across = x / Math.max(Math.abs(x) + Math.abs(z), 1.0e-6f);
        return z >= 0.0f ? 1.0f - across : 3.0f + across;
    }

    /**
     * For a lamp at a place, relative to the same corner as the boxes. {@code around} is how far past its box a mob
     * still counts, and a box further from the lamp than {@code reach} is left out.
     */
    public static Seen seenFrom(List<MoverBoxes.Box> boxes, float lampX, float lampY, float lampZ, float around, float reach) {
        long seen = 0L;
        double nearest = Double.MAX_VALUE;
        for (MoverBoxes.Box box : boxes) {
            float x = (box.minX() + box.maxX()) * 0.5f - lampX;
            float y = (box.minY() + box.maxY()) * 0.5f - lampY;
            float z = (box.minZ() + box.maxZ()) * 0.5f - lampZ;
            // the box grows by that much to every side, corners included
            float halfX = (box.maxX() - box.minX()) * 0.5f + around;
            float halfY = (box.maxY() - box.minY()) * 0.5f + around;
            float halfZ = (box.maxZ() - box.minZ()) * 0.5f + around;
            double radius = Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ);
            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance - radius > reach) {
                continue;
            }
            if (distance <= radius) {
                return EVERYWHERE;
            }
            nearest = Math.min(nearest, distance - radius);
            double wide = Math.asin(radius / distance) + SLACK;
            double height = Math.asin(y / distance);
            long parts = partsAround(x, z, Math.sqrt(halfX * halfX + halfZ * halfZ));
            if (height - wide < HIGHER_FROM_ANGLE) {
                seen |= parts;
            }
            if (height + wide > HIGHER_FROM_ANGLE) {
                seen |= parts << AROUND_THE_CIRCLE;
            }
        }
        return seen == 0L ? NOTHING : new Seen(seen, (float) nearest);
    }

    /** The parts of the circle that a ball of a radius around a level place is in, as the low 32 bits. */
    private static long partsAround(float x, float z, double radius) {
        double distance = Math.sqrt(x * x + z * z);
        long all = (1L << AROUND_THE_CIRCLE) - 1;
        if (distance <= radius) {
            return all;
        }
        double wide = Math.asin(radius / distance) + SLACK;
        if (wide >= Math.PI * 0.9) {
            return all;
        }
        double middle = Math.atan2(z, x);
        int first = partOf(middle - wide);
        int last = partOf(middle + wide);
        long parts = 0L;
        for (int part = first; ; part = (part + 1) % AROUND_THE_CIRCLE) {
            parts |= 1L << part;
            if (part == last) {
                return parts;
            }
        }
    }

    private static int partOf(double angle) {
        return Math.min((int) (turnOf((float) Math.cos(angle), (float) Math.sin(angle)) * (AROUND_THE_CIRCLE / 4)), AROUND_THE_CIRCLE - 1);
    }
}
