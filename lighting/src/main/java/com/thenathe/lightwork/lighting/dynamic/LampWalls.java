package com.thenathe.lightwork.lighting.dynamic;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * How far the light of something gets in 64 directions before a wall ends it, for lights that send no rays. Worked out
 * from the blocks around it and read by {@code moving_lamps.glsl}, which only takes light away from what lies behind
 * those walls. Nothing smaller than a block that fills its whole place counts, and a direction is as far as the furthest
 * way through it, so where this is wrong there is light and not a shadow.
 */
final class LampWalls {
    /** How many squares there are along each side of the unfolded octahedron, same as in the shader. */
    private static final int SIDE = 8;
    static final int DIRECTIONS = SIDE * SIDE;
    /** What one of the 255 steps of a distance is, same as in the shader. */
    private static final float STEPS_PER_BLOCK = 15.0F;
    private static final int OPEN = 255;
    /** How far behind a wall something has to be to lie in its shadow, and over how much further that comes. */
    private static final float SLACK = 0.5F;
    private static final float BLUR = 0.5F;
    /** How far in front of the wall it is stuck in a light starts, in blocks. */
    private static final double IN_FRONT = 0.01;

    private static final Vector3f[] CORNERS = new Vector3f[(SIDE + 1) * (SIDE + 1)];
    private static final Vector3f[] MIDDLES = new Vector3f[DIRECTIONS];

    static {
        for (int place = 0; place < CORNERS.length; place++) {
            CORNERS[place] = directionOf(place % (SIDE + 1), place / (SIDE + 1));
        }

        for (int place = 0; place < DIRECTIONS; place++) {
            MIDDLES[place] = directionOf(place % SIDE + 0.5F, place / SIDE + 0.5F);
        }
    }

    @FunctionalInterface
    interface Blocks {
        /** Whether a block fills its place and lets no light through. */
        boolean isWall(int x, int y, int z);
    }

    private LampWalls() {
    }

    /** {@code column} and {@code row} go from 0 to 8 across the unfolded octahedron, with up in its middle. */
    private static Vector3f directionOf(float column, float row) {
        float x = column / SIDE * 2.0F - 1.0F;
        float z = row / SIDE * 2.0F - 1.0F;
        float y = 1.0F - Math.abs(x) - Math.abs(z);

        if (y < 0.0F) {
            float unfoldedX = x;
            x = (1.0F - Math.abs(z)) * (unfoldedX >= 0.0F ? 1.0F : -1.0F);
            z = (1.0F - Math.abs(unfoldedX)) * (z >= 0.0F ? 1.0F : -1.0F);
        }

        return new Vector3f(x, y, z).normalize();
    }

    /** Which of the directions one is in, as the shader finds it. */
    static int placeOf(double x, double y, double z) {
        double all = Math.abs(x) + Math.abs(y) + Math.abs(z);
        double column = x / all;
        double row = z / all;

        if (y < 0.0) {
            double unfoldedColumn = column;
            column = (1.0 - Math.abs(row)) * (unfoldedColumn >= 0.0 ? 1.0 : -1.0);
            row = (1.0 - Math.abs(unfoldedColumn)) * (row >= 0.0 ? 1.0 : -1.0);
        }

        return squareOf(row) * SIDE + squareOf(column);
    }

    private static int squareOf(double along) {
        return Math.clamp((int) ((along * 0.5 + 0.5) * SIDE), 0, SIDE - 1);
    }

    /** The distances around a light, a byte for each direction. */
    static byte[] measure(double x, double y, double z, float reach, Blocks blocks) {
        byte[] walls = new byte[DIRECTIONS];
        double[] start = {x, y, z};

        if (isWallAt(start, blocks) && !moveInFront(start, blocks)) {
            return walls;
        }

        int[] corners = new int[CORNERS.length];
        Arrays.setAll(corners, corner -> stepsAlong(start, CORNERS[corner], reach, blocks));

        for (int place = 0; place < DIRECTIONS; place++) {
            int corner = place / SIDE * (SIDE + 1) + place % SIDE;
            int furthest = Math.max(Math.max(corners[corner], corners[corner + 1]), Math.max(corners[corner + SIDE + 1], corners[corner + SIDE + 2]));
            walls[place] = (byte) (furthest == OPEN ? OPEN : Math.max(furthest, stepsAlong(start, MIDDLES[place], reach, blocks)));
        }

        return walls;
    }

