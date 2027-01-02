package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** A build that only works out the chunks the weather changed gives the sky that working out all of them would, face for face. */
class PartialBuildsTest {
    private static final ForkJoinPool POOL = new ForkJoinPool(3);
    private static final double REACH = 4_000.0;
    private static final int LEVELS = 4;
    private static final long SEED = 5L;
    /** How many random skies are gone through for each kind of cloud. Twelve of them passed for 1.11.0. */
    private static final int SKIES = 2;

    @AfterAll
    static void endWorkers() {
        POOL.shutdown();
    }

    /** Skies that go on from one another as a game's do, or jump: everything a build is asked for changes now and then. */
    private static final class RandomSky {
        final Random random;
        final List<LayeredWeather.StormArea> storms = new ArrayList<>();
        float overcast;
        float strength = 0.35f;
        double wind = 2.0;
        double x = 300.0;
        double height = -120.0;
        CloudCover cover = CloudCover.ALL;

        RandomSky(long seed) {
            random = new Random(seed);
        }

        void goOn() {
            // Creeping, as storms do from one build to the next, and growing or shrinking a little.
            storms.replaceAll(storm -> new LayeredWeather.StormArea(storm.id(), storm.centreX() + random.nextDouble(-6.0, 6.0),
                storm.centreZ() + random.nextDouble(-6.0, 6.0), storm.angle(), storm.longAxis() * random.nextDouble(0.998, 1.003), storm.shortAxis(),
                storm.inner(), storm.outer(), storm.amount(), storm.strength(), storm.thunder(), storm.lobes()));
            switch (random.nextInt(14)) {
                case 0, 1 -> storms.add(storm());
                case 2 -> storms.clear();
                case 3 -> overcast = random.nextInt(3) * 0.485f;
                case 4 -> strength = 0.35f + 0.15f * random.nextInt(4);
                case 5 -> wind += random.nextDouble(0.5);
                case 6 -> x += random.nextDouble(-400.0, 400.0);
                case 7 -> cover = CloudCover.everywhere(0.5f + 0.25f * random.nextInt(3));
                case 8 -> height = random.nextInt(-130, 60);
                default -> {
                    // Nothing but the creeping: what most builds under a storm are for.
                }
            }
        }

        private LayeredWeather.StormArea storm() {
            double size = random.nextDouble(300.0, 3_000.0);
            List<LayeredWeather.Lobe> lobes = random.nextInt(3) > 0 ? List.of()
                : List.of(new LayeredWeather.Lobe(0.0, 0.0, 0.9), new LayeredWeather.Lobe(0.7, -0.2, 0.5));
            return new LayeredWeather.StormArea(random.nextLong(), random.nextDouble(-4_000.0, 4_000.0), random.nextDouble(-4_000.0, 4_000.0),
                random.nextDouble(6.0), size * random.nextDouble(1.0, 1.8), size, random.nextDouble(0.3, 1.0), 1.0 + 0.12 * random.nextInt(2),
                random.nextBoolean() ? 1.0f : random.nextFloat(), random.nextFloat(), random.nextBoolean(), lobes);
        }

        LayeredWeather weather() {
            return LayeredWeather.of(overcast, strength, storms).withWind(Math.cos(wind), Math.sin(wind));
        }

        LayeredBuilder.Request request(FairClouds fair, long number) {
            return new LayeredBuilder.Request(SEED, LEVELS, weather(), x, 0.0, REACH, number, false, true, fair, LayeredChunks.DEFAULT_DETAIL, height,
                cover);
        }
    }

    @ParameterizedTest
    @EnumSource(value = FairClouds.Shapes.class, names = {"ONE_ONE", "ONE_FOUR", "ONE_NINE"})
    void everyBuildIsTheOneThatSamplesEverything(FairClouds.Shapes shapes) {
        FairClouds fair = FairClouds.ONE_NINE_DEFAULTS.withShapes(shapes);
        int sampled = 0;
        int all = 0;
        for (long seed = 1L; seed <= SKIES; seed++) {
            RandomSky sky = new RandomSky(seed);
            LayeredBuilder parts = new LayeredBuilder(POOL);
            LayeredBuilder whole = new LayeredBuilder(POOL, true);
            long number = 0L;
            for (; number < 40L; number++) {
                sky.goOn();
                LayeredBuilder.Request request = sky.request(fair, number);
                LayeredBuild expected = whole.build(request);
                LayeredBuild actual = parts.build(request);
                String where = "sky " + seed + ", build " + number;
                assertSame(expected, actual, where);
                assertEquals(expected.changed(), actual.changed(), where);
                sampled += parts.lastWork().sampled();
                all += whole.lastWork().sampled();
            }
            // Once the far chunks have had their turn as well, it is the sky a builder that never saw another makes.
            LayeredBuild settled = null;
            for (int again = 0; again <= LayeredBuilder.FAR_EVERY + 1; again++) {
                settled = parts.build(sky.request(fair, number++));
            }
            assertSame(new LayeredBuilder(POOL).build(sky.request(fair, number)), settled, "sky " + seed + ", settled");
        }
        assertTrue(sampled < all * 0.75, sampled + " chunks worked out instead of " + all);
    }

