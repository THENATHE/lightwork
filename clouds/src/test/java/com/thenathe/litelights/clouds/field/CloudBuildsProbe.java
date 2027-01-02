package com.thenathe.litelights.clouds.field;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.management.ThreadMXBean;
import com.thenathe.layeredclouds.CloudCover;
import com.thenathe.layeredclouds.FairClouds;
import com.thenathe.layeredclouds.LayeredBuild;
import com.thenathe.layeredclouds.LayeredBuilder;
import com.thenathe.layeredclouds.LayeredChunks;
import com.thenathe.layeredclouds.LayeredField;
import com.thenathe.layeredclouds.LayeredWeather;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * What the Layered clouds' builds cost as the weather comes and goes, printed when asked for
 * ({@code -Plitelights.clouds.probe=true}): Lightwork's own skies at its own pace and defaults, a build every three seconds
 * and faster while vanilla's weather turns, on three threads. For each part: the builds, how many of their chunks were
 * worked out, how many of those had really changed, the time by the clock and on the processor, and the garbage.
 */
class CloudBuildsProbe {
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final long[] SEEDS = {1234L, 20270101L, 42L};
    private static final float FLOOR = 192.0f;
    private static final int REACH = 8_192;
    private static final double AROUND = REACH + 2_048.0;
    private static final int TICKS = 60;
    private static final int QUICK_TICKS = 25;
    private static final FairClouds FAIR = new FairClouds(100, true, 200, 60, 50, 30).withShapes(FairClouds.Shapes.ONE_NINE);

    @Test
    void costs() {
        assumeTrue(Boolean.getBoolean("litelights.clouds.probe"));
        // Twice, as the first time through is spent on compiling.
        new Play(SEEDS[0], false).run();
        for (long seed : SEEDS) {
            System.out.printf("seed %d%n%-34s%7s%8s%9s%9s%8s%8s%8s%8s%9s%9s%n", seed, "", "builds", "chunks", "sampled", "changed", "meshed",
                "ms", "most ms", "cpu ms", "MB each", "most MB");
            new Play(seed, true).run();
        }
    }

    private static final class Play {
        private final long seed;
        private final boolean prints;
        private final ForkJoinPool pool = new ForkJoinPool(3);
        private final LayeredBuilder builder = new LayeredBuilder(pool);
        private final List<double[]> readings = new ArrayList<>();
        private final List<RegionalStorm> storms = new ArrayList<>();
        private double tick = 1_000_000.0;
        private double x = 100.0;
        private long number;

        Play(long seed, boolean prints) {
            this.seed = seed;
            this.prints = prints;
            Random random = new Random(seed);
            for (int storm = 0; storm < 7; storm++) {
                double radius = 900.0 + random.nextDouble() * 2_200.0;
                storms.add(new RegionalStorm(storm + 1, (random.nextDouble() - 0.5) * 18_000.0, (random.nextDouble() - 0.5) * 18_000.0,
                    tick - random.nextDouble() * 12_000.0, 24_000.0, 0.05 + random.nextDouble() * 0.05, random.nextDouble() * 0.05, radius,
                    1.0 + random.nextDouble(), random.nextDouble() * 3.0, 0.4f + 0.6f * random.nextFloat(), storm % 2 == 0, 260, 0.2, 0.8, 1.0f));
            }
        }

