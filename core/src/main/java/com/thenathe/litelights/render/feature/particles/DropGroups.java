package com.thenathe.litelights.render.feature.particles;

import net.minecraft.util.Mth;

/**
 * Several rain drops or snowflakes on one quad ("Group distant drops and flakes"): at the Heavy and
 * Dense weather densities, what falls further than {@link #NEAREST} blocks from the camera is simulated
 * and drawn in groups, one particle each.
 *
 * <p>A group is made of places: every member has a spot in the world, worked out the same way for the
 * quad ({@link ParticleBatch}), the spawner and the simulation. So a group can come apart at any tick
 * into single drops or flakes that are drawn exactly where they already were. The simulation does that
 * when it gets near the camera, and as soon as any of its members would touch the ground or a wall, so
 * each member lands, splashes and settles by itself, or falls on past the edge the others hit.
 */
public final class DropGroups {
    /** Nearer than this to the camera, measured across, every drop and flake is a particle of its own. */
    static final double NEAREST = 8.0;
    /** Groups start a little further out, so one doesn't come apart right after it was made. */
    private static final double NEAREST_START = 9.0;
    /**
     * Flakes of one group move against each other a little: their quad leans, sideways and up and
     * down, by at most this much of its size, each at a pace of its own.
     */
    private static final float SWAY = 0.28f;

    private static volatile boolean ready;

    private DropGroups() {
    }

    /** Whether the groups' sprites are in the particle atlas. */
    public static boolean ready() {
        return ready;
    }

    static void setReady(boolean value) {
        ready = value;
    }

    /** Whether something that starts this far across from the camera may be a group. */
    public static boolean farEnough(double offsetX, double offsetZ) {
        return offsetX * offsetX + offsetZ * offsetZ > NEAREST_START * NEAREST_START;
    }

    static boolean tooNear(double offsetX, double offsetZ) {
        return offsetX * offsetX + offsetZ * offsetZ < NEAREST * NEAREST;
    }

    static float swaySideways(int seed, float lifeTicks) {
        return SWAY * Mth.sin(lifeTicks * (0.045f + (seed >>> 8 & 15) * 0.003f) + (seed >>> 12 & 255) * 0.0246f);
    }

    static float swayUpAndDown(int seed, float lifeTicks) {
        return SWAY * Mth.sin(lifeTicks * (0.04f + (seed >>> 20 & 15) * 0.003f) + (seed >>> 24 & 255) * 0.0246f);
    }

    /** The seed of a member that goes on alone: it keeps the sprite it had in the group and wanders its own way. */
    static int memberSeed(ParticleKind kind, int seed, int member) {
        int mixed = (seed ^ (member + 1) * 0x9E3779B9) * 0x85EBCA6B;
        mixed ^= mixed >>> 15;
        int frames = kind.member.sprites.size();
        return mixed - Math.floorMod(mixed, frames) + kind.layout(seed).frame[member];
    }

    /**
     * The two directions a quad lies in, and from them where each member of a group is. One of these is
     * reused for many groups; read it before asking again.
     */
    public static final class Spots {
        float rightX;
        float rightY;
        float rightZ;
        float upX;
        float upY;
        float upZ;
        private final float[] offsets = new float[3 * ParticleKind.LARGEST_GROUP];

        /**
         * Works out the spots of a group whose middle ({@code x}, {@code y}, {@code z}) is relative to the
         * camera, which its quad faces.
         */
        public void place(ParticleKind kind, int seed, float lifeTicks, float size, float speedX, float speedY, float speedZ,
                          float x, float y, float z) {
            ParticleGrid grid = ParticleGrid.current();
            int picture;
            if (kind.shape == ParticleKind.Shape.STREAK) {
                float speed = Mth.sqrt(speedX * speedX + speedY * speedY + speedZ * speedZ);
                picture = grid.picture(kind, speed * ParticleRenderer.STREAK_LENGTH);
                float stretch = speed > 1.0e-5f ? -grid.halfHeight(kind, picture) / speed : 0.0f;
                faceAlong(x, y, z, speedX * stretch, speedY * stretch, speedZ * stretch, grid.halfWidth(kind, picture));
            } else {
                picture = grid.picture(kind, size);
                float half = grid.halfWidth(kind, picture);
                face(x, y, z, half, half, swaySideways(seed, lifeTicks), swayUpAndDown(seed, lifeTicks));
            }
            DropGroupLayout layout = grid.layout(kind, seed, picture);
            for (int member = 0; member < kind.groupSize; member++) {
                float right = layout.right(member);
                float up = layout.up(member);
                offsets[member * 3] = rightX * right + upX * up;
                offsets[member * 3 + 1] = rightY * right + upY * up;
                offsets[member * 3 + 2] = rightZ * right + upZ * up;
            }
        }

        /** How far a member is from the group's middle. */
        public float x(int member) {
            return offsets[member * 3];
        }

        public float y(int member) {
            return offsets[member * 3 + 1];
        }

        public float z(int member) {
            return offsets[member * 3 + 2];
        }

        /** A streak along {@code up}, turned round it to the camera, as {@link ParticleBatch} draws it. */
        void faceAlong(float x, float y, float z, float alongX, float alongY, float alongZ, float halfWidth) {
            float sideX = y * alongZ - z * alongY;
            float sideY = z * alongX - x * alongZ;
            float sideZ = x * alongY - y * alongX;
            float scale = halfWidth / Math.max(1.0e-6f, Mth.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ));
            rightX = sideX * scale;
            rightY = sideY * scale;
            rightZ = sideZ * scale;
            upX = alongX;
            upY = alongY;
            upZ = alongZ;
        }

        /**
         * A quad that faces the camera's place, whichever way the camera looks, so that its flakes keep their
         * spots while the player looks around; leaning by the group's sway.
         */
        void face(float x, float y, float z, float halfWidth, float halfHeight, float sideways, float upAndDown) {
            float across = Math.max(1.0e-6f, Mth.sqrt(x * x + z * z));
            float distance = Math.max(1.0e-6f, Mth.sqrt(x * x + y * y + z * z));
            float levelX = -z / across;
            float levelZ = x / across;
            float standingX = -x * y / (across * distance);
            float standingY = across / distance;
            float standingZ = -z * y / (across * distance);
            rightX = (levelX + standingX * upAndDown) * halfWidth;
            rightY = standingY * upAndDown * halfWidth;
            rightZ = (levelZ + standingZ * upAndDown) * halfWidth;
            upX = (standingX + levelX * sideways) * halfHeight;
            upY = standingY * halfHeight;
            upZ = (standingZ + levelZ * sideways) * halfHeight;
        }
    }
}
