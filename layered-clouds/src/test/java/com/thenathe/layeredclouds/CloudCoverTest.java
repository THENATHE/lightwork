package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The cover a caller asks for (since 1.8.0): all of it is the sky as it was, less of it thins the sky, the
 * amounts blend over a map's squares, storms take no notice, and a build samples only the chunks where it changed.
 */
class CloudCoverTest {
    private static final long SEED = LayeredField.skySeed(42L);
    private static final FairClouds FAIR = FairClouds.ONE_FOUR_DEFAULTS;

    @Test
    void anAmountIsTheSameEverywhereAndInRange() {
        assertSame(CloudCover.ALL, CloudCover.everywhere(1.0f));
        assertSame(CloudCover.ALL, CloudCover.everywhere(Float.NaN));
        assertEquals(0.5, CloudCover.everywhere(0.5f).keep(1e6, -3e5));
        assertEquals(0.0, CloudCover.everywhere(-1.0f).keep(0.0, 0.0));
        assertEquals(CloudCover.MOST, CloudCover.everywhere(9.0f).keep(0.0, 0.0));
    }

    @Test
    void aMapBlendsBetweenItsAmounts() {
        CloudCover map = CloudCover.of(1.0f, -100.0, 200.0, 256.0, 2, new float[] {1.0f, 0.5f, 1.0f, 0.5f});
        assertEquals(1.0, map.keep(-5_000.0, 0.0), "its edge goes on outside it");
        assertEquals(0.5, map.keep(5_000.0, 0.0));
        assertEquals(0.75, map.keep(-100.0 + 128.0, 300.0), 1e-9);
        double before = 1.0;
        for (int block = 0; block <= 256; block++) {
            double keep = map.keep(-100.0 + block, 250.0);
            assertTrue(keep <= before && before - keep < 0.01, "jumps at " + block);
            before = keep;
        }
        assertSame(CloudCover.ALL, CloudCover.of(1.0f, 0.0, 0.0, 256.0, 2, new float[] {1.0f, 1.0f, 1.0f, 1.0f}));
        assertEquals(0.5, CloudCover.of(0.5f, 0.0, 0.0, 256.0, 1, new float[] {1.0f}).keep(0.0, 0.0));
    }

    @ParameterizedTest
    @EnumSource(value = FairClouds.Shapes.class, names = {"ONE_FOUR", "ONE_NINE"})
    void lessCoverThinsTheSky(FairClouds.Shapes shapes) {
        FairClouds fair = FAIR.withShapes(shapes);
        double all = boxes(fair, CloudCover.ALL);
        double half = boxes(fair, CloudCover.everywhere(0.5f)) / all;
        double more = boxes(fair, CloudCover.everywhere(1.25f)) / all;
        // Clouds overlap, so with half of them gone more than half of the clouded sky is left.
        assertTrue(half > 0.5 && half < 0.75, "half the cover leaves " + half);
        assertTrue(more > 1.08 && more < 1.4, "a quarter more gives " + more);
        assertEquals(0.0, boxes(fair, CloudCover.everywhere(0.0f)));
    }

    @Test
    void aStormTakesNoNotice() {
        LayeredWeather storm = LayeredFieldTest.storm(0.0, 0.0, 1_500.0, true);
        ChunkKey key = new ChunkKey(0, 0, 0, 0);
        ChunkVoxels all = new ChunkVoxels();
        ChunkVoxels few = new ChunkVoxels();
        field(storm, FAIR, CloudCover.ALL).sample(key, all);
        field(storm, FAIR, CloudCover.everywhere(0.2f)).sample(key, few);
        assertArrayEquals(all.low, few.low);
        assertArrayEquals(all.high, few.high);
    }

