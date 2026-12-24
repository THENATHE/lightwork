package com.thenathe.litelights.render.feature.particles;

import net.minecraft.util.Mth;

/**
 * One tick of particle motion: reads one {@link ParticleState} and writes the next, then adds the
 * tick's new particles. Plain arithmetic over arrays, no game objects, so it runs on a worker
 * thread and in unit tests. After the step the worker also picks the particles frames may draw
 * ({@link CullList}).
 */
final class Simulation {
    /** The most a group's member can have come under the ground by its quad turning to the camera. */
    private static final double TURNED_UNDER = 0.1;
    /** Settled snow melts this many ticks after landing. */
    private static final int MELT_TICKS = 24;
    /** Particles this far beyond their kind's range from the camera are removed. */
    private static final float REMOVAL_MARGIN = 8.0f;
    /** Sand and grit are lifted over steps up to this high. */
    private static final double HIGHEST_STEP = 1.0;
    /** How far off the ground or a wall something that landed there lies. */
    private static final double CLEARANCE = 0.02;

    /** Where ground contact is checked. Implemented by {@link ColumnGrid}. */
    interface Ground {
        double groundHeight(double x, double z);

        boolean isWaterSurface(double x, double z);
    }

    /** Values that hold for the whole step. */
    static final class Inputs {
        double cameraX;
        double cameraY;
        double cameraZ;
        float windX;
        float windZ;
        int cap;
        /** Whether groups of drops and flakes stay together (DropGroups); without it every one comes apart. */
        boolean keepGroups;
        /** Each category's range is multiplied by this (by ordinal): the Weather and Particle distances. */
        final float[] rangeScales = ParticleBudget.unscaled();
    }

    private Simulation() {
    }

    static void step(ParticleState from, ParticleState to, SpawnQueue spawns, Ground ground, Inputs inputs) {
        to.clear();
        int cap = Math.min(inputs.cap, to.capacity);
        DropGroups.Spots spots = new DropGroups.Spots();
        DropGroups.Spots before = new DropGroups.Spots();
        for (int i = 0; i < from.count && to.count < cap; i++) {
            ParticleKind kind = ParticleKind.byId(from.kind[i]);
            int age = from.age[i] + 1;
            int seed = from.seed[i];
            if (age >= from.lifetime[i]) {
                if (kind.ground == ParticleKind.Ground.SPLASH_AT_END) {
                    splash(to, cap, ground, kind, from.x[i], from.y[i], from.z[i], from.light[i], from.color[i], seed);
                }
                continue;
            }
            if (age <= kind.hangTicks) {
                // Still forming (a drip under an eave): it stays put and only ages.
                write(to, kind, from.x[i], from.y[i], from.z[i], from.x[i], from.y[i], from.z[i],
                    from.velocityX[i], from.velocityY[i], from.velocityZ[i], from.size[i], age, from.lifetime[i], seed,
                    from.color[i], from.light[i]);
                continue;
            }
            float speedX = from.velocityX[i];
            float speedY = from.velocityY[i] - kind.gravity;
            float speedZ = from.velocityZ[i];
            if (kind.windCoupling > 0.0f) {
                float windX = inputs.windX * kind.windBoost;
                float windZ = inputs.windZ * kind.windBoost;
                speedX += (windX - speedX) * kind.windCoupling;
                speedZ += (windZ - speedZ) * kind.windCoupling;
            }
            if (kind.wanderStrength > 0.0f) {
                // Each particle wanders on its own phase, from its seed, so neighbours don't move in step.
                // Vanilla's table sine: a blizzard at the top settings makes about 860,000 of these
                // a tick, and the table's error (a ten-thousandth) can't be seen in a drift of a
                // hundredth of a block.
                float phase = age * kind.wanderRate + (seed & 1023) * 0.0614f;
                speedX += Mth.sin(phase) * kind.wanderStrength;
                speedY += Mth.sin(phase * 1.31f + 1.7f) * kind.wanderStrength * 0.5f;
                speedZ += Mth.cos(phase * 0.87f + 0.4f) * kind.wanderStrength;
            }
            speedX *= kind.drag;
            speedY *= kind.drag;
            speedZ *= kind.drag;

            double x = from.x[i] + speedX;
            double y = from.y[i] + speedY;
            double z = from.z[i] + speedZ;
            int lifetime = from.lifetime[i];

            double offsetX = x - inputs.cameraX;
            double offsetZ = z - inputs.cameraZ;
            float removal = ParticleReach.range(kind, inputs.rangeScales) + REMOVAL_MARGIN;
            if (offsetX * offsetX + offsetZ * offsetZ > removal * removal || Math.abs(y - inputs.cameraY) > removal * 2) {
                continue;
            }

            if (kind.groupSize > 1) {
                moveGroup(from, i, to, cap, ground, inputs, kind, x, y, z, speedX, speedY, speedZ, age, lifetime, spots, before);
                continue;
            }
            arrive(to, cap, ground, kind, from.x[i], from.y[i], from.z[i], x, y, z, speedX, speedY, speedZ, from.size[i], age, lifetime,
                seed, from.color[i], from.light[i]);
        }
        for (int i = 0; i < spawns.count && to.count < cap; i++) {
            to.append(spawns.kind[i], spawns.x[i], spawns.y[i], spawns.z[i], spawns.velocityX[i], spawns.velocityY[i],
                spawns.velocityZ[i], spawns.size[i], spawns.lifetime[i], spawns.color[i], spawns.light[i], spawns.seed[i]);
        }
    }

