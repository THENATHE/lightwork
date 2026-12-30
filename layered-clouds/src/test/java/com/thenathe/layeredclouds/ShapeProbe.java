package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 1.4.0's rounded shapes against 1.9.0's puffed ones in numbers, printed when asked for ({@code -Playeredclouds.probe=true}):
 * each kind of cloud's {@link ShapeStatistics} and how long one takes to make, and the sky each setting covers.
 */
class ShapeProbe {
    private static final int CLOUDS = 200;
    private static final int WARMING_UP = 3;
    private static final int SQUARES = 400;
    private static final FairClouds TODAY = FairClouds.ONE_FOUR_DEFAULTS;

    @Test
    void shapes() {
        assumeTrue(Boolean.getBoolean("layeredclouds.probe"));
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            for (FairClouds fair : List.of(TODAY, FairClouds.ONE_NINE_DEFAULTS)) {
                List<ShapeStatistics> readings = kind.bodies(fair, CLOUDS).stream().map(ShapeStatistics::of).toList();
                System.out.printf("%s %s: %.0f µs, %s%n", kind, fair.shapes(), microsToMake(kind, fair), ShapeStatistics.line(readings));
            }
        }
    }

    @Test
    void forms() {
        assumeTrue(Boolean.getBoolean("layeredclouds.probe"));
        for (PuffForm form : PuffForm.values()) {
            if (form != PuffForm.STORM) {
                List<ShapeStatistics> readings = ShapeStatistics.ofForm(form, CLOUDS).stream().map(ShapeStatistics::of).toList();
                System.out.printf("%s, %.0f %% of its kind: %s%n", form, 100 * form.share, ShapeStatistics.line(readings));
            }
        }
    }

    @Test
    void flatClouds() {
        assumeTrue(Boolean.getBoolean("layeredclouds.probe"));
        for (int grid = 0; grid <= 1; grid++) {
            for (FairClouds fair : List.of(TODAY, FairClouds.ONE_NINE_DEFAULTS)) {
                List<ShapeStatistics> readings = ShapeStatistics.flatClouds(fair, grid, CLOUDS).stream().map(ShapeStatistics::of).toList();
                System.out.printf("flat clouds of level %d %s: %s%n", grid + 1, fair.shapes(), ShapeStatistics.line(readings));
            }
        }
    }

    /** How long one cloud of a kind takes to make, the middle of {@link #CLOUDS}, once the JIT has seen a few hundred. */
    private static double microsToMake(ShapeStatistics.Kind kind, FairClouds fair) {
        for (int time = 0; time < WARMING_UP; time++) {
            kind.bodies(fair, CLOUDS);
        }
        double[] micros = new double[CLOUDS];
        int made = 0;
        for (int seed = 0; made < CLOUDS; seed++) {
            long started = System.nanoTime();
            LayeredBodies.Body body = kind.body(fair, seed);
            if (body != null) {
                micros[made++] = (System.nanoTime() - started) / 1_000.0;
            }
        }
        Arrays.sort(micros);
        return micros[CLOUDS / 2];
    }

    @Test
    void covers() {
        assumeTrue(Boolean.getBoolean("layeredclouds.probe"));
        Map<String, FairClouds> settings = new LinkedHashMap<>();
        settings.put("the defaults", TODAY);
        for (int density : new int[] {10, 25, 50, 75}) {
            settings.put("density " + density, TODAY.withDensity(density));
        }
        settings.put("density not shared", TODAY.withShareDensity(false));
        for (int largest : new int[] {FairClouds.LEAST_LARGEST, 100, 150, FairClouds.MOST_LARGEST}) {
            settings.put("largest " + largest, TODAY.withLargest(largest));
        }
        settings.put("variation 0", TODAY.withVariation(0));
        settings.put("variation 100", TODAY.withVariation(FairClouds.MOST_VARIATION));
        settings.put("tall 0", TODAY.withTall(0));
        settings.put("tall at its most", TODAY.withTall(FairClouds.MOST_TALL));
        settings.put("no clear patches", TODAY.withClearPatches(0));
        settings.put("clear patches at their most", TODAY.withClearPatches(FairClouds.MOST_CLEAR_PATCHES));
        settings.forEach((name, fair) -> print(name, fair, LayeredLevels.MOST_LEVELS, LayeredWeather.CLEAR));
        for (int levels = 1; levels < LayeredLevels.MOST_LEVELS; levels++) {
            print(levels + " levels", TODAY, levels, LayeredWeather.CLEAR);
        }
        for (float overcast : new float[] {0.25f, 0.5f, 0.75f}) {
            print("overcast " + overcast, TODAY, LayeredLevels.MOST_LEVELS, LayeredWeather.of(overcast, overcast, List.of()));
        }
    }

    private static void print(String name, FairClouds today, int levels, LayeredWeather weather) {
        SkyCover before = SkyCover.of(today, levels, weather, SQUARES);
        SkyCover after = SkyCover.of(today.withShapes(FairClouds.Shapes.ONE_NINE), levels, weather, SQUARES);
        System.out.printf("%s: sky %.1f to %.1f %%, low %.1f to %.1f %%, middle %.1f to %.1f %%%n", name, 100 * before.anyLevel(),
            100 * after.anyLevel(), 100 * before.level(0), 100 * after.level(0), 100 * before.level(1), 100 * after.level(1));
    }
}