    /** How far the light gets in the direction of a place, in blocks. */
    static float distanceTowards(byte[] walls, double x, double y, double z) {
        return Byte.toUnsignedInt(walls[placeOf(x, y, z)]) / STEPS_PER_BLOCK;
    }

    /** What a wall leaves of the light somewhere, from 0 to 1. {@code shown} is how much of it counts. */
    static float passed(float wall, float distance, float shown) {
        float behind = Math.clamp((distance - wall - SLACK) / BLUR, 0.0F, 1.0F);
        return 1.0F - behind * behind * (3.0F - 2.0F * behind) * shown;
    }

    private static boolean isWallAt(double[] place, Blocks blocks) {
        return blocks.isWall(Mth.floor(place[0]), Mth.floor(place[1]), Mth.floor(place[2]));
    }

    /** Out of the block it is in on the nearest side that is open, for an arrow that is stuck in a wall. Returns false if there is none. */
    private static boolean moveInFront(double[] place, Blocks blocks) {
        double nearest = Double.MAX_VALUE;
        int nearestAxis = -1;
        double before = 0.0;

        for (int axis = 0; axis < 3; axis++) {
            double low = Math.floor(place[axis]);

            for (double side : new double[] {low - IN_FRONT, low + 1.0 + IN_FRONT}) {
                double way = Math.abs(side - place[axis]);
                double[] moved = place.clone();
                moved[axis] = side;

                if (way < nearest && !isWallAt(moved, blocks)) {
                    nearest = way;
                    nearestAxis = axis;
                    before = side;
                }
            }
        }

        if (nearestAxis < 0) {
            return false;
        }

        place[nearestAxis] = before;
        return true;
    }

    /**
     * Whether no wall is between two places, wherever the first of them is. Something thinner than a block, such as a fence
     * post, is no wall: light that goes around things goes around that as well.
     */
    static boolean isOpen(Vec3 from, Vec3 to, Blocks blocks) {
        float distance = (float) from.distanceTo(to);

        if (distance < 1.0E-3F) {
            return true;
        }

        Vector3f direction = new Vector3f((float) (to.x - from.x), (float) (to.y - from.y), (float) (to.z - from.z)).div(distance);
        return stepsAlong(new double[] {from.x, from.y, from.z}, direction, distance, blocks) == OPEN;
    }

    /** From block to block until one is a wall. */
    private static int stepsAlong(double[] start, Vector3f direction, float reach, Blocks blocks) {
        int[] block = new int[3];
        int[] step = new int[3];
        double[] next = new double[3];
        double[] across = new double[3];

        for (int axis = 0; axis < 3; axis++) {
            double along = direction.get(axis);
            block[axis] = Mth.floor(start[axis]);
            step[axis] = along < 0.0 ? -1 : 1;
            across[axis] = Math.abs(along) < 1.0E-6 ? Double.MAX_VALUE : 1.0 / Math.abs(along);
            double toSide = along < 0.0 ? start[axis] - block[axis] : block[axis] + 1 - start[axis];
            next[axis] = across[axis] == Double.MAX_VALUE ? Double.MAX_VALUE : toSide * across[axis];
        }

        while (true) {
            int axis = next[0] < next[1] ? (next[0] < next[2] ? 0 : 2) : next[1] < next[2] ? 1 : 2;
            double distance = next[axis];

            if (distance >= reach) {
                return OPEN;
            }

            block[axis] += step[axis];
            next[axis] += across[axis];

            if (blocks.isWall(block[0], block[1], block[2])) {
                return Math.min((int) Math.ceil(distance * STEPS_PER_BLOCK), OPEN - 1);
            }
        }
    }
}