        void run() {
            own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            finish("the first two builds");
            for (int build = 0; build < 20; build++) {
                own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            }
            finish("standing, fair, a minute");
            for (int build = 0; build < 20; build++) {
                x += 2.16 * TICKS;
                own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            }
            finish("elytra, fair, a minute");
            for (int step = 1; step <= 4; step++) {
                for (int build = 0; build < 2; build++) {
                    own(TICKS, 0.0f, 0.0f, CloudCover.everywhere(1.0f - step * 0.1f));
                }
            }
            finish("night falls");
            own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            own(TICKS, 0.0f, 0.0f, CloudCover.ALL);
            readings.clear();
            // As LayeredClouds asks for them: where the deck is heading in five seconds as it closes, as it is while it clears.
            own(QUICK_TICKS, 1.0f, 0.0f, CloudCover.ALL);
            own(QUICK_TICKS, 1.0f, 0.0f, CloudCover.ALL);
            finish("rain closes in");
            for (int build = 0; build < 20; build++) {
                own(TICKS, 1.0f, 0.0f, CloudCover.ALL);
            }
            finish("standing in rain, a minute");
            for (float thunder : new float[] {0.72f, 1.0f, 1.0f}) {
                own(QUICK_TICKS, 1.0f, thunder, CloudCover.ALL);
            }
            finish("thunder builds");
            for (int build = 0; build < 20; build++) {
                own(TICKS, 1.0f, 1.0f, CloudCover.ALL);
            }
            finish("standing in thunder, a minute");
            for (int build = 1; build <= 12; build++) {
                own(QUICK_TICKS, 1.0f, Math.max(0.0f, 1.0f - build * QUICK_TICKS / 300.0f), CloudCover.ALL);
            }
            finish("thunder goes, the rain stays");
            for (int build = 1; build <= 9; build++) {
                own(QUICK_TICKS, Math.max(0.0f, 1.0f - build * QUICK_TICKS / 200.0f), 0.0f, CloudCover.ALL);
            }
            finish("the rain clears");
            regional(TICKS);
            regional(TICKS);
            readings.clear();
            for (int build = 0; build < 20; build++) {
                regional(TICKS);
            }
            finish("storms passing (Almanac), a minute");
            pool.shutdown();
        }

        private void own(int ticks, float rain, float thunder, CloudCover cover) {
            tick += ticks;
            CloudDrift drift = VanillaWeatherSky.windOf(seed);
            build(VanillaWeatherSky.sky(seed, FLOOR, tick, rain, thunder, x, 0.0, AROUND), drift, cover);
        }

        private void regional(int ticks) {
            tick += ticks;
            CloudDrift drift = VanillaWeatherSky.windOf(seed);
            build(RegionalSky.sky(seed, FLOOR, tick, storms, drift, x, 0.0, AROUND), drift, CloudCover.ALL);
        }

        private void build(CloudSky sky, CloudDrift drift, CloudCover cover) {
            LayeredWeather weather = LayeredSkyWeather.of(sky, tick, drift);
            LayeredBuilder.Request request = new LayeredBuilder.Request(LayeredField.skySeed(seed), 4, weather, x - drift.driftX(tick),
                -drift.driftZ(tick), REACH, number++, false, true, FAIR, LayeredChunks.DEFAULT_DETAIL, -120.0, cover);
            long bytes = THREADS.getTotalThreadAllocatedBytes();
            long processor = processorNanos();
            long started = System.nanoTime();
            LayeredBuild built = builder.build(request);
            double millis = (System.nanoTime() - started) / 1.0e6;
            LayeredBuilder.Work work = builder.lastWork();
            readings.add(new double[] {work.chunks(), work.sampled(), work.changed(), work.meshed(), millis, (processorNanos() - processor) / 1.0e6,
                (THREADS.getTotalThreadAllocatedBytes() - bytes) / 1048576.0});
            if (built.changed()) {
                builder.takeBack(built);
            }
        }

        private static long processorNanos() {
            long nanos = THREADS.getCurrentThreadCpuTime();
            for (long thread : THREADS.getAllThreadIds()) {
                var info = THREADS.getThreadInfo(thread);
                if (info != null && info.getThreadName().startsWith("ForkJoinPool")) {
                    nanos += Math.max(0L, THREADS.getThreadCpuTime(thread));
                }
            }
            return nanos;
        }

        private void finish(String name) {
            if (prints) {
                List<Double> averages = new ArrayList<>();
                for (int column = 0; column < 7; column++) {
                    int of = column;
                    averages.add(readings.stream().mapToDouble(reading -> reading[of]).average().orElse(0.0));
                }
                System.out.printf("%-34s%7d%8.0f%9.0f%9.0f%8.0f%8.1f%8.1f%8.1f%9.2f%9.2f%n", name, readings.size(), averages.get(0), averages.get(1),
                    averages.get(2), averages.get(3), averages.get(4), most(4), averages.get(5), averages.get(6), most(6));
            }
            readings.clear();
        }

        private double most(int column) {
            return Collections.max(readings.stream().map(reading -> reading[column]).collect(Collectors.toList()));
        }
    }
}
