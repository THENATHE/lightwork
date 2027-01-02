package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** What the builder uses again from build to build never shows: not in the next build, nor in one handed out before. */
class BuilderReuseTest {
    private static final ForkJoinPool POOL = new ForkJoinPool(3);
    private static final double REACH = 3_000.0;

    private final LayeredBuilder builder = new LayeredBuilder(POOL);
    private long number;

    @AfterAll
    static void endWorkers() {
        POOL.shutdown();
    }

    @ParameterizedTest
    @EnumSource(value = FairClouds.Shapes.class, names = {"ONE_ONE", "ONE_FOUR", "ONE_NINE"})
    void aBuilderThatHasSeenOtherSkiesGivesTheSameSkyAsANewOne(FairClouds.Shapes shapes) {
        FairClouds fair = FairClouds.ONE_NINE_DEFAULTS.withShapes(shapes);
        for (int step = 0; step < 4; step++) {
            builder.takeBack(build(builder, LayeredFieldTest.storm(step * 300.0, 200.0, 1_200.0, true), step * 400.0, fair));
            builder.takeBack(build(builder, LayeredWeather.of(step / 4.0f, 0.5f, List.of()), -step * 400.0, fair));
        }
        LayeredWeather weather = LayeredFieldTest.storm(900.0, -300.0, 900.0, true);
        // One build shows the change to it, the next is plain again.
        build(builder, weather, 120.0, fair);
        LayeredBuild used = build(builder, weather, 120.0, fair);
        LayeredBuild afresh = build(new LayeredBuilder(POOL), weather, 120.0, fair);
        assertSameSky(afresh, used);
    }

    @Test
    void aBuildHandedOutKeepsItsCloudsWhateverIsBuiltAfterIt() {
        LayeredBuild first = build(builder, LayeredWeather.CLEAR, 0.0, FairClouds.ONE_NINE_DEFAULTS);
        int[] faces = first.faces().clone();
        byte[] light = first.shadow().light().clone();
        Map<ChunkKey, long[]> boxes = new HashMap<>();
        first.nearLow().forEach((key, voxels) -> boxes.put(key, voxels.low.clone()));
        for (int step = 1; step <= 6; step++) {
            build(builder, LayeredWeather.of(step / 6.0f, 1.0f, List.of()), step * 300.0, FairClouds.ONE_NINE_DEFAULTS);
        }
        assertArrayEquals(faces, first.faces());
        assertArrayEquals(light, first.shadow().light());
        first.nearLow().forEach((key, voxels) -> assertArrayEquals(boxes.get(key), voxels.low));
    }

    @Test
    void buildsThatChangeNothingShareTheListsOfTheOneBefore() {
        LayeredBuild first = build(builder, LayeredWeather.CLEAR, 0.0, FairClouds.ONE_NINE_DEFAULTS);
        LayeredBuild second = build(builder, LayeredWeather.CLEAR, 0.5, FairClouds.ONE_NINE_DEFAULTS);
        assertFalse(second.changed());
        assertSame(first.faces(), second.faces());
        assertSame(first.shadow(), second.shadow());
        assertEquals(0.5, second.cameraX());

        LayeredBuild rain = build(builder, LayeredWeather.of(1.0f, 1.0f, List.of()), 0.5, FairClouds.ONE_NINE_DEFAULTS);
        assertTrue(rain.changed());
        assertNotSame(first.faces(), rain.faces());
    }

    @Test
    void aListHandedBackIsWrittenIntoAgain() {
        LayeredWeather rain = LayeredWeather.of(1.0f, 1.0f, List.of());
        builder.takeBack(build(builder, rain, 0.0, FairClouds.ONE_NINE_DEFAULTS));
        LayeredBuild roomy = build(builder, LayeredWeather.CLEAR, 0.0, FairClouds.ONE_NINE_DEFAULTS);
        builder.takeBack(roomy);
        LayeredBuild plain = build(builder, LayeredWeather.CLEAR, 0.0, FairClouds.ONE_NINE_DEFAULTS);
        assertSame(roomy.faces(), plain.faces());
        assertSameSky(build(new LayeredBuilder(POOL), LayeredWeather.CLEAR, 0.0, FairClouds.ONE_NINE_DEFAULTS), plain);
    }