    /** Straight from the field, at every step: near chunks never wait, whatever it was that changed. */
    @Test
    void nearChunksAreAlwaysAsTheFieldHasThem() {
        FairClouds fair = FairClouds.ONE_NINE_DEFAULTS;
        RandomSky sky = new RandomSky(77L);
        LayeredBuilder builder = new LayeredBuilder(POOL);
        for (long number = 0L; number < 40L; number++) {
            sky.goOn();
            LayeredBuilder.Request request = sky.request(fair, number);
            LayeredBuild build = builder.build(request);
            LayeredField field = new LayeredField(SEED, LEVELS, request.weather(), new LayeredBodies(), number, fair,
                HorizonThinning.from(request.cameraX(), request.cameraZ(), request.cameraHeight()), request.cover());
            long at = number;
            build.nearLow().entrySet().parallelStream().forEach(chunk -> assertAsSampled(field, chunk.getKey(), chunk.getValue(), at));
            build.nearUpper().entrySet().parallelStream().forEach(chunk -> assertAsSampled(field, chunk.getKey(), chunk.getValue(), at));
        }
    }

    private static void assertAsSampled(LayeredField field, ChunkKey key, ChunkVoxels voxels, long number) {
        ChunkVoxels sampled = new ChunkVoxels();
        field.sample(key, sampled);
        assertTrue(sampled.sameAs(voxels), () -> key + " in build " + number);
    }

    @Test
    void aStormThatCreepsOverTheSkyLeavesMostChunksAlone() {
        LayeredBuilder builder = new LayeredBuilder(POOL);
        int sampled = 0;
        for (int number = 0; number < 12; number++) {
            LayeredWeather.StormArea core = new LayeredWeather.StormArea(3L, number * 2.0, 500.0, 0.4, 5_000.0, 3_500.0, 0.5, 1.0, 1.0f, 0.7f, false,
                List.of());
            LayeredWeather rain = LayeredWeather.of(0.97f, 0.35f, List.of(core));
            builder.build(new LayeredBuilder.Request(SEED, LEVELS, rain, 0.0, 0.0, 8_192.0, number, false, true, FairClouds.ONE_NINE_DEFAULTS));
            sampled += number >= 2 ? builder.lastWork().sampled() : 0;
        }
        int chunks = builder.lastWork().chunks();
        assertTrue(sampled / 10 < chunks / 2, sampled / 10 + " of " + chunks + " chunks worked out in each build");
    }

    /** What touches everything is worked out once, and isn't again while it stays. */
    @Test
    void anOvercastClosingInIsWorkedOutOnce() {
        LayeredBuilder builder = new LayeredBuilder(POOL);
        List<LayeredBuilder.Work> works = new ArrayList<>();
        for (int number = 0; number < 5; number++) {
            LayeredWeather weather = number == 0 ? LayeredWeather.CLEAR : LayeredWeather.of(0.97f, 0.35f, List.of());
            builder.build(new LayeredBuilder.Request(SEED, LEVELS, weather, 0.0, 0.0, REACH, number, false, true, FairClouds.ONE_NINE_DEFAULTS));
            works.add(builder.lastWork());
        }
        assertEquals(works.get(1).chunks(), works.get(1).sampled());
        assertEquals(0, works.get(2).sampled());
        assertEquals(0, works.get(3).meshed());
    }

    /** A thunderstorm closing over rain darkens the whole deck, where no storm stands as well: it used to stay as light as it was. */
    @Test
    void aDarkerOvercastReachesEveryChunkAndMakesNoBodyAgain() {
        LayeredBuilder builder = new LayeredBuilder(POOL);
        for (int number = 0; number < 2; number++) {
            builder.build(overcast(0.35f, number));
        }
        int bodies = builder.bodiesKept();
        LayeredBuild darker = builder.build(overcast(0.6f, 2));
        assertTrue(darker.changed());
        assertEquals(bodies, builder.bodiesKept());
        assertSame(new LayeredBuilder(POOL).build(overcast(0.6f, 3)), darker, "the darker sky");
        assertFalse(builder.build(overcast(0.6f, 3)).changed(), "nothing is left to fade");
    }