    /**
     * The end of a particle's tick: from where it was to where it moved, or to the ground or wall in
     * between, and into the next state unless that ended it.
     */
    private static void arrive(ParticleState to, int cap, Ground ground, ParticleKind kind, double fromX, double fromY, double fromZ,
                               double x, double y, double z, float speedX, float speedY, float speedZ, float size, int age, int lifetime,
                               int seed, int color, int light) {
        if (kind.landsOnGround()) {
            double groundY = ground.groundHeight(x, z);
            if (y < groundY) {
                if (kind.ground == ParticleKind.Ground.SKIM) {
                    double step = groundY - ground.groundHeight(fromX, fromZ);
                    if (step <= 0.0 || step > HIGHEST_STEP) {
                        return;
                    }
                    y = groundY + CLEARANCE;
                } else {
                    // Under the top of the column already as it came in: it hit the side, not the top.
                    double entry = entryShare(fromX, fromZ, x, z);
                    boolean onTop = fromY + (y - fromY) * entry >= groundY;
                    if (kind.ground == ParticleKind.Ground.SPLASH) {
                        if (onTop) {
                            splash(to, cap, ground, kind, x, groundY, z, light, color, seed);
                        }
                        return;
                    }
                    // SETTLE: lie on the ground, or cling to the wall, and melt away.
                    if (onTop) {
                        y = groundY + CLEARANCE;
                    } else {
                        double contact = Math.max(0.0, entry - CLEARANCE / Math.max(CLEARANCE, Math.hypot(x - fromX, z - fromZ)));
                        x = fromX + (x - fromX) * contact;
                        y = fromY + (y - fromY) * contact;
                        z = fromZ + (z - fromZ) * contact;
                    }
                    speedX = 0.0f;
                    speedY = 0.0f;
                    speedZ = 0.0f;
                    lifetime = Math.min(lifetime, age + MELT_TICKS);
                }
            }
        }
        write(to, kind, fromX, fromY, fromZ, x, y, z, speedX, speedY, speedZ, size, age, lifetime, seed, color, light);
    }