    @Test
    void theShadowMapHasTheColumnOverTheMiddleOfEachTexel() {
        LayeredBuild build = build(builder, LayeredFieldTest.storm(600.0, 400.0, 1_500.0, true), 1_000.0, FairClouds.ONE_NINE_DEFAULTS);
        LayeredBuild.ShadowMap map = build.shadow();
        int cell = LayeredLevels.grid(0).cell();
        int checked = 0;
        for (int z = 0; z < LayeredBuild.ShadowMap.SIZE; z++) {
            for (int x = 0; x < LayeredBuild.ShadowMap.SIZE; x++) {
                int cellX = Math.floorDiv(map.cornerX() + x * LayeredBuild.ShadowMap.TEXEL + LayeredBuild.ShadowMap.TEXEL / 2, cell);
                int cellZ = Math.floorDiv(map.cornerZ() + z * LayeredBuild.ShadowMap.TEXEL + LayeredBuild.ShadowMap.TEXEL / 2, cell);
                ChunkVoxels voxels = build.nearLow().get(
                    new ChunkKey(0, 0, Math.floorDiv(cellX, ChunkKey.CELLS), Math.floorDiv(cellZ, ChunkKey.CELLS)));
                if (voxels != null) {
                    int index = ChunkVoxels.index(Math.floorMod(cellX, ChunkKey.CELLS), Math.floorMod(cellZ, ChunkKey.CELLS));
                    int steps = Long.bitCount(voxels.low[index]) + Long.bitCount(voxels.high[index]);
                    assertEquals(Math.round(Math.exp(-steps * LayeredLevels.STEP * 0.12) * 255.0), map.light()[x + z * LayeredBuild.ShadowMap.SIZE] & 0xFF);
                    checked++;
                }
            }
        }
        assertTrue(checked > 20_000, "only " + checked + " texels under full-size boxes");
    }

    @Test
    void aStillSkyLeavesLittleToCleanUp() {
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int warmUp = 0; warmUp < 20; warmUp++) {
            build(builder, LayeredWeather.CLEAR, warmUp * 0.1, FairClouds.ONE_NINE_DEFAULTS);
        }
        long before = threads.getTotalThreadAllocatedBytes();
        for (int still = 0; still < 10; still++) {
            build(builder, LayeredWeather.CLEAR, 2.0 + still * 0.1, FairClouds.ONE_NINE_DEFAULTS);
        }
        long each = (threads.getTotalThreadAllocatedBytes() - before) / 10L;
        assertTrue(each < 2L << 20, "a build that changed nothing made " + each / 1024L + " KB");
    }

    @Test
    void theMapHoldsWhatAHashMapDoes() {
        LongIntMap map = new LongIntMap();
        Random random = new Random(4L);
        for (int filling = 0; filling < 50; filling++) {
            map.clear();
            Map<Long, Integer> expected = new HashMap<>();
            int entries = random.nextInt(2_000);
            for (int entry = 0; entry < entries; entry++) {
                long key = random.nextInt(3_000) * 0x1_0000_0001L;
                map.put(key, entry);
                expected.put(key, entry);
            }
            for (long key = 0L; key < 3_000L; key++) {
                assertEquals(expected.getOrDefault(key * 0x1_0000_0001L, LongIntMap.NONE), map.get(key * 0x1_0000_0001L));
            }
        }
    }

    private LayeredBuild build(LayeredBuilder by, LayeredWeather weather, double x, FairClouds fair) {
        return by.build(new LayeredBuilder.Request(5L, 4, weather, x, 0.0, REACH, number++, false, true, fair, LayeredChunks.DEFAULT_DETAIL, -80.0));
    }

    private static void assertSameSky(LayeredBuild expected, LayeredBuild actual) {
        assertEquals(expected.chunks(), actual.chunks());
        int words = expected.faceCount() * LayeredFaces.WORDS;
        assertArrayEquals(Arrays.copyOf(expected.faces(), words), Arrays.copyOf(actual.faces(), words));
        assertArrayEquals(expected.shadow().light(), actual.shadow().light());
        assertEquals(expected.nearLow().keySet(), actual.nearLow().keySet());
        expected.nearLow().forEach((key, voxels) -> assertTrue(voxels.sameAs(actual.nearLow().get(key)), () -> "the boxes of " + key));
        expected.nearUpper().forEach((key, voxels) -> assertTrue(voxels.sameAs(actual.nearUpper().get(key)), () -> "the boxes of " + key));
    }
}
