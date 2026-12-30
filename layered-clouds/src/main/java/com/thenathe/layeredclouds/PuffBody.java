package com.thenathe.layeredclouds;

import com.thenathe.layeredclouds.LayeredBodies.Random;
import com.thenathe.layeredclouds.PuffForm.Range;
import java.util.ArrayList;
import java.util.List;

/**
 * Lays out a body of the {@link FairClouds.Shapes#ONE_NINE} clouds: many overlapping flattened balls ({@link Puff}) heaped
 * along a bent line, instead of mounds stacked on one floor.
 *
 * <ol>
 *   <li><b>Heaps</b> stand unevenly along the line. One, at random, is as tall as the cloud, the others fall away from it,
 *   and each starts at a height of its own.</li>
 *   <li><b>Stories</b>: a heap climbs a puff at a time, each stepping to one side and downwind of the last, usually narrower
 *   and now and then wider.</li>
 *   <li><b>Small puffs</b> crowd the shoulders and flanks of the large ones, <b>shelves</b> reach out of a flank, and
 *   <b>bites</b> of dry air are taken out of the rim.</li>
 *   <li>The underside is <b>hollow</b> under the tall heaps, where the air rises, and higher and more ragged at the rim.</li>
 * </ol>
 *
 * <p>Every cloud has an {@link Age}, drawn once and kept for good, and leans downwind. Fair-weather clouds lean one fixed
 * way whatever the wind does, as they would change shape with it otherwise.
 *
 * <p>The plan is a pure function of the body's own draws, and is filled and tidied in {@link PuffColumns}, which also holds
 * the cloud to one piece.
 */
final class PuffBody {
    private static final int CELL = LayeredLevels.grid(0).cell();
    private static final int STEP = LayeredLevels.STEP;

    /** A cloud's age: how it stands and how torn it is, chiefly downwind. */
    private enum Age {
        /** Crisp, swelling heads. */
        GROWING(1.1, 0.15, 1.2, 0, 0),
        /** At its tallest, beginning to tear downwind. */
        MATURE(1.1, 0.45, 1.0, 0, 0),
        /** Sunken and ragged. Still one piece. */
        DISSOLVING(0.75, 1.0, 0.7, 1, 1);

        /** The three heights and how common the ages are leave the clouds as tall as the settings ask on average. */
        private final double height;
        private final double torn;
        private final double smallPuffs;
        private final int moreShelves;
        private final int moreBites;

        Age(double height, double torn, double smallPuffs, int moreShelves, int moreBites) {
            this.height = height;
            this.torn = torn;
            this.smallPuffs = smallPuffs;
            this.moreShelves = moreShelves;
            this.moreBites = moreBites;
        }

        static Age draw(Random random) {
            double drawn = random.next();
            return drawn < 0.3 ? GROWING : drawn < 0.7 ? MATURE : DISSOLVING;
        }
    }

