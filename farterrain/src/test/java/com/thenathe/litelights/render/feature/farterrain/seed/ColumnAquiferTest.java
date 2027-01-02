package com.thenathe.litelights.render.feature.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.feature.farterrain.land.TileKey;
import com.thenathe.litelights.render.feature.farterrain.land.TileVoxels;
import com.thenathe.litelights.render.feature.farterrain.seed.TerrainSamplerTest.TableIds;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** One aquifer moved over a wide grid's columns gives the blocks an aquifer made for each gives, and is given up where it can't. */
class ColumnAquiferTest {
    private static final long[] SEEDS = {20270101L, 1L, 424242L};
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;

    @BeforeEach
    @AfterEach
    void startAgain() {
        ColumnAquifer.startAgain();
    }

    private static PredictionInputs inputs(String dimension, long seed) {
        PredictionInputs inputs = VanillaGenerationData.get().inputsFor(dimension, seed).orElseThrow();
        VanillaGenerationData.readyBlocks();
        return inputs;
    }

    /** The overworld with another of the game's noise settings. */
    private static PredictionInputs overworldWith(ResourceKey<NoiseGeneratorSettings> key, long seed) {
        PredictionInputs overworld = inputs("minecraft:overworld", seed);
        Holder<NoiseGeneratorSettings> settings = overworld.registries().lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key);
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(overworld.biomeSource(), settings);
        RandomState random = RandomState.createForGenerator(overworld.registries().lookupOrThrow(Registries.NOISE), seed, generator,
            LevelHeightAccessor.create(MIN_Y, HEIGHT));
        return new PredictionInputs(seed, overworld.dimension(), generator, random, overworld.registries(), false, overworld.access(), null, null);
    }

    private static TerrainSampler sampler(PredictionInputs inputs, int minY, int height, TableIds ids, boolean plain) {
        TerrainSampler sampler = new TerrainSampler(inputs, minY, height, ids, new Canopies(inputs.seed()));
        sampler.columns().plainAquifers = plain;
        return sampler;
    }

    private static long tileAt(int[] at, int level, int beside) {
        int span = TileKey.span(level);
        return TileKey.of(level, Math.floorDiv(at[0], span) + beside, Math.floorDiv(at[1], span));
    }

    private static void assertSame(TileVoxels expected, TileVoxels made, String where) {
        assertArrayEquals(expected.states, made.states, "blocks of " + where);
        assertArrayEquals(expected.light, made.light, "light of " + where);
        assertArrayEquals(expected.biomes, made.biomes, "biomes of " + where);
    }

    @Test
    void everyLevelHasTheSameLand() {
        Map<String, ResourceKey<Biome>> lands = new LinkedHashMap<>();
        lands.put("plains", Biomes.PLAINS);
        lands.put("mountains", Biomes.JAGGED_PEAKS);
        lands.put("deep ocean", Biomes.DEEP_OCEAN);
        lands.put("dripstone caves", Biomes.DRIPSTONE_CAVES);
        lands.put("swamp", Biomes.SWAMP);
        for (long seed : SEEDS) {
            PredictionInputs inputs = inputs("minecraft:overworld", seed);
            TableIds ids = new TableIds();
            TerrainSampler plain = sampler(inputs, MIN_Y, HEIGHT, ids, true);
            TerrainSampler moved = sampler(inputs, MIN_Y, HEIGHT, ids, false);
            long tiles = 0;
            for (Map.Entry<String, ResourceKey<Biome>> land : lands.entrySet()) {
                int[] at = HiddenWorkTest.findBiome(inputs, land.getValue());
                // Under level 5 nothing is moved, so one seed is enough there.
                for (int level = seed == SEEDS[0] ? 0 : 5; level <= TileKey.MAX_LEVEL; level++) {
                    for (int beside = 0; beside < (level < 5 ? 1 : 2); beside++) {
                        long key = tileAt(at, level, beside);
                        assertSame(plain.sample(key), moved.sample(key), land.getKey() + " " + TileKey.describe(key) + " seed " + seed);
                        tiles += level < 5 ? 0 : 1;
                    }
                }
            }
            assertEquals(tiles, moved.columns().movedAquifers, "every tile from level 5 up by a moved aquifer");
            assertEquals(0, plain.columns().movedAquifers);
        }
        assertFalse(ColumnAquifer.givenUp());
    }

    /** Every block of the columns, those under the ground no voxel shows included, and far from the middle of the world. */
    @Test
    void everyBlockOfTheColumnsIsTheSame() {
        PredictionInputs inputs = inputs("minecraft:overworld", SEEDS[0]);
        TerrainColumns plain = new TerrainColumns(inputs, MIN_Y, HEIGHT);
        TerrainColumns moved = new TerrainColumns(inputs, MIN_Y, HEIGHT);
        plain.plainAquifers = true;
        plain.surfaceSearch = true;
        moved.surfaceSearch = true;
        int[][] origins = {{0, 0}, {-70_016, 130_048}, {5_000_192, -9_999_872}, {-29_990_912, 29_900_800}};
        for (int[] origin : origins) {
            for (int level = 5; level <= TileKey.MAX_LEVEL; level++) {
                plain.sample(origin[0], origin[1], 33, 1 << level);
                moved.sample(origin[0], origin[1], 33, 1 << level);
                for (int index = 0; index < 33 * 33; index++) {
                    String where = "column " + index + " at level " + level + " from " + origin[0] + ", " + origin[1];
                    assertEquals(plain.tops[index], moved.tops[index], "top of " + where);
                    assertArrayEquals(plain.columns[index], moved.columns[index], "blocks of " + where);
                }
            }
        }
        assertEquals(origins.length * 3, moved.movedAquifers);
    }

    @Test
    void otherOverworldsHaveTheSameLand() {
        for (ResourceKey<NoiseGeneratorSettings> key : List.of(NoiseGeneratorSettings.AMPLIFIED, NoiseGeneratorSettings.LARGE_BIOMES)) {
            PredictionInputs inputs = overworldWith(key, SEEDS[0]);
            TableIds ids = new TableIds();
            TerrainSampler plain = sampler(inputs, MIN_Y, HEIGHT, ids, true);
            TerrainSampler moved = sampler(inputs, MIN_Y, HEIGHT, ids, false);
            for (int level = 5; level <= TileKey.MAX_LEVEL; level++) {
                long tile = TileKey.of(level, 2, -3);
                assertSame(plain.sample(tile), moved.sample(tile), key + " " + TileKey.describe(tile));
            }
            assertEquals(3, moved.columns().movedAquifers, key.toString());
        }
    }

    /** The Nether and the End have no aquifers: nothing to move, and the same land. */
    @Test
    void theNetherAndTheEndAreLeftAlone() {
        for (String dimension : List.of("minecraft:the_nether", "minecraft:the_end")) {
            PredictionInputs inputs = inputs(dimension, SEEDS[0]);
            assertTrue(inputs.settings().aquifers().isEmpty(), dimension);
            TableIds ids = new TableIds();
            TerrainSampler plain = sampler(inputs, 0, 256, ids, true);
            TerrainSampler moved = sampler(inputs, 0, 256, ids, false);
            for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
                long tile = TileKey.of(level, 1, -2);
                assertSame(plain.sample(tile), moved.sample(tile), dimension + " " + TileKey.describe(tile));
            }
            assertEquals(0, moved.columns().movedAquifers, dimension);
        }
    }

    /** What lets the aquifer ask for a surface alone that the game works out among others. */
    @Test
    void aPlaceAskedAloneHasTheSameNumberAsInAVolume() {
        for (ResourceKey<NoiseGeneratorSettings> key : List.of(NoiseGeneratorSettings.OVERWORLD, NoiseGeneratorSettings.AMPLIFIED,
            NoiseGeneratorSettings.LARGE_BIOMES)) {
            PredictionInputs inputs = overworldWith(key, SEEDS[1]);
            Aquifer.Config aquifers = inputs.settings().aquifers().orElseThrow();
            Random random = new Random(7);
            for (DensityFunction function : List.of(aquifers.surfaceLevel(), aquifers.exclusion())) {
                assertTrue(ColumnAquifer.sameAskedAlone(function), key.toString());
                DensitySampler.Bound sampler = inputs.randomState().samplersWithContext(SamplerContext.EMPTY_UNCACHED).get(function);
                for (int square = 0; square < 400; square++) {
                    DensityVolume volume = new DensityVolume(7, 1, 7, random.nextInt(-7_000_000, 7_000_000) * 4, 0,
                        random.nextInt(-7_000_000, 7_000_000) * 4, 4, 1, 4);
                    try (ScopedDensityBuffer together = sampler.sampleVolume(volume)) {
                        for (int x = 0; x < 7; x++) {
                            for (int z = 0; z < 7; z++) {
                                float alone = sampler.sampleValue(volume.blockX(x), 0, volume.blockZ(z));
                                assertEquals(Float.floatToIntBits(together.get(volume.indexUnchecked(x, 0, z))), Float.floatToIntBits(alone),
                                    key + " at " + volume.blockX(x) + ", " + volume.blockZ(z));
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void surfacesItCantVouchForKeepThePlainWay() {
        PredictionInputs inputs = inputs("minecraft:overworld", SEEDS[0]);
        Aquifer.Config known = inputs.settings().aquifers().orElseThrow();
        Aquifer.FluidPicker fluids = TerrainColumns.fluidPicker(inputs.generator(), inputs.settings());
        int top = MIN_Y + HEIGHT;
        assertTrue(ColumnAquifer.fits(known, fluids, top));
        var noise = inputs.registries().lookupOrThrow(Registries.NOISE).getOrThrow(Noises.EROSION);
        DensityFunction zero = DensityFunctions.zero();
        DensityFunction uneven = new NoiseFunction(noise, 0.3, 0.0, zero, zero, zero);
        assertTrue(ColumnAquifer.sameAskedAlone(new NoiseFunction(noise, 0.25, 0.0, zero, zero, zero)));
        assertFalse(ColumnAquifer.fits(withSurface(known, uneven), fluids, top), "a noise whose scale rounds");
        assertFalse(ColumnAquifer.fits(withSurface(known, uneven.add(known.surfaceLevel()).clamp(-64.0f, 320.0f)), fluids, top), "one further in");
        assertFalse(ColumnAquifer.fits(withSurface(known, new BlendedNoise(0.25, 0.25, 80.0, 160.0, 8.0).clamp(-64.0f, 320.0f)), fluids, top),
            "a function that isn't known");
        assertFalse(ColumnAquifer.fits(withSurface(known, known.surfaceLevel().mul(4.0f)), fluids, top), "a surface down in the lava");
        assertFalse(ColumnAquifer.fits(withSurface(known, DensityFunctions.constant(Float.POSITIVE_INFINITY)), fluids, top), "one without a highest");
        Aquifer.FluidStatus sky = new Aquifer.FluidStatus(300, Blocks.WATER.defaultBlockState());
        assertFalse(ColumnAquifer.fits(known, (x, y, z) -> y > 200 ? sky : fluids.computeFluid(x, y, z), top), "a second sea over the first");
    }

    private static Aquifer.Config withSurface(Aquifer.Config known, DensityFunction surface) {
        return new Aquifer.Config(known.barrierNoise(), known.fluidLevelFloodednessNoise(), known.fluidLevelSpreadNoise(), known.lavaNoise(),
            known.exclusion(), surface);
    }

    /** The game's aquifer with a field more, as another mod would leave it. */
    @SuppressWarnings("unused")
    private static class OtherAquifer {
        private int minGridX;
        private int minGridZ;
        private Aquifer.FluidStatus[] aquiferCache;
        private long[] aquiferLocationCache;
    }

    @Test
    void anAquiferThatIsntTheGamesIsNotTouched() throws ReflectiveOperationException {
        assertNotNull(ColumnAquifer.PARTS);
        assertNull(ColumnAquifer.Parts.find("net.minecraft.world.level.levelgen.Aquifer$NoSuchAquifer"));
        assertNull(ColumnAquifer.Parts.find(OtherAquifer.class));
        ColumnAquifer.Parts known = ColumnAquifer.PARTS;
        assertGivesUpWithTheSameLand(null);
        assertGivesUpWithTheSameLand(new ColumnAquifer.Parts(OtherAquifer.class, known.gridX(), known.gridZ(), known.statuses(), known.centres(),
            known.surfaces()));
        // Fields of another type than they should be.
        assertGivesUpWithTheSameLand(new ColumnAquifer.Parts(known.owner(), known.centres(), known.gridZ(), known.statuses(), known.centres(),
            known.surfaces()));
    }

    /**
     * An aquifer that moves wrongly without failing: its columns are all taken for lying under open
     * sky, as moving it writes the height it stops looking over instead of where it is.
     */
    @Test
    void columnsThatComeOutDifferentAreNotKept() throws ReflectiveOperationException {
        ColumnAquifer.Parts known = ColumnAquifer.PARTS;
        Field height = known.owner().getDeclaredField("skipSamplingAboveY");
        height.setAccessible(true);
        assertGivesUpWithTheSameLand(new ColumnAquifer.Parts(known.owner(), known.gridX(), height, known.statuses(), known.centres(),
            known.surfaces()));
    }

    private static void assertGivesUpWithTheSameLand(ColumnAquifer.Parts parts) {
        ColumnAquifer.startAgain();
        PredictionInputs inputs = inputs("minecraft:overworld", SEEDS[0]);
        TableIds ids = new TableIds();
        TerrainSampler plain = sampler(inputs, MIN_Y, HEIGHT, ids, true);
        TerrainSampler broken = sampler(inputs, MIN_Y, HEIGHT, ids, false);
        broken.columns().aquiferParts = parts;
        for (int i = 0; i < 2; i++) {
            // Far north, where a place in cells of 16 blocks is a height far under the world.
            long tile = TileKey.of(5, 3 + i, -60);
            assertSame(plain.sample(tile), broken.sample(tile), TileKey.describe(tile));
            assertTrue(ColumnAquifer.givenUp(), "given up by tile " + i);
        }
        assertEquals(0, broken.columns().movedAquifers);
        TerrainSampler another = sampler(inputs, MIN_Y, HEIGHT, ids, false);
        long tile = TileKey.of(6, 3, -3);
        assertSame(plain.sample(tile), another.sample(tile), "another sampler's " + TileKey.describe(tile));
        assertEquals(0, another.columns().movedAquifers, "given up by every sampler");
    }
}