    private static LayeredBuilder.Request overcast(float strength, long number) {
        return new LayeredBuilder.Request(SEED, LEVELS, LayeredWeather.of(0.97f, strength, List.of()), 0.0, 0.0, REACH, number, false, true,
            FairClouds.ONE_NINE_DEFAULTS);
    }

    @Test
    void aRectanglesSpanHoldsAllOfItsWeather() {
        RandomSky sky = new RandomSky(9L);
        LayeredWeather.Sample sample = new LayeredWeather.Sample();
        int even = 0;
        for (int round = 0; round < 3_000; round++) {
            if (round % 10 == 0) {
                sky.goOn();
            }
            LayeredWeather weather = sky.weather();
            double x = sky.random.nextDouble(-6_000.0, 6_000.0);
            double z = sky.random.nextDouble(-6_000.0, 6_000.0);
            double width = Math.scalb(40.0, sky.random.nextInt(8));
            LayeredWeather.Span span = weather.over(x, z, x + width, z + width);
            for (int point = 0; point < 60; point++) {
                weather.sample(x + sky.random.nextDouble() * width, z + sky.random.nextDouble() * width, sample);
                assertTrue(span.leastDeck <= sample.deck && sample.deck <= span.mostDeck, () -> "deck " + sample.deck);
                assertTrue(span.leastStorm <= sample.storm && sample.storm <= span.mostStorm, () -> "storm " + sample.storm);
            }
            even += span.evenDeck() && span.evenStorm() && !weather.within(x, z, x + width, z + width).sameOvercast(LayeredWeather.CLEAR) ? 1 : 0;
        }
        assertTrue(even > 300, "only " + even + " rectangles under an even overcast");
    }

    @Test
    void anEvenShareIsWhatASearchOfTheWholeTableGives() {
        Random random = new Random(3L);
        for (int octaves = 1; octaves <= LayeredNoise.MOST_OCTAVES; octaves++) {
            float[] table = LayeredNoise.evenShares(octaves);
            for (float value : table) {
                for (float near : new float[] {Math.nextDown(value), value, Math.nextUp(value)}) {
                    assertEquals(searched(table, near), LayeredNoise.evenShare(near, octaves));
                }
            }
            for (int draw = 0; draw < 20_000; draw++) {
                double raw = random.nextDouble();
                assertEquals(searched(table, raw), LayeredNoise.evenShare(raw, octaves));
            }
            assertEquals(searched(table, 0.0), LayeredNoise.evenShare(0.0, octaves));
            assertEquals(searched(table, 1.0), LayeredNoise.evenShare(1.0, octaves));
        }
    }

    private static double searched(float[] table, double raw) {
        int index = Arrays.binarySearch(table, (float) raw);
        int last = table.length - 1;
        if (index >= 0) {
            return index / (double) last;
        }
        int above = -index - 1;
        if (above == 0 || above > last) {
            return above == 0 ? 0.0 : 1.0;
        }
        return (above - 1 + (raw - table[above - 1]) / (table[above] - table[above - 1])) / last;
    }

    private static void assertSame(LayeredBuild expected, LayeredBuild actual, String where) {
        for (int index = 0; index < Math.min(expected.chunks().size(), actual.chunks().size()); index++) {
            assertEquals(expected.chunks().get(index), actual.chunks().get(index), where);
        }
        assertEquals(expected.chunks().size(), actual.chunks().size(), where);
        int words = expected.faceCount() * LayeredFaces.WORDS;
        assertArrayEquals(Arrays.copyOf(expected.faces(), words), Arrays.copyOf(actual.faces(), words), where);
        assertArrayEquals(expected.shadow().light(), actual.shadow().light(), where);
        assertEquals(expected.nearLow().keySet(), actual.nearLow().keySet(), where);
        expected.nearLow().forEach((key, voxels) -> assertTrue(voxels.sameAs(actual.nearLow().get(key)), () -> where + ", the boxes of " + key));
        expected.nearUpper().forEach((key, voxels) -> assertTrue(voxels.sameAs(actual.nearUpper().get(key)), () -> where + ", the boxes of " + key));
    }
}