    /** How far a puff's rim is moved by its noise where the cloud is crisp, and how much further where it is most torn. */
    private static final double CRISP_RIM = 0.17;
    private static final double TORN_RIM = 0.17;
    /** The rim moves by most of a box at least, or a small cloud's would not move at all, and never further than this. */
    private static final double LEAST_RIM_CELLS = 0.8;
    private static final double MOST_RIM = 0.42;
    /** No heap is narrower than this, in boxes. */
    private static final double LEAST_HEAP_CELLS = 1.9;
    /** No small puff is narrower than this, in boxes, as it would read as speckle; one half as wide again is left out. */
    private static final double LEAST_SMALL_CELLS = 1.8;
    /** Each heap further from the tallest stands this much of its height. */
    private static final double FALLS_AWAY = 0.82;
    /** A side heap stands no higher than this many times its radius, or it would be a post. */
    private static final double MOST_SLENDER = 1.7;
    private static final int MOST_STORIES = 9;
    /** A cloud under this radius is at least this long for its width: few boxes read as a square otherwise. */
    private static final double SMALL_RADIUS = 64.0;
    private static final double SMALL_STRETCH = 1.45;
    /** Each small puff stands this much further round its large one than the last, in radians: they never line up. */
    private static final double TURN = 2.4;
    /** How far a cloud leans, and how plump it is, against its form: every cloud has its own. Storms differ less. */
    private static final Range LEANS = new Range(0.3, 1.7);
    private static final Range STORM_LEANS = new Range(0.5, 1.2);
    private static final Range PLUMPNESS = new Range(0.8, 1.25);
    /** How far a dry anvil spreads against a storm's of the same radius. */
    private static final double DRY_ANVIL_SIZE = 1.1;
    /** How far the billows move the tops, and the sag the undersides, in steps, and how much more where a cloud dissolves. */
    private static final double BILLOW_STEPS = 1.4;
    private static final double SAG_STEPS = 1.2;
    private static final double TORN_SAG = 0.5;
    /** The hollow under a heap: how deep for its height, at most how many steps, and how wide for its radius. */
    private static final double HOLLOW_DEPTH = 0.11;
    private static final double MOST_HOLLOW_STEPS = 5.0;
    private static final double HOLLOW_WIDTH = 0.75;
    /** A hollow leaves this many steps of cloud over it. */
    private static final int THINNEST_OVER_HOLLOW = 3;
    /** A cloud's lowest heap stands between these many steps over the floor, so neighbours do not share one plane. */
    private static final Range OWN_FLOOR = new Range(0.6, 2.8);

    private final PuffForm form;
    private final Random random;
    private final Age age;
    private final double middleX;
    private final double middleZ;
    /** The half-length and half-width of the ground it covers, and its long axis' heading. */
    private final double halfLong;
    private final double halfWide;
    private final double cos;
    private final double sin;
    private final double height;
    private final double floor;
    private final double windX;
    private final double windZ;
    private final double lean;
    /** How plump its puffs are against its form's: some clouds are flatter all over, some rounder. */
    private final double plump;
    private final List<Puff> puffs = new ArrayList<>();
    private final List<Puff> bites = new ArrayList<>();
    private final List<Hollow> hollows = new ArrayList<>();
    /** The top of the tallest heap. */
    private Puff summit;

    /** The hollow under a heap, in blocks and steps. */
    private record Hollow(double x, double z, double radius, double steps) {
    }

    private PuffBody(PuffForm form, Age age, Random random, double middleX, double middleZ, double radius, double height, double downwind) {
        this.form = form;
        this.random = random;
        this.age = age;
        this.middleX = middleX;
        this.middleZ = middleZ;
        double grown = radius * form.ground;
        double stretch = form.build.stretch().draw(random);
        if (grown < SMALL_RADIUS) {
            stretch = Math.max(stretch, SMALL_STRETCH);
        }
        halfLong = grown * Math.sqrt(stretch);
        halfWide = grown / Math.sqrt(stretch);
        double heading = random.between(0.0, Math.PI * 2.0);
        cos = StrictMath.cos(heading);
        sin = StrictMath.sin(heading);
        this.height = height;
        floor = OWN_FLOOR.draw(random) * STEP;
        windX = StrictMath.cos(downwind);
        windZ = StrictMath.sin(downwind);
        boolean storm = form == PuffForm.STORM;
        lean = form.build.lean() * (storm ? STORM_LEANS : LEANS).draw(random);
        plump = storm ? 1.0 : PLUMPNESS.draw(random);
    }

    /**
     * A fair-weather body.
     *
     * @param radius the radius of the ground its kind covers, in blocks; its form makes it a little broader or narrower
     * @param steps  how tall its kind stands on average, in steps; its form and its age make it taller or shorter
     * @param extent it reaches no further than this from its middle, in blocks
     */
    static LayeredBodies.Body fair(PuffForm form, Random random, double middleX, double middleZ, double radius, int steps, int mostSteps, double extent,
                                   int storm) {
        Age age = Age.draw(random);
        double broad = radius * form.size;
        double tall = form.great() ? Math.max(form.heightFor(broad, random) / STEP, steps) : steps * form.tallness;
        double height = Math.max(2, Math.min(tall * age.height, mostSteps - OWN_FLOOR.most())) * STEP;
        PuffBody body = new PuffBody(form, age, random, middleX, middleZ, broad, height, LayeredWeather.DEFAULT_DOWNWIND);
        body.heaps(null);
        body.smallPuffs();
        body.shelves();
        body.bites();
        StormAnvil anvil = form == PuffForm.DRY_ANVIL
            ? StormAnvil.over(body.summit, broad * DRY_ANVIL_SIZE, random.next(), body.windX, body.windZ, random) : null;
        return body.fill(mostSteps, extent, storm, anvil);
    }

