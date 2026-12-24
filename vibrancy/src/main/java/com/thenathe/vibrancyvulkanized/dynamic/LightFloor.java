package com.thenathe.vibrancyvulkanized.dynamic;

import java.util.List;
import net.minecraft.util.Mth;

/**
 * How bright the surroundings of a moving light are without it, one value per block. The game only has the brightest of all
 * lights in its terrain, so this is what is left where the light is in shadow.
 *
 * <p>Several lights take turns, and each has two values: what is left without it once all before it had theirs, and how
 * bright the others are where nothing is in their way.
 */
final class LightFloor {
    static final int SIZE = 20;
    private static final int CELLS = SIZE * SIZE * SIZE;
    static final int BYTES = CELLS * 2;
    /** Values per level of light. */
    static final int STEPS = 16;

    /** Steps on the way to another light, in blocks. */
    private static final double STEP = 0.5;
    /** Surfaces are looked up half a block in front, and the filter then reaches into the blocks around that. */
    private static final int FILLED_LAYERS = 2;

    interface Blocks {
        /** Of blocks, without lights that move. */
        int lightAt(int x, int y, int z);

        /** Whether it keeps all light out. */
        boolean isSolid(int x, int y, int z);
    }

    int cornerX;
    int cornerY;
    int cornerZ;

    private final float[] left = new float[CELLS];
    private final float[] others = new float[CELLS];
    private final boolean[] solid = new boolean[CELLS];
    private final boolean[] known = new boolean[CELLS];
    private final boolean[] wasKnown = new boolean[CELLS];

    // what the last filling went by, as far as it reaches in here
    private List<Glow> before = List.of();
    private List<Glow> after = List.of();
    private boolean isOutdated;

    /** The layers along z lie side by side, as in the texture. */
    static int index(int x, int y, int z) {
        return (y * SIZE + z) * SIZE + x;
    }

    /** Whether a light at this place is close enough to the middle that all it reaches is in here. */
    boolean isAround(double x, double y, double z) {
        double farthest = Math.max(Math.abs(x - cornerX - SIZE / 2.0), Math.max(Math.abs(y - cornerY - SIZE / 2.0), Math.abs(z - cornerZ - SIZE / 2.0)));
        return farthest <= SIZE / 2.0 - Glow.REACH - 1;
    }

