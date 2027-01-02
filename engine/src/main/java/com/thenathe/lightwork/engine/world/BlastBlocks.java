package com.thenathe.lightwork.engine.world;

import com.thenathe.lightwork.engine.core.Counter;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Which blocks an explosion breaks. The game sends 1,352 rays out from its middle and looks the block up anew at every step of
 * each, though close to the middle they all go through the same few. This looks each block up once and remembers how much it takes
 * from a ray. The rays take the same steps, with the same random numbers and the same rounding, and blocks are found in the same
 * order, which decides the order they break in.
 */
public final class BlastBlocks {
    public static final int RAYS = 16 * 16 * 16 - 14 * 14 * 14;
    /** TNT has 4, a charged creeper 6 and the wither 7. The rare bigger ones are left to the game. */
    static final float LARGEST = 9;

    private static final Counter LOOKED_UP = Counter.of("world.blast_blocks.looked_up");
    private static final Counter KNOWN = Counter.of("world.blast_blocks.known");

    private static final ThreadLocal<BlastBlocks> EACH_THREADS = ThreadLocal.withInitial(BlastBlocks::new);
    /** How far each ray goes in one step, three numbers each. */
    private static final double[] STEPS = steps();
    private static final float POWER_LOST_PER_STEP = 0.22500001F;

    private static final byte BREAKS = 1;
    private static final byte OUTSIDE = 2;

    /** For each block of a cube around the middle, the explosion it was last looked up for. */
    private int[] explosions = {};
    private float[] powerTaken = {};
    private byte[] marks = {};
    private BlockState[] states = {};
    private BlockPos[] positions = {};
    private int explosion;

    private BlastBlocks() {
    }

    /** Mods can bring calculators that answer differently each time they are asked. */
    public static boolean canFind(ExplosionDamageCalculator calculator, float radius) {
        Class<?> type = calculator.getClass();
        return radius <= LARGEST
                && (type == ExplosionDamageCalculator.class || type == EntityBasedExplosionDamageCalculator.class || type == SimpleExplosionDamageCalculator.class);
    }

    /** {@code randomNumbers} gets the numbers that were drawn, if there is one. */
    public static List<BlockPos> find(Level level, Explosion explosion, ExplosionDamageCalculator calculator, float @Nullable [] randomNumbers) {
        return EACH_THREADS.get().look(level, explosion, calculator, randomNumbers);
    }

    private List<BlockPos> look(Level level, Explosion source, ExplosionDamageCalculator calculator, float @Nullable [] randomNumbers) {
        float radius = source.radius();
        Vec3 center = source.center();
        // a ray that nothing stops goes 0.3 blocks for each 0.225 of its power, of which it has 1.3 times the radius at most
        int reach = Mth.ceil(Math.max(radius, 0) * 1.3 / 0.225 * 0.3) + 2;
        int size = reach * 2 + 1;
        start(size * size * size);
        int left = Mth.floor(center.x) - reach;
        int bottom = Mth.floor(center.y) - reach;
        int back = Mth.floor(center.z) - reach;
        Set<BlockPos> found = new HashSet<>();
        int lookedUp = 0;
        int steps = 0;
        for (int ray = 0; ray < RAYS; ray++) {
            float random = level.getRandom().nextFloat();
            if (randomNumbers != null) {
                randomNumbers[ray] = random;
            }
            float power = radius * (0.7F + random * 0.6F);
            double x = center.x;
            double y = center.y;
            double z = center.z;
            while (power > 0) {
                int blockX = Mth.floor(x);
                int blockY = Mth.floor(y);
                int blockZ = Mth.floor(z);
                int index = ((blockX - left) * size + blockY - bottom) * size + blockZ - back;
                steps++;
                if (explosions[index] != explosion) {
                    lookedUp++;
                    lookUp(index, new BlockPos(blockX, blockY, blockZ), level, source, calculator);
                }
                if (marks[index] == OUTSIDE) {
                    break;
                }
                power -= powerTaken[index];
                if (power > 0 && marks[index] != BREAKS && calculator.shouldBlockExplode(source, level, positions[index], states[index], power)) {
                    marks[index] = BREAKS;
                    found.add(positions[index]);
                }
                x += STEPS[ray * 3];
                y += STEPS[ray * 3 + 1];
                z += STEPS[ray * 3 + 2];
                power -= POWER_LOST_PER_STEP;
            }
        }
        LOOKED_UP.add(lookedUp);
        KNOWN.add(steps - lookedUp);
        return new ObjectArrayList<>(found);
    }

    private void start(int blocks) {
        if (explosions.length < blocks || explosion == Integer.MAX_VALUE) {
            explosions = new int[blocks];
            powerTaken = new float[blocks];
            marks = new byte[blocks];
            states = new BlockState[blocks];
            positions = new BlockPos[blocks];
            explosion = 0;
        }
        explosion++;
    }

    private void lookUp(int index, BlockPos pos, Level level, Explosion source, ExplosionDamageCalculator calculator) {
        BlockState state = level.getBlockState(pos);
        FluidState fluid = level.getFluidState(pos);
        explosions[index] = explosion;
        positions[index] = pos;
        states[index] = state;
        if (!level.isInWorldBounds(pos)) {
            marks[index] = OUTSIDE;
            return;
        }
        marks[index] = 0;
        Optional<Float> resistance = calculator.getBlockExplosionResistance(source, level, pos, state, fluid);
        powerTaken[index] = resistance.isPresent() ? (resistance.get() + 0.3F) * 0.3F : 0;
    }

    /** From the middle of a cube to 16 by 16 points on each of its sides, in the game's order. */
    private static double[] steps() {
        double[] steps = new double[RAYS * 3];
        int at = 0;
        for (int column = 0; column < 16; column++) {
            for (int row = 0; row < 16; row++) {
                for (int depth = 0; depth < 16; depth++) {
                    if (!isOutermost(column) && !isOutermost(row) && !isOutermost(depth)) {
                        continue;
                    }
                    double x = column / 15.0F * 2.0F - 1.0F;
                    double y = row / 15.0F * 2.0F - 1.0F;
                    double z = depth / 15.0F * 2.0F - 1.0F;
                    double length = Math.sqrt(x * x + y * y + z * z);
                    steps[at++] = x / length * 0.3F;
                    steps[at++] = y / length * 0.3F;
                    steps[at++] = z / length * 0.3F;
                }
            }
        }
        return steps;
    }

    private static boolean isOutermost(int place) {
        return place == 0 || place == 15;
    }
}