    /** The heights a storm's heaps stand at ({@link LayeredBodies#makeDome}). */
    @FunctionalInterface
    interface TowerHeights {
        /** @return how high a heap at a point stands, in blocks; {@code tallest} for the storm's tallest */
        double at(double x, double z, boolean tallest);
    }

    /**
     * A storm's mass: the same, broader and lower at its foot.
     *
     * @param heights  how high its heaps stand
     * @param spread   how far a mature thunderstorm's anvil has spread, 0 (none) to 1
     * @param downwind where the wind blows, in radians from +x toward +z
     */
    static LayeredBodies.Body storm(Random random, double middleX, double middleZ, double radius, double height, TowerHeights heights, double spread,
                                    double downwind, int mostSteps, double extent, int storm) {
        PuffBody body = new PuffBody(PuffForm.STORM, Age.MATURE, random, middleX, middleZ, radius, height, downwind);
        body.heaps(heights);
        body.smallPuffs();
        body.shelves();
        body.bites();
        StormAnvil anvil = spread > 0.0 ? StormAnvil.over(body.summit, radius, spread, body.windX, body.windZ, random) : null;
        return body.fill(mostSteps, extent, storm, anvil);
    }

    /** The heaps along the bent line, each climbing in stories. */
    private void heaps(TowerHeights heights) {
        int count = form.heaps.count().count(random);
        int tallest = form == PuffForm.STEPPED ? 0 : (int) (random.next() * count);
        double bend = random.between(-0.8, 0.8);
        double lastX = 0.0;
        double lastZ = 0.0;
        double lastRadius = 0.0;
        for (int heap = 0; heap < count; heap++) {
            double along = count == 1 ? 0.0 : (heap + random.between(-0.3, 0.3)) / (count - 1) * 2.0 - 1.0;
            double onLong = along * halfLong * 0.62;
            double onWide = (bend * (along * along - 0.35) + random.between(-0.55, 0.55)) * halfWide * 0.8;
            double x = middleX + onLong * cos - onWide * sin;
            double z = middleZ + onLong * sin + onWide * cos;
            int away = Math.abs(heap - tallest);
            double radius = Math.max(halfWide * (away == 0 ? form.heaps.main() : form.heaps.others()).draw(random), CELL * LEAST_HEAP_CELLS);
            if (heap > 0) {
                double apart = Math.hypot(x - lastX, z - lastZ);
                double most = form.heaps.apart() * (radius + lastRadius);
                if (apart > most) {
                    x = lastX + (x - lastX) * most / apart;
                    z = lastZ + (z - lastZ) * most / apart;
                }
            }
            if (heap > 0 && form.heaps.foot() > 0.0) {
                foot((x + lastX) / 2.0, (z + lastZ) / 2.0, Math.max(Math.hypot(x - lastX, z - lastZ) / 2.0, Math.min(radius, lastRadius)));
            }
            lastX = x;
            lastZ = z;
            lastRadius = radius;
            double drawn = heights == null ? height * (away == 0 ? 1.0 : form.heaps.heights().draw(random)) : heights.at(x, z, away == 0);
            // The heaps fall away from the tallest, and a side heap never stands as a post.
            double heapHeight = away == 0 ? drawn : Math.min(drawn * Math.pow(FALLS_AWAY, away - 1.0), radius * MOST_SLENDER);
            climb(x, z, radius, heapHeight, away == 0);
        }
    }

    /** The low puff between two heaps that stand apart, which makes them one cloud. */
    private void foot(double x, double z, double radius) {
        double up = Math.max(form.heaps.foot() * height * random.between(0.8, 1.2), STEP * 1.4);
        double belly = Math.max(radius * form.build.belly().draw(random), STEP * 0.8);
        add(x, z, floor + belly, radius, up, belly);
    }