    /** Blocks in this box changed, or the light in them. Both ends are included. */
    void onChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        isOutdated |= minX < cornerX + SIZE && maxX >= cornerX && minY < cornerY + SIZE && maxY >= cornerY && minZ < cornerZ + SIZE && maxZ >= cornerZ;
    }

    /** Whether it would come out the same again. Where its own light is in here makes no difference. */
    boolean isUpToDate(List<Glow> before, List<Glow> after) {
        return !isOutdated && this.before.equals(reachingIn(before)) && this.after.equals(reachingIn(after));
    }

    private List<Glow> reachingIn(List<Glow> glows) {
        return glows.stream().filter(glow -> {
            double reach = glow.reach();
            return first(glow.x() - cornerX, reach) <= last(glow.x() - cornerX, reach)
                    && first(glow.y() - cornerY, reach) <= last(glow.y() - cornerY, reach)
                    && first(glow.z() - cornerZ, reach) <= last(glow.z() - cornerZ, reach);
        }).toList();
    }

    /** The first block along one side whose middle a light can reach, and the last one below. */
    private static int first(double center, double reach) {
        return Math.max(Mth.ceil(center - reach - 0.5), 0);
    }

    private static int last(double center, double reach) {
        return Math.min(Mth.floor(center + reach - 0.5), SIZE - 1);
    }

    /** {@code before} is the lights that had their turn, {@code after} those that come later. */
    void fill(Glow light, Blocks blocks, List<Glow> before, List<Glow> after) {
        cornerX = Mth.floor(light.x() + 0.5) - SIZE / 2;
        cornerY = Mth.floor(light.y() + 0.5) - SIZE / 2;
        cornerZ = Mth.floor(light.z() + 0.5) - SIZE / 2;
        this.before = reachingIn(before);
        this.after = reachingIn(after);
        isOutdated = false;

        for (int y = 0; y < SIZE; y++) {
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    int index = index(x, y, z);
                    solid[index] = blocks.isSolid(cornerX + x, cornerY + y, cornerZ + z);
                    known[index] = !solid[index];
                    left[index] = solid[index] ? 0.0F : blocks.lightAt(cornerX + x, cornerY + y, cornerZ + z);
                    others[index] = left[index];
                }
            }
        }

        this.before.forEach(other -> add(other, true));
        this.after.forEach(other -> add(other, false));

        for (int layer = 0; layer < FILLED_LAYERS; layer++) {
            fillSolid();
        }
    }

    private void add(Glow other, boolean isShadowed) {
        double reach = other.reach();
        int firstX = first(other.x() - cornerX, reach);
        int lastX = last(other.x() - cornerX, reach);
        int firstZ = first(other.z() - cornerZ, reach);
        int lastZ = last(other.z() - cornerZ, reach);
        int lastY = last(other.y() - cornerY, reach);

        for (int y = first(other.y() - cornerY, reach); y <= lastY; y++) {
            for (int z = firstZ; z <= lastZ; z++) {
                for (int x = firstX; x <= lastX; x++) {
                    int index = index(x, y, z);

                    if (solid[index]) {
                        continue;
                    }

                    float level = other.levelAt(cornerX + x + 0.5, cornerY + y + 0.5, cornerZ + z + 0.5);
                    others[index] = Math.max(others[index], level);

                    if (level > left[index] && (!isShadowed || isSeenFrom(other, x, y, z))) {
                        left[index] = level;
                    }
                }
            }
        }
    }

    /** Whether no solid block is between the middle of a block and a light. What is outside of the grid counts as open. */
    private boolean isSeenFrom(Glow light, int x, int y, int z) {
        double startX = x + 0.5;
        double startY = y + 0.5;
        double startZ = z + 0.5;
        double wayX = light.fromX() - cornerX - startX;
        double wayY = light.fromY() - cornerY - startY;
        double wayZ = light.fromZ() - cornerZ - startZ;
        int steps = (int) (Math.sqrt(wayX * wayX + wayY * wayY + wayZ * wayZ) / STEP);

        for (int step = 1; step < steps; step++) {
            double part = (double) step / steps;
            int atX = Mth.floor(startX + wayX * part);
            int atY = Mth.floor(startY + wayY * part);
            int atZ = Mth.floor(startZ + wayZ * part);

            if (atX < 0 || atY < 0 || atZ < 0 || atX >= SIZE || atY >= SIZE || atZ >= SIZE) {
                return true;
            }

            if (solid[index(atX, atY, atZ)]) {
                return false;
            }
        }

        return true;
    }

    /** Gives solid blocks next to known ones their average. */
    private void fillSolid() {
        System.arraycopy(known, 0, wasKnown, 0, CELLS);

        for (int y = 0; y < SIZE; y++) {
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    int index = index(x, y, z);

                    if (wasKnown[index]) {
                        continue;
                    }

                    float sumLeft = 0.0F;
                    float sumOthers = 0.0F;
                    int count = 0;

                    for (int side = 0; side < 6; side++) {
                        int nextX = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
                        int nextY = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
                        int nextZ = z + (side == 4 ? 1 : side == 5 ? -1 : 0);

                        if (nextX < 0 || nextY < 0 || nextZ < 0 || nextX >= SIZE || nextY >= SIZE || nextZ >= SIZE) {
                            continue;
                        }

                        int next = index(nextX, nextY, nextZ);

                        if (wasKnown[next]) {
                            sumLeft += left[next];
                            sumOthers += others[next];
                            count++;
                        }
                    }

                    if (count > 0) {
                        left[index] = sumLeft / count;
                        others[index] = sumOthers / count;
                        known[index] = true;
                    }
                }
            }
        }
    }

    float leftAt(int x, int y, int z) {
        return left[index(x - cornerX, y - cornerY, z - cornerZ)];
    }

    float othersAt(int x, int y, int z) {
        return others[index(x - cornerX, y - cornerY, z - cornerZ)];
    }

    /** Both values of each block, in the order of the texture. */
    byte[] write(byte[] target) {
        for (int index = 0; index < CELLS; index++) {
            target[index * 2] = (byte) Math.round(Math.min(left[index], 15.0F) * STEPS);
            target[index * 2 + 1] = (byte) Math.round(Math.min(others[index], 15.0F) * STEPS);
        }

        return target;
    }
}
