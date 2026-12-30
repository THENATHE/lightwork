package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * 1.9.0's puffed shapes ({@link FairClouds.Shapes#ONE_NINE}): the typical cloud is no single dome, no blob without bays, not
 * flat underneath and has no broad upright walls; every cloud is one piece; the sky is as cloudy as the rounded shapes'
 * whatever the settings; chunks agree; storms follow the wind; and the questions a build answers hold for columns with
 * several runs of cloud. Its fair-weather bodies take many forms ({@link PuffForm}), a storm's shapes among them.
 */
class PuffedShapesTest {
    private static final long SEED = LayeredField.skySeed(42L);
    private static final FairClouds ROUNDED = FairClouds.ONE_FOUR_DEFAULTS;
    private static final FairClouds PUFFED = FairClouds.ONE_NINE_DEFAULTS;
    private static final int CLOUDS = 200;
    private static final int CELL = LayeredLevels.grid(0).cell();
    private static final Map<ShapeStatistics.Kind, List<ShapeStatistics>> READINGS = new EnumMap<>(ShapeStatistics.Kind.class);

    private static synchronized List<ShapeStatistics> readings(ShapeStatistics.Kind kind) {
        return READINGS.computeIfAbsent(kind, each -> each.bodies(PUFFED, CLOUDS).stream().map(ShapeStatistics::of).toList());
    }