    /** One heap: a broad first puff at a floor of its own, then stories up to its height. */
    private void climb(double x, double z, double radius, double heapHeight, boolean tallest) {
        double raised = tallest ? 0.0 : Math.max(form.build.floors() * height * random.next(), random.next() < 0.6 ? STEP : 0.0);
        double belly = radius * form.build.belly().draw(random);
        double up = Math.min(radius * form.build.plump().draw(random) * plump, Math.max(heapHeight - raised - belly, STEP * 1.2));
        double y = floor + raised + belly;
        double top = floor + heapHeight;
        Puff puff = add(x, z, y, radius, up, belly);
        double hollow = Math.min(HOLLOW_DEPTH * heapHeight / STEP, MOST_HOLLOW_STEPS);
        if (hollow >= 0.6) {
            hollows.add(new Hollow(x, z, radius * HOLLOW_WIDTH, hollow));
        }
        for (int story = 0; story < MOST_STORIES && y + up < top - STEP; story++) {
            boolean wider = random.next() < 0.25;
            double nextRadius = Math.max(radius * (wider ? random.between(1.02, 1.2) : random.between(0.66, 0.92)), halfWide * 0.26);
            double nextY = Math.min(y + up * random.between(0.5, 0.85), top - STEP);
            double nextUp = Math.min(nextRadius * form.build.plump().draw(random) * plump, top - nextY);
            double heading = random.between(0.0, Math.PI * 2.0);
            double aside = radius * random.between(0.15, 0.45);
            x += StrictMath.cos(heading) * aside + windX * lean * nextUp;
            z += StrictMath.sin(heading) * aside + windZ * lean * nextUp;
            puff = add(x, z, nextY, nextRadius, nextUp, nextUp * random.between(0.5, 0.8));
            y = nextY;
            up = nextUp;
            radius = nextRadius;
        }
        if (tallest) {
            summit = puff;
        }
    }

    /** The cauliflower: small puffs round each large one, from just under its middle to near its top. */
    private void smallPuffs() {
        for (Puff large : List.copyOf(puffs)) {
            double first = random.between(0.0, Math.PI * 2.0);
            int count = (int) Math.round(form.trim.smallPuffs().count(random) * age.smallPuffs);
            for (int small = 0; small < count; small++) {
                double heading = first + small * TURN + random.between(-0.4, 0.4);
                double tilt = random.between(-0.45, 1.15);
                double drawn = large.radius() * random.between(0.24, 0.5);
                double radius = Math.max(drawn, CELL * LEAST_SMALL_CELLS);
                double plump = radius * random.between(0.5, 0.8);
                if (drawn < radius / 2.0) {
                    continue;
                }
                double out = StrictMath.cos(tilt) * large.radius() * 0.9;
                double raised = StrictMath.sin(tilt) * (tilt > 0.0 ? large.up() * 0.9 : large.down());
                add(large.x() + StrictMath.cos(heading) * out, large.z() + StrictMath.sin(heading) * out, large.y() + raised, radius, plump,
                    plump * (tilt > 0.0 ? 0.7 : 0.4));
            }
        }
    }

    /** Thin, broad scraps reaching out of a flank, downwind for the most part. */
    private void shelves() {
        int count = form.trim.shelves().count(random) + age.moreShelves;
        int large = puffs.size();
        for (int shelf = 0; shelf < count; shelf++) {
            Puff from = puffs.get((int) (random.next() * large));
            double turn = random.between(-1.1, 1.1);
            double turnCos = StrictMath.cos(turn);
            double turnSin = StrictMath.sin(turn);
            double radius = Math.max(from.radius() * random.between(0.5, 0.8), CELL * LEAST_HEAP_CELLS);
            add(from.x() + (windX * turnCos - windZ * turnSin) * from.radius() * 0.9, from.z() + (windZ * turnCos + windX * turnSin) * from.radius() * 0.9,
                from.y() + random.between(-0.1, 0.4) * from.up(), radius, Math.max(STEP * 0.9, radius * 0.16), Math.max(STEP * 0.6, radius * 0.1));
        }
    }