    @Test
    void onlyWhereItChangedIsAPlaceDifferent() {
        float[] amounts = new float[64];
        Arrays.fill(amounts, 1.0f);
        amounts[0] = 0.5f;
        CloudCover here = CloudCover.of(1.0f, 0.0, 0.0, 256.0, 8, amounts);
        CloudCover driftedOn = CloudCover.of(1.0f, 64.0, 0.0, 256.0, 8, amounts);
        assertFalse(here.sameOver(driftedOn, 0.0, 0.0, 200.0, 200.0));
        assertTrue(here.sameOver(driftedOn, 700.0, 700.0, 1_000.0, 1_000.0));
        assertTrue(here.sameOver(CloudCover.ALL, 700.0, 700.0, 1_000.0, 1_000.0));
        assertTrue(here.sameOver(CloudCover.of(1.0f, 0.0, 0.0, 256.0, 8, amounts.clone()), 0.0, 0.0, 200.0, 200.0));
        assertFalse(here.sameOver(CloudCover.everywhere(0.75f), 700.0, 700.0, 1_000.0, 1_000.0));
    }

    /** A build after the cover changed is the build a fresh start gives, so no chunk is left with the old cover. */
    @ParameterizedTest
    @EnumSource(value = FairClouds.Shapes.class, names = {"ONE_FOUR", "ONE_NINE"})
    void aBuildAfterAChangeIsAFreshOne(FairClouds.Shapes shapes) {
        FairClouds fair = FAIR.withShapes(shapes);
        float[] amounts = new float[64];
        for (int index = 0; index < amounts.length; index++) {
            amounts[index] = index % 8 < 4 ? 1.0f : 0.5f;
        }
        CloudCover before = CloudCover.of(1.0f, -2_048.0, -2_048.0, 512.0, 8, amounts);
        CloudCover after = CloudCover.of(1.0f, -1_984.0, -2_048.0, 512.0, 8, amounts);
        LayeredBuilder builder = new LayeredBuilder(ForkJoinPool.commonPool());
        assertTrue(builder.build(request(fair, 1, true, before)).faceCount() > 0);
        assertFalse(builder.build(request(fair, 2, false, before)).changed(), "the same cover changes nothing");
        assertTrue(builder.build(request(fair, 3, false, after)).changed());
        // The build after a change is meshed plainly again.
        LayeredBuild settled = builder.build(request(fair, 4, false, after));
        LayeredBuild fresh = new LayeredBuilder(ForkJoinPool.commonPool()).build(request(fair, 1, true, after));
        assertArrayEquals(fresh.faces(), settled.faces());
    }

    private static LayeredBuilder.Request request(FairClouds fair, long number, boolean afresh, CloudCover cover) {
        return new LayeredBuilder.Request(SEED, 4, LayeredWeather.CLEAR, 0.0, 0.0, 2_000.0, number, afresh, false, fair,
            LayeredChunks.DEFAULT_DETAIL, Double.NaN, cover);
    }

    private static LayeredField field(LayeredWeather weather, FairClouds fair, CloudCover cover) {
        return new LayeredField(SEED, 4, weather, new LayeredBodies(), 1, fair, HorizonThinning.NONE, cover);
    }

    /** How many columns of the low level hold cloud, over a few kilometres. */
    private static double boxes(FairClouds fair, CloudCover cover) {
        LayeredField field = field(LayeredWeather.CLEAR, fair, cover);
        long clouded = 0;
        ChunkVoxels chunk = new ChunkVoxels();
        for (int chunkZ = -10; chunkZ < 10; chunkZ++) {
            for (int chunkX = -10; chunkX < 10; chunkX++) {
                field.sample(new ChunkKey(0, 0, chunkX, chunkZ), chunk);
                for (int z = 0; z < ChunkKey.CELLS; z++) {
                    for (int x = 0; x < ChunkKey.CELLS; x++) {
                        int index = ChunkVoxels.index(x, z);
                        clouded += (chunk.low[index] | chunk.high[index]) != 0L ? 1 : 0;
                    }
                }
            }
        }
        return clouded;
    }
}