    @Test
    void everyCloudIsOnePiece() {
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            for (ShapeStatistics cloud : readings(kind)) {
                assertEquals(1, cloud.pieces(), kind + " " + cloud);
            }
        }
        // At the sizes' ends too, where puffs are smallest and furthest apart.
        for (FairClouds fair : List.of(PUFFED.withLargest(FairClouds.LEAST_LARGEST).withVariation(FairClouds.MOST_VARIATION),
            PUFFED.withLargest(FairClouds.MOST_LARGEST).withVariation(FairClouds.MOST_VARIATION))) {
            for (ShapeStatistics.Kind kind : List.of(ShapeStatistics.Kind.CLUMP, ShapeStatistics.Kind.MIDDLING, ShapeStatistics.Kind.TALL)) {
                for (LayeredBodies.Body body : kind.bodies(fair, 60)) {
                    assertEquals(1, ShapeStatistics.pieces(body), kind + " at largest " + fair.largest());
                }
            }
        }
    }

    @Test
    void theTypicalCloudIsNoSingleDome() {
        assertTrue(oneHeaded(ShapeStatistics.Kind.TALL) < 0.35, "tall clouds with one head: " + oneHeaded(ShapeStatistics.Kind.TALL));
        assertTrue(oneHeaded(ShapeStatistics.Kind.RAIN_STORM) < 0.35);
        assertTrue(oneHeaded(ShapeStatistics.Kind.THUNDERSTORM) < 0.35);
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            double widest = ShapeStatistics.median(readings(kind), ShapeStatistics::widestAt);
            assertTrue(widest > 0.1, kind + " is widest at its very bottom: " + widest);
        }
    }

    private static double oneHeaded(ShapeStatistics.Kind kind) {
        return ShapeStatistics.share(readings(kind), cloud -> cloud.summits() == 1);
    }

    @Test
    void everyFormTakesItsShareAndIsOnePiece() {
        Map<PuffForm, Integer> drawn = new EnumMap<>(PuffForm.class);
        int draws = 20_000;
        for (PuffForm.Kind kind : PuffForm.Kind.values()) {
            for (int seed = 0; seed < draws; seed++) {
                drawn.merge(PuffForm.of(kind, LayeredNoise.hash(SEED, seed), LayeredLevels.topSteps(4)), 1, Integer::sum);
            }
        }
        for (PuffForm form : PuffForm.values()) {
            assertEquals(form.share, drawn.get(form) / (double) draws, 0.02, form + "'s share");
            if (form != PuffForm.STORM) {
                for (LayeredBodies.Body cloud : ShapeStatistics.ofForm(form, 60)) {
                    assertEquals(1, ShapeStatistics.pieces(cloud), form + " in one piece");
                }
            }
        }
    }

    @Test
    void middlingFormsWithHeadsOfTheirOwnShowThem() {
        for (PuffForm form : List.of(PuffForm.TWINS, PuffForm.TURRETS)) {
            assertTrue(ShapeStatistics.share(readings(form), cloud -> cloud.summits() > 1) > 0.55, form + "s show several heads");
        }
    }

    @Test
    void aStormsShapesStandInFairWeatherAndStayDry() {
        double heap = ShapeStatistics.median(readings(PuffForm.TALL_HEAP), ShapeStatistics::steps);
        for (PuffForm form : PuffForm.values()) {
            if (!form.great()) {
                continue;
            }
            assertTrue(ShapeStatistics.median(readings(form), ShapeStatistics::steps) > 1.3 * heap, form + " towers over a plain tall heap");
            for (LayeredBodies.Body cloud : ShapeStatistics.ofForm(form, 60)) {
                assertEquals(0, cloud.storm(), form + " is as bright as any fair-weather cloud");
            }
        }
        assertTrue(ShapeStatistics.median(readings(PuffForm.DRY_ANVIL), ShapeStatistics::openAir) > 0.2, "an anvil has open air under it");
        // With one or two levels there is no room to tower in.
        for (int seed = 0; seed < 200; seed++) {
            assertFalse(PuffForm.of(PuffForm.Kind.TALL, LayeredNoise.hash(SEED, seed), LayeredLevels.topSteps(2)).great());
        }
    }

    private static List<ShapeStatistics> readings(PuffForm form) {
        return ShapeStatistics.ofForm(form, 100).stream().map(ShapeStatistics::of).toList();
    }

    @Test
    void mostSkiesHaveAGreatCloudOrTwoInView() {
        double inView = 1_500.0;
        int skies = 60;
        int with = 0;
        int clouds = 0;
        for (int sky = 0; sky < skies; sky++) {
            int great = greatCloudsWithin(inView, LayeredField.skySeed(sky));
            with += great > 0 ? 1 : 0;
            clouds += great;
        }
        assertTrue(with > skies * 0.65, "a great cloud within " + inView + " blocks in " + with + " of " + skies + " skies");
        assertEquals(1.6, clouds / (double) skies, 0.7, "great clouds in view");
    }

    /** How many great clouds stand within a distance of the sky's middle in clear weather, each checked to keep its shape in the wind. */
    private static int greatCloudsWithin(double distance, long seed) {
        LayeredBodies bodies = new LayeredBodies();
        LayeredBodies windy = new LayeredBodies();
        LayeredField field = new LayeredField(seed, 4, LayeredWeather.CLEAR, bodies, 1, PUFFED);
        LayeredWeather.Sample scratch = new LayeredWeather.Sample();
        FairAmounts amounts = FairAmounts.of(PUFFED, 4);
        ClearPatches clear = ClearPatches.of(seed, PUFFED);
        LayeredBodies.Crowding crowding = (x, z, deck) -> field.crowding(LayeredLevels.grid(0), x, z, deck);
        int around = (int) Math.ceil(distance / LayeredBodies.FAIR_SPACING);
        int great = 0;
        for (int z = -around; z < around; z++) {
            for (int x = -around; x < around; x++) {
                LayeredBodies.Body body = bodies.get(seed, false, x, z, LayeredWeather.CLEAR, 4, 1, scratch, PUFFED, amounts, clear, HorizonThinning.NONE,
                    crowding);
                long hash = LayeredNoise.hash(seed, 0xFA14L, LayeredNoise.hash(x, z));
                PuffForm form = PuffForm.of(LayeredBodies.puffedKind(LayeredBodies.Random.firstDraw(hash), PUFFED), hash, LayeredLevels.topSteps(4));
                if (body == null || !form.great() || Math.hypot(x + 0.5, z + 0.5) * LayeredBodies.FAIR_SPACING > distance) {
                    continue;
                }
                great++;
                LayeredBodies.Body blown = windy.get(seed, false, x, z, LayeredWeather.CLEAR.withWind(0.0, 1.0), 4, 1, scratch, PUFFED, amounts, clear,
                    HorizonThinning.NONE, crowding);
                assertArrayEquals(body.low(), blown.low());
                assertArrayEquals(body.high(), blown.high());
            }
        }
        return great;
    }

    @Test
    void theTypicalCloudHasBays() {
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            boolean clump = kind == ShapeStatistics.Kind.CLUMP;
            double outline = ShapeStatistics.median(readings(kind), ShapeStatistics::outline);
            double hull = ShapeStatistics.median(readings(kind), ShapeStatistics::hullFilled);
            assertTrue(outline > (clump ? 1.08 : 1.2), kind + "'s outline is " + outline + " of a disc's");
            assertTrue(hull < 0.89, kind + " fills " + hull + " of its convex outline");
        }
    }

    @Test
    void theTypicalCloudIsNotFlatUnderneath() {
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            double oneHeight = ShapeStatistics.median(readings(kind), ShapeStatistics::atOneHeight);
            assertTrue(oneHeight < (kind == ShapeStatistics.Kind.CLUMP ? 0.65 : 0.5), kind + " has " + oneHeight + " of its underside at one height");
        }
    }

    @Test
    void theTypicalCloudHasNoBroadUprightWalls() {
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            double upright = ShapeStatistics.median(readings(kind), ShapeStatistics::upright);
            double wall = ShapeStatistics.median(readings(kind), ShapeStatistics::tallestWall);
            assertTrue(upright < 0.35, kind + " has " + upright + " of its sides upright");
            assertTrue(wall <= 8, kind + "'s tallest wall is " + wall + " steps");
        }
    }

    @Test
    void flatCloudsAreNeitherDiscsNorSlabsNorCrumbs() {
        for (int grid = 0; grid <= 1; grid++) {
            List<LayeredBodies.Body> clouds = ShapeStatistics.flatClouds(PUFFED, grid, CLOUDS);
            List<ShapeStatistics> readings = clouds.stream().map(ShapeStatistics::of).toList();
            String level = "level " + (grid + 1);
            assertTrue(ShapeStatistics.median(readings, ShapeStatistics::hullFilled) < 0.87, level + "'s flat clouds have bays");
            assertTrue(ShapeStatistics.median(readings, ShapeStatistics::outline) > 1.12, level + "'s flat clouds are no discs");
            assertTrue(ShapeStatistics.median(readings, ShapeStatistics::atOneHeight) < 0.7, level + "'s flat clouds are not flat underneath");
            for (LayeredBodies.Body cloud : clouds) {
                int boxes = 0;
                for (long column : cloud.low()) {
                    boxes += Long.bitCount(column);
                }
                assertTrue(boxes >= 6, level + " has a crumb of " + boxes + " boxes");
            }
        }
    }

    @Test
    void aStormTakesAboutHalfAsManyFacesAgainAtMost() {
        for (ShapeStatistics.Kind kind : List.of(ShapeStatistics.Kind.RAIN_STORM, ShapeStatistics.Kind.THUNDERSTORM)) {
            double before = kind.bodies(ROUNDED, CLOUDS).stream().mapToInt(ShapeStatistics::faces).average().orElseThrow();
            double after = readings(kind).stream().mapToInt(ShapeStatistics::faces).average().orElseThrow();
            assertTrue(after < before * 1.55, kind + " goes from " + before + " faces to " + after);
        }
    }

    @Test
    void cloudsStayWithinTheirReachAndLevels() {
        for (int levels = 1; levels <= LayeredLevels.MOST_LEVELS; levels++) {
            for (FairClouds fair : List.of(PUFFED, PUFFED.withLargest(FairClouds.MOST_LARGEST).withVariation(FairClouds.MOST_VARIATION))) {
                for (int seed = 0; seed < 300; seed++) {
                    LayeredBodies.Body body = LayeredBodies.make(LayeredNoise.hash(SEED, seed), false, 0.0, 0.0, 0.0f, 0.0f, levels, fair);
                    assertWithin(body, LayeredBodies.mostExtent(fair), LayeredLevels.topSteps(levels));
                }
            }
            for (int seed = 0; seed < 60; seed++) {
                LayeredBodies.Body storm = LayeredBodies.makePuffedStorm(LayeredNoise.hash(SEED, seed), 0.0, 0.0, 1.0f, 1.0f, levels, 1.0, seed);
                assertWithin(storm, LayeredBodies.STORM_FARTHEST - LayeredBodies.STORM_SPACING, LayeredLevels.stormTopSteps(levels));
            }
        }
    }

    /** A body on the middle of the sky keeps within a circle and under a step. */
    private static void assertWithin(LayeredBodies.Body body, double extent, int mostSteps) {
        for (int column = 0; column < body.low().length; column++) {
            if ((body.low()[column] | body.high()[column]) == 0L) {
                continue;
            }
            double x = (body.minX() + column % body.width() + 0.5) * CELL;
            double z = (body.minZ() + column / body.width() + 0.5) * CELL;
            assertTrue(Math.hypot(x, z) <= extent + CELL, "a column " + Math.hypot(x, z) + " blocks out of " + extent);
            assertTrue(StepBits.highest(body.low()[column], body.high()[column]) < mostSteps);
        }
    }

    @Test
    void theSkyIsAsCloudyWhateverTheSettings() {
        assertAsCloudy("the defaults", ROUNDED, 4, LayeredWeather.CLEAR);
        assertAsCloudy("a low density", ROUNDED.withDensity(25), 4, LayeredWeather.CLEAR);
        assertAsCloudy("the density not shared", ROUNDED.withShareDensity(false), 4, LayeredWeather.CLEAR);
        assertAsCloudy("the smallest clouds", ROUNDED.withLargest(FairClouds.LEAST_LARGEST), 4, LayeredWeather.CLEAR);
        assertAsCloudy("no variation", ROUNDED.withVariation(0), 4, LayeredWeather.CLEAR);
        assertAsCloudy("the most tall clouds", ROUNDED.withTall(FairClouds.MOST_TALL), 4, LayeredWeather.CLEAR);
        assertAsCloudy("one level", ROUNDED, 1, LayeredWeather.CLEAR);
        assertAsCloudy("half overcast", ROUNDED, 4, LayeredWeather.of(0.5f, 0.5f, List.of()));
    }

    private static void assertAsCloudy(String name, FairClouds rounded, int levels, LayeredWeather weather) {
        SkyCover before = SkyCover.of(rounded, levels, weather, 160);
        SkyCover after = SkyCover.of(rounded.withShapes(FairClouds.Shapes.ONE_NINE), levels, weather, 160);
        assertEquals(before.anyLevel(), after.anyLevel(), 0.025, name + ": the sky's cover");
        assertEquals(before.level(0), after.level(0), 0.025, name + ": the low level's");
    }

    @Test
    void neighbouringChunksAgreeAtEveryWidth() {
        LayeredField field = new LayeredField(SEED, 4, LayeredFieldTest.storm(300.0, 200.0, 900.0, true), new LayeredBodies(), 1, PUFFED,
            HorizonThinning.from(0.0, 0.0, -120.0));
        for (int grid = 0; grid <= 1; grid++) {
            for (int shift = 0; shift <= LayeredChunks.WIDEST_SHIFT; shift++) {
                int clouded = 0;
                for (int row = -4; row < 4; row++) {
                    ChunkVoxels left = sampled(field, new ChunkKey(grid, shift, -4, row));
                    for (int column = -3; column < 4; column++) {
                        ChunkVoxels right = sampled(field, new ChunkKey(grid, shift, column, row));
                        for (int z = 0; z < ChunkKey.CELLS; z++) {
                            assertSameColumn(left, ChunkKey.CELLS, right, 0, z);
                            assertSameColumn(left, ChunkKey.CELLS - 1, right, -1, z);
                            clouded += right.anyIn(0, z) ? 1 : 0;
                        }
                        left = right;
                    }
                }
                assertTrue(clouded > 0, "level " + (grid + 1) + " has cloud on its chunks' borders");
            }
        }
    }

    private static ChunkVoxels sampled(LayeredField field, ChunkKey key) {
        ChunkVoxels voxels = new ChunkVoxels();
        field.sample(key, voxels);
        return voxels;
    }

    private static void assertSameColumn(ChunkVoxels one, int oneX, ChunkVoxels other, int otherX, int z) {
        assertEquals(one.low[ChunkVoxels.index(oneX, z)], other.low[ChunkVoxels.index(otherX, z)]);
        assertEquals(one.high[ChunkVoxels.index(oneX, z)], other.high[ChunkVoxels.index(otherX, z)]);
    }

    @Test
    void theSameSkyComesOutHoweverItIsBuilt() {
        LayeredBuild once = build(new LayeredBuilder(new ForkJoinPool(1)), 900.0, -400.0, 1, true);
        LayeredBuilder walked = new LayeredBuilder(new ForkJoinPool(4));
        build(walked, 0.0, 0.0, 1, true);
        build(walked, 500.0, -200.0, 2, false);
        build(walked, 900.0, -400.0, 3, false);
        build(walked, 900.0, -400.0, 4, false);
        LayeredBuild there = build(walked, 900.0, -400.0, 5, false);
        assertFalse(there.changed(), "nothing changes any more");
        assertArrayEquals(once.faces(), there.faces());
    }

    private static LayeredBuild build(LayeredBuilder builder, double x, double z, long number, boolean afresh) {
        return builder.build(new LayeredBuilder.Request(SEED, 4, LayeredFieldTest.storm(300.0, 200.0, 900.0, true), x, z, 2_048.0, number, afresh,
            false, PUFFED, LayeredChunks.DEFAULT_DETAIL, -120.0));
    }

    @Test
    void stormsLeanAndSpreadWithTheWind() {
        for (double wind : new double[] {0.0, 1.0, 2.5, 4.4}) {
            double upper = 0.0;
            for (int seed = 0; seed < 40; seed++) {
                LayeredBodies.Body storm = LayeredBodies.makePuffedStorm(LayeredNoise.hash(SEED, seed), 0.0, 0.0, 1.0f, 1.0f, 4, 0.95, wind);
                upper += upperShift(storm, wind) / 40;
            }
            assertTrue(upper > 2.0 * CELL, "with the wind toward " + wind + " the upper parts lie " + upper + " blocks downwind");
        }
    }

    /** How much further toward {@code direction} the middle of a body's upper half lies than its lower half's, in blocks. */
    private static double upperShift(LayeredBodies.Body body, double direction) {
        int[] tops = BodySurfaces.tops(body);
        int peak = Arrays.stream(tops).max().orElseThrow();
        double[] along = new double[2];
        long[] boxes = new long[2];
        for (int column = 0; column < tops.length; column++) {
            double x = (body.minX() + column % body.width() + 0.5) * CELL;
            double z = (body.minZ() + column / body.width() + 0.5) * CELL;
            for (int step = 0; step < tops[column]; step++) {
                if (StepBits.has(body.low()[column], body.high()[column], step)) {
                    int half = step * 2 >= peak ? 1 : 0;
                    along[half] += x * Math.cos(direction) + z * Math.sin(direction);
                    boxes[half]++;
                }
            }
        }
        return along[1] / boxes[1] - along[0] / boxes[0];
    }

    @Test
    void theSkysStormsTakeTheWeathersWind() {
        LayeredWeather storm = LayeredWeather.of(0.0f, 0.0f, List.of(new LayeredWeather.StormArea(3L, 0.0, 0.0, 0.0, 3_000.0, 3_000.0, 0.6, 1.0,
            1.0f, 1.0f, true, List.of())));
        LayeredBodies bodies = new LayeredBodies();
        LayeredWeather.Sample scratch = new LayeredWeather.Sample();
        FairAmounts amounts = FairAmounts.of(PUFFED, 4);
        ClearPatches clear = ClearPatches.of(SEED, PUFFED);
        int storms = 0;
        int turned = 0;
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                LayeredBodies.Body west = bodies.get(SEED, true, x, z, storm, 4, 1, scratch, PUFFED, amounts, clear, HorizonThinning.NONE);
                LayeredBodies.Body east = bodies.get(SEED, true, x, z, storm.withWind(1.0, 0.0), 4, 1, scratch, PUFFED, amounts, clear,
                    HorizonThinning.NONE);
                if (west != null) {
                    storms++;
                    turned += upperShift(east, 0.0) > upperShift(west, 0.0) ? 1 : 0;
                }
            }
        }
        assertTrue(storms > 20 && turned > storms * 0.8, turned + " of " + storms + " storms turn with the wind");
    }

    @Test
    void aBuildKnowsHowDeepAPointLiesWhereAColumnHoldsSeveralParts() {
        LayeredBuild build = new LayeredBuilder(new ForkJoinPool(4)).build(new LayeredBuilder.Request(SEED, 4,
            LayeredFieldTest.storm(100.0, 50.0, 700.0, true), 0.0, 0.0, 700.0, 1, true, false, PUFFED));
        double farthest = 10.0;
        List<double[]> points = new ArrayList<>();
        eachOpenGap(build, points::add);
        assertTrue(points.size() > 100, "open air between two parts of a cloud: " + points.size() + " places");
        SplittableRandom random = new SplittableRandom(5L);
        for (int index = 0; index < 600; index++) {
            double[] place = points.get(random.nextInt(points.size()));
            // In the gap itself, and round it: in the parts over and under it, and out in the open.
            double spread = index % 2 == 0 ? 0.0 : 14.0;
            double x = place[0] + random.nextDouble(-1.0, 1.0) * Math.max(spread, 3.0);
            double y = Math.max(0.1, place[1] + random.nextDouble(-1.0, 1.0) * Math.max(spread, 1.5));
            double z = place[2] + random.nextDouble(-1.0, 1.0) * Math.max(spread, 3.0);
            double expected = distanceByLooking(build, x, y, z, farthest);
            assertEquals(expected, build.faceDistance(x, y, z, farthest), 1.0e-6, "at " + x + ", " + y + ", " + z);
            if (spread == 0.0) {
                assertTrue(expected < 0.0 && !build.solidAt(x, y, z), "the gap is open air");
                assertEquals(0.0, build.depthInside(x, y, z, farthest));
            }
        }
    }

    /** The middle of every stretch of open air at least two steps high between two runs of a near low-level column. */
    private static void eachOpenGap(LayeredBuild build, Consumer<double[]> gaps) {
        build.nearLow().forEach((key, voxels) -> {
            for (int z = 1; z < ChunkKey.CELLS - 1; z++) {
                for (int x = 1; x < ChunkKey.CELLS - 1; x++) {
                    int bottom = voxels.lowestRunTop(x, z);
                    int top = bottom;
                    while (top >= 0 && top <= voxels.highest(x, z) && !voxels.solid(x, top, z)) {
                        top++;
                    }
                    double blockX = key.minX() + (x + 0.5) * CELL;
                    double blockZ = key.minZ() + (z + 0.5) * CELL;
                    double middle = (bottom + top) * 0.5 * LayeredLevels.STEP;
                    // Not where another level's flat cloud fills the gap.
                    if (top <= voxels.highest(x, z) && top - bottom >= 2 && Math.hypot(blockX, blockZ) < 500.0
                        && emptyRound(build, blockX, middle, blockZ)) {
                        gaps.accept(new double[] {blockX, middle, blockZ});
                    }
                }
            }
        });
    }

    private static boolean emptyRound(LayeredBuild build, double x, double y, double z) {
        for (double dx = -3.0; dx <= 3.0; dx += 1.0) {
            for (double dz = -3.0; dz <= 3.0; dz += 1.0) {
                for (double dy = -1.5; dy <= 1.5; dy += 1.5) {
                    if (cloudAt(build, x + dx, y + dy, z + dz)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** {@link LayeredBuild#faceDistance} the slow way: every two-block column and step in reach looked up on its own. */
    private static double distanceByLooking(LayeredBuild build, double x, double y, double z, double farthest) {
        boolean inside = cloudAt(build, x, y, z);
        double nearest = farthest;
        int column = 2;
        int step = LayeredLevels.STEP;
        for (double boxX = Math.floor((x - farthest) / column) * column; boxX <= x + farthest; boxX += column) {
            for (double boxZ = Math.floor((z - farthest) / column) * column; boxZ <= z + farthest; boxZ += column) {
                for (double boxY = Math.floor((y - farthest) / step) * step; boxY <= y + farthest; boxY += step) {
                    if (cloudAt(build, boxX + 0.5, boxY + 0.5, boxZ + 0.5) != inside) {
                        double dx = x - Math.clamp(x, boxX, boxX + column);
                        double dy = y - Math.clamp(y, boxY, boxY + step);
                        double dz = z - Math.clamp(z, boxZ, boxZ + column);
                        nearest = Math.min(nearest, Math.sqrt(dx * dx + dy * dy + dz * dz));
                    }
                }
            }
        }
        return inside ? nearest : -nearest;
    }

    private static boolean cloudAt(LayeredBuild build, double x, double y, double z) {
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            int step = (int) Math.floor((y - grid.bottom()) / LayeredLevels.STEP);
            if (step < 0 || step >= grid.steps()) {
                continue;
            }
            int cellX = (int) Math.floor(x / grid.cell());
            int cellZ = (int) Math.floor(z / grid.cell());
            ChunkKey key = new ChunkKey(grid.index(), 0, Math.floorDiv(cellX, ChunkKey.CELLS), Math.floorDiv(cellZ, ChunkKey.CELLS));
            ChunkVoxels voxels = (grid.index() == 0 ? build.nearLow() : build.nearUpper()).get(key);
            if (voxels != null && voxels.solid(Math.floorMod(cellX, ChunkKey.CELLS), step, Math.floorMod(cellZ, ChunkKey.CELLS))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void theSmallestSettingsStillDrawOneZerosSky() {
        // The puffed shapes give way to 1.0.0's at 1.0.0's sizes, as the rounded ones do.
        FairClouds oneZero = FairClouds.AS_ONE_ZERO.withShapes(FairClouds.Shapes.ONE_NINE);
        LayeredField old = new LayeredField(SEED, 4, LayeredWeather.CLEAR, new LayeredBodies(), 1, FairClouds.AS_ONE_ZERO);
        LayeredField asked = new LayeredField(SEED, 4, LayeredWeather.CLEAR, new LayeredBodies(), 1, oneZero);
        for (int chunk = 0; chunk < 16; chunk++) {
            ChunkKey key = new ChunkKey(chunk % 2, 0, chunk % 4 - 2, chunk / 4 - 2);
            assertTrue(sampled(old, key).sameAs(sampled(asked, key)));
        }
    }
}