    /** Dry air eating into the rim: round hollows that open outward, a dissolving cloud's on its downwind side. */
    private void bites() {
        int count = form.trim.bites().count(random) + age.moreBites;
        for (int bite = 0; bite < count; bite++) {
            double heading = random.between(0.0, Math.PI * 2.0);
            double onLong = StrictMath.cos(heading) * halfLong * 0.85;
            double onWide = StrictMath.sin(heading) * halfWide * 0.85;
            double x = onLong * cos - onWide * sin;
            double z = onLong * sin + onWide * cos;
            if (age == Age.DISSOLVING && x * windX + z * windZ < 0.0) {
                x = -x;
                z = -z;
            }
            double radius = halfWide * random.between(0.25, 0.42);
            bites.add(Puff.round(middleX + x, middleZ + z, floor + height * random.between(0.15, 0.6), radius, radius * 0.7, radius * 0.7,
                Math.clamp(CELL * LEAST_RIM_CELLS / radius, 0.3, MOST_RIM), random.nextLong()));
        }
    }

    private Puff add(double x, double z, double y, double radius, double up, double down) {
        // Crisp upwind, the more torn the further downwind and the older the cloud.
        double downwind = Math.clamp(0.5 + ((x - middleX) * windX + (z - middleZ) * windZ) / (halfLong + halfWide), 0.0, 1.0);
        double rough = Math.clamp(Math.max(CRISP_RIM + TORN_RIM * age.torn * downwind, CELL * LEAST_RIM_CELLS / radius), 0.0, MOST_RIM);
        double heading = random.between(0.0, Math.PI);
        Puff puff = new Puff(x, z, y, radius, up, down, rough, random.between(1.0, 1.35), StrictMath.cos(heading), StrictMath.sin(heading),
            random.nextLong());
        puffs.add(puff);
        return puff;
    }

    private LayeredBodies.Body fill(int mostSteps, double mostExtent, int storm, StormAnvil anvil) {
        double reach = anvil == null ? 0.0 : anvil.reach(middleX, middleZ);
        for (Puff puff : puffs) {
            reach = Math.max(reach, Math.hypot(puff.x() - middleX, puff.z() - middleZ) + puff.reach());
        }
        // A plan that reaches too far is drawn in as a whole: cut off at the limit, it would end in a wall.
        double scale = Math.min(1.0, mostExtent / reach);
        double extent = Math.min(reach, mostExtent);
        int minX = (int) Math.floor((middleX - extent) / CELL);
        int minZ = (int) Math.floor((middleZ - extent) / CELL);
        int width = (int) Math.floor((middleX + extent) / CELL) - minX + 1;
        int depth = (int) Math.floor((middleZ + extent) / CELL) - minZ + 1;
        PuffColumns columns = new PuffColumns(CELL, 1, minX, minZ, width, depth, mostSteps, random.nextLong());
        double sag = SAG_STEPS * Math.min(1.0, 0.45 + height / (STEP * 24.0)) * (1.0 + TORN_SAG * age.torn);
        for (Puff puff : puffs) {
            columns.add(drawnIn(puff, scale), BILLOW_STEPS, sag);
        }
        for (Hollow hollow : hollows) {
            columns.hollow(middleX + (hollow.x - middleX) * scale, middleZ + (hollow.z - middleZ) * scale, hollow.radius * scale, hollow.steps,
                THINNEST_OVER_HOLLOW);
        }
        for (Puff bite : bites) {
            columns.bite(drawnIn(bite, scale));
        }
        if (anvil != null) {
            anvil.drawnIn(middleX, middleZ, scale).fill(columns);
        }
        columns.finish();
        return LayeredBodies.trimmed(new LayeredBodies.Body(minX, minZ, width, depth, columns.low, columns.high, storm, (int) Math.ceil(extent)));
    }

    private Puff drawnIn(Puff puff, double scale) {
        return scale == 1.0 ? puff : new Puff(middleX + (puff.x() - middleX) * scale, middleZ + (puff.z() - middleZ) * scale, puff.y(),
            puff.radius() * scale, puff.up(), puff.down(), puff.rough(), puff.stretch(), puff.cos(), puff.sin(), puff.seed());
    }
}
