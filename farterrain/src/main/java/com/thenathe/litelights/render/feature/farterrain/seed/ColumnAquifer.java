package com.thenathe.litelights.render.feature.farterrain.seed;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.generator.ConstantFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.ShiftNoiseFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.SimpleDensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.CacheFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.ClampFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.FindTopSurfaceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.LerpFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.RangeChoiceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.SliceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.SplineFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.UnaryFunction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The game's own aquifer over one column of a wide grid, moved from column to column instead of
 * made anew for each, and with the surface it starts from worked out only where it asks for it.
 *
 * <p>As it is made, the game's aquifer works out the surface every four blocks over its whole
 * square (49 places for a single column), for two things: the height over which it needn't look
 * for its own water, and so that it finds those places again later. Here it is told the most the
 * surface can ever be instead. It then looks a little further up, and finds what it would have
 * skipped to: over the surface all its centres hold the dimension's own sea or air, so no wall
 * stands between them ({@link #fits} checks that they do). The stand-in heights are then
 * forgotten, and the aquifer asks for the real ones as it needs them, about 20 a column.
 *
 * <p>That takes four of the aquifer's private fields. Where they aren't as known, where another
 * mod has added to the class, or where a column came out different ({@link TerrainColumns} checks
 * some against an aquifer of their own), every sampler goes back to the game's plain way for
 * as long as the game runs.
 */
final class ColumnAquifer {
    private static final Logger LOG = LoggerFactory.getLogger("Lightwork/Far terrain");
    /** What the aquifer adds to a surface before it is over it: the surface's own 8, and its centres' reach of 12. */
    private static final int OVER_SURFACE = 20;
    /** A height no surface should be able to reach, so sums with it stay whole numbers. */
    private static final float HIGHEST_SURFACE = 1 << 16;

    static final @Nullable Parts PARTS = Parts.find("net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer");
    private static volatile boolean givenUp;

    private final Parts parts;
    private final Aquifer aquifer;
    private final Aquifer.FluidStatus[] statuses;
    private final long[] centres;
    private final Long2IntMap surfaces;

    private ColumnAquifer(Parts parts, Aquifer aquifer) throws IllegalAccessException {
        this.parts = parts;
        this.aquifer = aquifer;
        this.statuses = (Aquifer.FluidStatus[]) parts.statuses.get(aquifer);
        this.centres = (long[]) parts.centres.get(aquifer);
        this.surfaces = (Long2IntMap) parts.surfaces.get(aquifer);
    }

    /** An aquifer for single columns whose rows are among {@code rows}'s, or null where only the game's plain way will do. */
    static @Nullable ColumnAquifer over(@Nullable Parts parts, Aquifer.Config config, DensitySamplerSet samplers, PositionalRandomFactory random,
                                        DensityVolume rows, Aquifer.FluidPicker fluids) {
        if (givenUp) {
            return null;
        }
        if (parts == null) {
            giveUp("the game's aquifer isn't as expected");
            return null;
        }
        Aquifer aquifer = config.create(new WithSurfaceAtMost(samplers, config.surfaceLevel()), random, rows, fluids);
        if (aquifer.getClass() != parts.owner) {
            giveUp("another mod's aquifer is in use");
            return null;
        }
        try {
            ColumnAquifer made = new ColumnAquifer(parts, aquifer);
            made.moveTo(rows.minBlockX(), rows.minBlockZ());
            return made;
        } catch (IllegalAccessException | RuntimeException unavailable) {
            giveUp("the game's aquifer can't be moved");
            return null;
        }
    }

    /** Every sampler goes back to an aquifer made as the game makes it, for good. */
    static synchronized void giveUp(String why) {
        if (!givenUp) {
            givenUp = true;
            LOG.warn("Far terrain works out its distant water the slower way: {}", why);
        }
    }

    static boolean givenUp() {
        return givenUp;
    }

    /** For the tests, which give up on purpose. */
    static void startAgain() {
        givenUp = false;
    }

    /** Makes this the aquifer of another column. */
    void moveTo(int blockX, int blockZ) throws IllegalAccessException {
        // A column's centres are in the cell of 16 blocks five blocks before it, and in the next.
        parts.gridX.setInt(aquifer, blockX - 5 >> 4);
        parts.gridZ.setInt(aquifer, blockZ - 5 >> 4);
        Arrays.fill(statuses, null);
        Arrays.fill(centres, Long.MAX_VALUE);
        surfaces.clear();
    }

    Aquifer aquifer() {
        return aquifer;
    }

    /**
     * Whether a dimension's aquifer gives the same answers with its surface worked out on demand.
     * The surface must have a known lowest and highest; over the lowest there must be one fluid
     * level only, the sea's, so that nothing the aquifer would have skipped differs; and every
     * function it is made of must give a place the same number asked alone as asked with others.
     */
    static boolean fits(Aquifer.Config config, Aquifer.FluidPicker fluids, int worldTop) {
        float lowest = config.surfaceLevel().range().min();
        float highest = config.surfaceLevel().range().max();
        if (!(lowest > -HIGHEST_SURFACE) || !(highest < HIGHEST_SURFACE)) {
            return false;
        }
        int bottom = (int) Math.floor(lowest) + OVER_SURFACE;
        Aquifer.FluidStatus sea = fluids.computeFluid(0, worldTop, 0);
        for (int y = bottom; y < worldTop; y++) {
            if (!sea.equals(fluids.computeFluid(0, y, 0))) {
                return false;
            }
        }
        return sameAskedAlone(config.surfaceLevel()) && sameAskedAlone(config.exclusion());
    }

    /**
     * Whether a function gives a place the same number, to the last bit, by {@code sampleValue} as
     * in a volume. The game's functions named here do, place by place. A plain noise does only where
     * its scale is a power of two (a volume multiplies scale and octave first), a division only by or
     * of a constant (a volume has no special case for zero); others are not looked into.
     */
    static boolean sameAskedAlone(DensityFunction function) {
        boolean same = switch (function) {
            case NoiseFunction noise -> isShifted(noise) || isPowerOfTwo(noise.xzScale()) && isPowerOfTwo(noise.yScale());
            case BinaryFunction binary -> binary.type() != BinaryFunction.Type.DIV
                || binary.left() instanceof ConstantFunction || binary.right() instanceof ConstantFunction;
            case DensityFunctions.HolderHolder _, ConstantFunction _, GradientFunction _, SimpleDensityFunction _, ShiftNoiseFunction _,
                 CacheFunction _, ClampFunction _, FindTopSurfaceFunction _, LerpFunction _, RangeChoiceFunction _, SliceFunction _,
                 SplineFunction _, UnaryFunction _ -> true;
            default -> false;
        };
        if (!same) {
            return false;
        }
        boolean[] all = {true};
        // The rewrite is only a walk over the function's own inputs; it changes none of them.
        function.rewriteChildren(input -> {
            all[0] = all[0] && sameAskedAlone(input);
            return input;
        });
        return all[0];
    }

    private static boolean isShifted(NoiseFunction noise) {
        return !(noise.shiftX().equals(DensityFunctions.zero()) && noise.shiftY().equals(DensityFunctions.zero())
            && noise.shiftZ().equals(DensityFunctions.zero()));
    }

    private static boolean isPowerOfTwo(double scale) {
        return scale == 0.0 || Math.abs(scale) == Math.scalb(1.0, Math.getExponent(scale));
    }

    /** The private fields of the game's aquifer that tell which column it is over and what it has worked out there. */
    record Parts(Class<?> owner, Field gridX, Field gridZ, Field statuses, Field centres, Field surfaces) {
        /** Every field the game's aquifer has: one more or less, and somebody has changed how it works. */
        private static final Map<String, String> KNOWN = Map.ofEntries(
            Map.entry("barrierNoise", "Bound"), Map.entry("fluidLevelFloodednessNoise", "Bound"), Map.entry("fluidLevelSpreadNoise", "Bound"),
            Map.entry("lavaNoise", "Bound"), Map.entry("exclusion", "Bound"), Map.entry("surfaceLevel", "Bound"),
            Map.entry("positionalRandomFactory", "PositionalRandomFactory"), Map.entry("globalFluidPicker", "FluidPicker"),
            Map.entry("aquiferCache", "FluidStatus[]"), Map.entry("aquiferLocationCache", "long[]"), Map.entry("surfaceLevelCache", "Long2IntMap"),
            Map.entry("shouldScheduleFluidUpdate", "boolean"), Map.entry("skipSamplingAboveY", "int"), Map.entry("minGridX", "int"),
            Map.entry("minGridY", "int"), Map.entry("minGridZ", "int"), Map.entry("gridSizeX", "int"), Map.entry("gridSizeZ", "int"));

        static @Nullable Parts find(String owner) {
            try {
                return find(Class.forName(owner));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                return null;
            }
        }

        static @Nullable Parts find(Class<?> owner) throws ReflectiveOperationException {
            Map<String, String> found = new HashMap<>();
            for (Field field : owner.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    found.put(field.getName(), field.getType().getSimpleName());
                }
            }
            return found.equals(KNOWN) ? new Parts(owner, open(owner, "minGridX"), open(owner, "minGridZ"), open(owner, "aquiferCache"),
                open(owner, "aquiferLocationCache"), open(owner, "surfaceLevelCache")) : null;
        }

        private static Field open(Class<?> owner, String name) throws ReflectiveOperationException {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }
    }

    /** A dimension's samplers, but for a surface that is as high as it can be over a whole square and as it is at any one place. */
    private record WithSurfaceAtMost(DensitySamplerSet samplers, DensityFunction surface) implements DensitySamplerSet {
        @Override
        public DensitySampler.Bound get(DensityFunction function) {
            DensitySampler.Bound bound = samplers.get(function);
            return function == surface ? new DensitySampler.Bound(new AtMost(bound.sampler(), surface.range().max()), bound.context()) : bound;
        }
    }

    private record AtMost(DensitySampler sampler, float highest) implements DensitySampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            output.fill(highest);
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return sampler.sampleValue(context, blockX, blockY, blockZ);
        }
    }
}