    /**
     * A group's tick. It stays one particle until it is near the camera, until a member would touch the
     * ground or a wall, or until groups are switched off: then its members go on as particles of their own,
     * from where the quad showed them, and those that touch something land there by themselves.
     */
    private static void moveGroup(ParticleState from, int i, ParticleState to, int cap, Ground ground, Inputs inputs, ParticleKind kind,
                                  double x, double y, double z, float speedX, float speedY, float speedZ, int age, int lifetime,
                                  DropGroups.Spots spots, DropGroups.Spots before) {
        double cameraX = inputs.cameraX;
        double cameraZ = inputs.cameraZ;
        spots.place(kind, from.seed[i], age, from.size[i], speedX, speedY, speedZ,
            (float) (x - cameraX), (float) (y - inputs.cameraY), (float) (z - cameraZ));
        boolean touches = false;
        for (int member = 0; member < kind.groupSize && !touches; member++) {
            touches = y + spots.y(member) < ground.groundHeight(x + spots.x(member), z + spots.z(member));
        }
        boolean apart = touches || !inputs.keepGroups || DropGroups.tooNear(x - cameraX, z - cameraZ);
        if (apart && cap - to.count - (from.count - i - 1) >= kind.groupSize) {
            before.place(kind, from.seed[i], age - 1, from.size[i], speedX, speedY, speedZ,
                (float) (from.x[i] - cameraX), (float) (from.y[i] - inputs.cameraY), (float) (from.z[i] - cameraZ));
            for (int member = 0; member < kind.groupSize; member++) {
                double fromX = from.x[i] + before.x(member);
                double fromY = from.y[i] + before.y(member);
                double fromZ = from.z[i] + before.z(member);
                // The camera has moved since then and turned the quad a little, maybe a hair into the ground.
                double under = ground.groundHeight(fromX, fromZ) - fromY;
                if (under > 0.0 && under < TURNED_UNDER) {
                    fromY += under;
                }
                arrive(to, cap, ground, kind.member, fromX, fromY, fromZ, x + spots.x(member), y + spots.y(member), z + spots.z(member),
                    speedX, speedY, speedZ, from.size[i], age, lifetime, DropGroups.memberSeed(kind, from.seed[i], member), from.color[i], from.light[i]);
            }
        } else if (!touches) {
            write(to, kind, from.x[i], from.y[i], from.z[i], x, y, z, speedX, speedY, speedZ, from.size[i], age, lifetime,
                from.seed[i], from.color[i], from.light[i]);
        }
    }

    /**
     * How much of the way from one point to another is behind when the last block column is entered: 0 to
     * 1, 0 within one column.
     */
    private static double entryShare(double fromX, double fromZ, double x, double z) {
        return Math.max(entryShare(fromX, x), entryShare(fromZ, z));
    }

    private static double entryShare(double from, double to) {
        double column = Math.floor(to);
        if (column == Math.floor(from)) {
            return 0.0;
        }
        double border = to > from ? column : column + 1.0;
        return (border - from) / (to - from);
    }

    /** Writes a particle that lives on into the next state, with where it was a tick ago. */
    private static void write(ParticleState to, ParticleKind kind, double previousX, double previousY, double previousZ,
                              double x, double y, double z, float speedX, float speedY, float speedZ, float size, int age, int lifetime,
                              int seed, int color, int light) {
        int index = to.count++;
        to.previousX[index] = previousX;
        to.previousY[index] = previousY;
        to.previousZ[index] = previousZ;
        to.x[index] = x;
        to.y[index] = y;
        to.z[index] = z;
        to.velocityX[index] = speedX;
        to.velocityY[index] = speedY;
        to.velocityZ[index] = speedZ;
        to.size[index] = size;
        to.age[index] = age;
        to.lifetime[index] = lifetime;
        to.seed[index] = seed;
        to.color[index] = color;
        to.light[index] = light;
        to.kind[index] = (byte) kind.id;
        to.categoryCounts[kind.category.ordinal()]++;
    }

    /** A drop landing: some kinds leave a splash (drips always do), and on water a ripple too. */
    private static void splash(ParticleState to, int cap, Ground ground, ParticleKind kind, double x, double groundY, double z,
                               int light, int dropColor, int seed) {
        int roll = (seed * 0x9E3779B1) >>> 28;
        if (roll >= kind.splashChance || to.count >= cap) {
            return;
        }
        // Splashes take the drop's colour but stay fairly opaque, so dark rain splashes dark.
        int splashColor = (dropColor & 0x00FFFFFF) | 0xC0000000;
        if (ground.isWaterSurface(x, z)) {
            // Water's surface sits about a ninth of a block under the top of its block.
            to.append(ParticleKind.RAIN_RIPPLE, x, groundY - 0.1, z, 0.0f, 0.0f, 0.0f, 0.32f * kind.splashScale, 9, splashColor, light, seed);
        } else {
            to.append(ParticleKind.RAIN_SPLASH, x, groundY + 0.12 * kind.splashScale, z, 0.0f, 0.0f, 0.0f, 0.12f * kind.splashScale, 5,
                splashColor, light, seed);
        }
    }
}
