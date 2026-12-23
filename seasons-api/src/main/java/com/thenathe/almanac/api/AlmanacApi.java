package com.thenathe.almanac.api;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** The questions Lightwork asks, as Almanac 1.0.0 declares them. Only compiled against: the answers are in the real mod. */
public final class AlmanacApi {
    public static final int FAR_SNOW_UNKNOWN = Integer.MIN_VALUE;
    public static final int FAR_SNOW_EVERYWHERE = Integer.MIN_VALUE + 1;
    public static final int FAR_SNOW_NOWHERE = Integer.MAX_VALUE;

    private AlmanacApi() {
    }

    public static Optional<SeasonClimate> seasonClimateOf(Level level, Holder<Biome> biome) {
        throw onlyCompiledAgainst();
    }

    public static Optional<Biome.Precipitation> precipitationOf(Level level, Holder<Biome> biome, BlockPos pos) {
        throw onlyCompiledAgainst();
    }

    public static OptionalDouble snowDepth(Level level, Climate climate) {
        throw onlyCompiledAgainst();
    }

    public static Optional<SnowLayers> snowLayers(Level level, Climate climate) {
        throw onlyCompiledAgainst();
    }

    public static Optional<SnowLayers> snowLayersAt(Level level, double x, double z, Climate climate) {
        throw onlyCompiledAgainst();
    }

    public static float worldRainLevel(Level level) {
        throw onlyCompiledAgainst();
    }

    public static float worldThunderLevel(Level level) {
        throw onlyCompiledAgainst();
    }

    public static boolean regionalWeather(Level level) {
        throw onlyCompiledAgainst();
    }

    public static Optional<WeatherAt> weatherAt(Level level, BlockPos pos) {
        throw onlyCompiledAgainst();
    }

    public static List<Storm> stormsNear(Level level, double x, double z, double radius) {
        throw onlyCompiledAgainst();
    }

    public static OptionalDouble weatherTick(Level level, float partialTick) {
        throw onlyCompiledAgainst();
    }

    public static Optional<Wind> prevailingWind(Level level, double weatherTick) {
        throw onlyCompiledAgainst();
    }

    public static int farSnowLine(Level level, int x, int z) {
        throw onlyCompiledAgainst();
    }

    public static int fillFarSnowLines(Level level, int originX, int originZ, int spacing, int width, int height, int[] lines) {
        throw onlyCompiledAgainst();
    }

    public static int fillFarBareSnowLines(Level level, int originX, int originZ, int spacing, int width, int height, int[] lines) {
        throw onlyCompiledAgainst();
    }

    public static OptionalInt seasonalGrassColour(Level level, int x, int z) {
        throw onlyCompiledAgainst();
    }

    public static OptionalInt seasonalFoliageColour(Level level, int x, int z) {
        throw onlyCompiledAgainst();
    }

    public static Optional<FarClimate> farClimate(Level level, int x, int z) {
        throw onlyCompiledAgainst();
    }

    static UnsupportedOperationException onlyCompiledAgainst() {
        return new UnsupportedOperationException("Only compiled against, never in the jar");
    }

    public record FarClimate(Holder<Biome> biome, Climate base, Climate seasonal, boolean rainReaches) {
    }
}
