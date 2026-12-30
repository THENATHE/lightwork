package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * What a cloud's shape comes to in numbers, for telling one set of shapes from another: each reading stands for one of the
 * ways a cloud can look wrong (one dome, a blob without bays, a flat bottom, upright walls).
 *
 * @param summits     heads that stand at least two steps (three on a cloud over 12 steps tall) over the saddle to a higher one
 * @param widestAt    the height at which it covers the most ground, 0 its lowest step and 1 its highest
 * @param hullFilled  how much of its convex outline it fills from above; 1 has no bays at all
 * @param outline     its outline's length against a disc's of the same ground, drawn in the same boxes
 * @param atOneHeight the share of its underside at its commonest height
 * @param nearFlat    the share of its underside within a step of the commonest height
 * @param nearLowest  the share of its underside within a step of its lowest
 * @param openAir     the share of its columns with open air between two parts of it
 * @param upright     the share of its side faces in upright stretches of three steps or more
 * @param tallestWall the tallest upright stretch at least four boxes wide, in steps
 * @param pieces      how many pieces it is in, joined through faces
 * @param faces       the faces the mesher makes of it
 * @param columns     how many columns hold cloud
 * @param steps       how tall it is, in steps
 */
record ShapeStatistics(int summits, double widestAt, double hullFilled, double outline, double atOneHeight, double nearFlat, double nearLowest,
                       double openAir, double upright, int tallestWall, int pieces, int faces, int columns, int steps) {
    /** A disc drawn in boxes has the outline of the square round it: 4/π times its own. */
    private static final double DISC_IN_BOXES = 8.0 / Math.sqrt(Math.PI);

    static ShapeStatistics of(LayeredBodies.Body body) {
        int width = body.width();
        int depth = body.depth();
        int[] tops = BodySurfaces.tops(body);
        int[] bottoms = BodySurfaces.bottoms(body);
        int columns = 0;
        int peak = 0;
        int lowest = StepBits.STEPS;
        int gaps = 0;
        int[] atHeight = new int[StepBits.STEPS + 2];
        int[] area = new int[StepBits.STEPS];
        for (int index = 0; index < tops.length; index++) {
            if (tops[index] == 0) {
                continue;
            }
            columns++;
            peak = Math.max(peak, tops[index]);
            lowest = Math.min(lowest, bottoms[index]);
            atHeight[bottoms[index] + 1]++;
            int boxes = 0;
            for (int step = bottoms[index]; step < tops[index]; step++) {
                if (StepBits.has(body.low()[index], body.high()[index], step)) {
                    area[step]++;
                    boxes++;
                }
            }
            gaps += boxes < tops[index] - bottoms[index] ? 1 : 0;
        }
        int commonest = 1;
        int widest = lowest;
        for (int step = 0; step < StepBits.STEPS; step++) {
            commonest = atHeight[step + 1] > atHeight[commonest] ? step + 1 : commonest;
            widest = area[step] > area[widest] ? step : widest;
        }
        int steps = peak - lowest;
        double[] walls = walls(body);
        return new ShapeStatistics(summits(tops, width, depth, steps > 12 ? 3 : 2), (widest - lowest) / (double) Math.max(1, steps - 1),
            columns / hull(tops, width, depth), edge(tops, width, depth) / (DISC_IN_BOXES * Math.sqrt(columns)), atHeight[commonest] / (double) columns,
            (atHeight[commonest - 1] + atHeight[commonest] + atHeight[commonest + 1]) / (double) columns,
            (atHeight[lowest + 1] + atHeight[lowest + 2]) / (double) columns, gaps / (double) columns, walls[0], (int) walls[1], pieces(body), faces(body),
            columns, steps);
    }

    /** Heads at least {@code prominence} steps over the saddle to a higher one: the ground flooded from the peak down. */
    static int summits(int[] tops, int width, int depth, int prominence) {
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < tops.length; index++) {
            if (tops[index] > 0) {
                order.add(index);
            }
        }
        order.sort((a, b) -> tops[b] - tops[a]);
        int[] parent = new int[tops.length];
        Arrays.fill(parent, -1);
        int summits = 0;
        for (int index : order) {
            parent[index] = index;
            int x = index % width;
            int z = index / width;
            for (int side = 0; side < 9; side++) {
                int besideX = x + side % 3 - 1;
                int besideZ = z + side / 3 - 1;
                int beside = besideX + besideZ * width;
                if (besideX < 0 || besideZ < 0 || besideX >= width || besideZ >= depth || parent[beside] < 0) {
                    continue;
                }
                int one = root(parent, index);
                int other = root(parent, beside);
                if (one == other) {
                    continue;
                }
                // Each group's root is its highest column.
                int higher = tops[one] >= tops[other] ? one : other;
                int lower = higher == one ? other : one;
                summits += tops[lower] - tops[index] >= prominence ? 1 : 0;
                parent[lower] = higher;
            }
        }
        return summits + 1;
    }

    private static int root(int[] parent, int index) {
        while (parent[index] != index) {
            parent[index] = parent[parent[index]];
            index = parent[index];
        }
        return index;
    }

    /** The ground of the convex outline round the columns, in boxes. */
    private static double hull(int[] tops, int width, int depth) {
        List<int[]> corners = new ArrayList<>();
        for (int x = 0; x <= width; x++) {
            for (int z = 0; z <= depth; z++) {
                boolean touches = false;
                for (int side = 0; side < 4; side++) {
                    int columnX = x - side % 2;
                    int columnZ = z - side / 2;
                    touches |= columnX >= 0 && columnZ >= 0 && columnX < width && columnZ < depth && tops[columnX + columnZ * width] > 0;
                }
                if (touches) {
                    corners.add(new int[] {x, z});
                }
            }
        }
        // The corners are in order along x then z: the lower and the upper half of the outline, one after the other.
        double twice = 0.0;
        for (int half = 0; half < 2; half++) {
            List<int[]> outline = new ArrayList<>();
            for (int[] corner : half == 0 ? corners : corners.reversed()) {
                while (outline.size() > 1 && turn(outline.get(outline.size() - 2), outline.getLast(), corner) <= 0) {
                    outline.removeLast();
                }
                outline.add(corner);
            }
            for (int at = 1; at < outline.size(); at++) {
                int[] from = outline.get(at - 1);
                int[] to = outline.get(at);
                twice += (double) from[0] * to[1] - (double) to[0] * from[1];
            }
        }
        return Math.abs(twice) / 2.0;
    }

    private static long turn(int[] from, int[] through, int[] to) {
        return (long) (through[0] - from[0]) * (to[1] - from[1]) - (long) (through[1] - from[1]) * (to[0] - from[0]);
    }

    private static int edge(int[] tops, int width, int depth) {
        int edge = 0;
        for (int index = 0; index < tops.length; index++) {
            if (tops[index] > 0) {
                int x = index % width;
                int z = index / width;
                edge += x == 0 || tops[index - 1] == 0 ? 1 : 0;
                edge += x == width - 1 || tops[index + 1] == 0 ? 1 : 0;
                edge += z == 0 || tops[index - width] == 0 ? 1 : 0;
                edge += z == depth - 1 || tops[index + width] == 0 ? 1 : 0;
            }
        }
        return edge;
    }

    /** The share of the side faces in upright stretches of three or more, and the tallest stretch four boxes wide. */
    private static double[] walls(LayeredBodies.Body body) {
        int width = body.width();
        int depth = body.depth();
        long faces = 0;
        long upright = 0;
        int tallest = 0;
        for (int side = 0; side < 4; side++) {
            boolean acrossX = side < 2;
            int out = side % 2 == 0 ? -1 : 1;
            int lines = acrossX ? width : depth;
            int along = acrossX ? depth : width;
            for (int line = 0; line < lines; line++) {
                int[] wide = new int[StepBits.STEPS];
                for (int at = 0; at <= along; at++) {
                    long[] open = at == along ? new long[2] : exposed(body, acrossX ? line : at, acrossX ? at : line, acrossX ? out : 0, acrossX ? 0 : out);
                    int run = 0;
                    int wideRun = 0;
                    for (int step = 0; step < StepBits.STEPS; step++) {
                        boolean face = StepBits.has(open[0], open[1], step);
                        wide[step] = face ? wide[step] + 1 : 0;
                        faces += face ? 1 : 0;
                        if (face) {
                            run++;
                        }
                        if (!face || step == StepBits.STEPS - 1) {
                            upright += run >= 3 ? run : 0;
                            run = 0;
                        }
                        wideRun = wide[step] >= 4 ? wideRun + 1 : 0;
                        tallest = Math.max(tallest, wideRun);
                    }
                }
            }
        }
        return new double[] {upright / (double) faces, tallest};
    }

    /** The steps of a column with open air beside them on one side. */
    private static long[] exposed(LayeredBodies.Body body, int x, int z, int outX, int outZ) {
        int index = x + z * body.width();
        int besideX = x + outX;
        int besideZ = z + outZ;
        boolean outside = besideX < 0 || besideZ < 0 || besideX >= body.width() || besideZ >= body.depth();
        int beside = besideX + besideZ * body.width();
        return new long[] {body.low()[index] & ~(outside ? 0L : body.low()[beside]), body.high()[index] & ~(outside ? 0L : body.high()[beside])};
    }

    /** How many pieces the boxes make, joined through faces, counted box by box. */
    static int pieces(LayeredBodies.Body body) {
        int width = body.width();
        int layer = width * body.depth();
        boolean[] solid = new boolean[layer * StepBits.STEPS];
        for (int index = 0; index < layer; index++) {
            for (int step = 0; step < StepBits.STEPS; step++) {
                solid[index + step * layer] = StepBits.has(body.low()[index], body.high()[index], step);
            }
        }
        int pieces = 0;
        int[] open = new int[solid.length];
        for (int start = 0; start < solid.length; start++) {
            if (!solid[start]) {
                continue;
            }
            pieces++;
            int waiting = 0;
            open[waiting++] = start;
            solid[start] = false;
            while (waiting > 0) {
                int at = open[--waiting];
                int x = at % width;
                int[] beside = {x > 0 ? at - 1 : -1, x < width - 1 ? at + 1 : -1, at % layer >= width ? at - width : -1,
                    at % layer < layer - width ? at + width : -1, at - layer, at + layer < solid.length ? at + layer : -1};
                for (int next : beside) {
                    if (next >= 0 && solid[next]) {
                        solid[next] = false;
                        open[waiting++] = next;
                    }
                }
            }
        }
        return pieces;
    }

    /** The faces the library's own mesher makes of a body standing alone. */
    static int faces(LayeredBodies.Body body) {
        LayeredMesher mesher = new LayeredMesher();
        int faces = 0;
        for (int chunkZ = Math.floorDiv(body.minZ(), ChunkKey.CELLS); chunkZ * ChunkKey.CELLS < body.minZ() + body.depth(); chunkZ++) {
            for (int chunkX = Math.floorDiv(body.minX(), ChunkKey.CELLS); chunkX * ChunkKey.CELLS < body.minX() + body.width(); chunkX++) {
                ChunkVoxels voxels = new ChunkVoxels();
                for (int z = -1; z <= ChunkKey.CELLS; z++) {
                    for (int x = -1; x <= ChunkKey.CELLS; x++) {
                        int cellX = chunkX * ChunkKey.CELLS + x;
                        int cellZ = chunkZ * ChunkKey.CELLS + z;
                        if (body.covers(cellX, cellZ)) {
                            voxels.low[ChunkVoxels.index(x, z)] = body.low()[body.index(cellX, cellZ)];
                            voxels.high[ChunkVoxels.index(x, z)] = body.high()[body.index(cellX, cellZ)];
                        }
                    }
                }
                faces += mesher.mesh(new ChunkKey(0, 0, chunkX, chunkZ), voxels, null, new boolean[4]).length / LayeredFaces.WORDS;
            }
        }
        return faces;
    }

    /** The kinds of body the readings are taken of. */
    enum Kind {
        CLUMP, MIDDLING, TALL, RAIN_STORM, THUNDERSTORM;

        /** The {@code count} first bodies of this kind from a fixed row of seeds, the same seeds whatever the settings. */
        List<LayeredBodies.Body> bodies(FairClouds fair, int count) {
            List<LayeredBodies.Body> found = new ArrayList<>();
            for (int seed = 0; found.size() < count; seed++) {
                LayeredBodies.Body body = body(fair, seed);
                if (body != null) {
                    found.add(body);
                }
            }
            return found;
        }

        /** The body of a seed, or null where that seed's is of another kind. */
        LayeredBodies.Body body(FairClouds fair, int seed) {
            long hash = LayeredNoise.hash(BodySurfaces.SEED, seed);
            if (this == RAIN_STORM || this == THUNDERSTORM) {
                float lift = this == RAIN_STORM ? 0.5f : 1.0f;
                double maturity = LayeredNoise.unit(LayeredNoise.hash(hash, 0x3A7));
                return fair.puffed() ? LayeredBodies.makePuffedStorm(hash, 0.0, 0.0, lift, lift, 4, maturity, 0.0)
                    : LayeredBodies.makeDome(hash, 0.0, 0.0, lift, lift, 4, maturity, 0.0);
            }
            double rank = LayeredBodies.Random.firstDraw(hash);
            Kind kind = rank >= LayeredBodies.TALL_FROM ? TALL : rank < LayeredBodies.clumpsBelow(fair) ? CLUMP : MIDDLING;
            return kind == this ? LayeredBodies.make(hash, false, 0.0, 0.0, 0.0f, 0.0f, 4, fair) : null;
        }
    }

    /** The squares of sky the flat clouds are read on, in chunks a side, and the fewest columns one has to have. */
    private static final int FLAT_CHUNKS = 6;
    private static final int LEAST_FLAT_COLUMNS = 8;

    /** The {@code count} first fair-weather bodies of one form at the puffed defaults, from the same row of seeds as {@link Kind}'s. */
    static List<LayeredBodies.Body> ofForm(PuffForm form, int count) {
        FairClouds fair = FairClouds.ONE_NINE_DEFAULTS;
        List<LayeredBodies.Body> found = new ArrayList<>();
        for (int seed = 0; found.size() < count; seed++) {
            long hash = LayeredNoise.hash(BodySurfaces.SEED, seed);
            PuffForm.Kind kind = LayeredBodies.puffedKind(LayeredBodies.Random.firstDraw(hash), fair);
            if (PuffForm.of(kind, hash, LayeredLevels.topSteps(LayeredLevels.MOST_LEVELS)) == form) {
                found.add(LayeredBodies.make(hash, false, 0.0, 0.0, 0.0f, 0.0f, LayeredLevels.MOST_LEVELS, fair));
            }
        }
        return found;
    }

    /**
     * The first {@code count} whole flat clouds of a level on a row of skies without bodies: columns joined through their
     * sides, each cloud as if it were a body. Crumbs of a few columns are passed over.
     */
    static List<LayeredBodies.Body> flatClouds(FairClouds fair, int grid, int count) {
        FairAmounts amounts = FairAmounts.of(fair, LayeredLevels.MOST_LEVELS);
        FairAmounts flatOnly = new FairAmounts(amounts.flat(), amounts.lowFlat(), 0.0, 0.0);
        int span = FLAT_CHUNKS * ChunkKey.CELLS;
        List<LayeredBodies.Body> found = new ArrayList<>();
        for (int sky = 0; found.size() < count; sky++) {
            LayeredField field = new LayeredField(LayeredField.skySeed(sky), LayeredLevels.MOST_LEVELS, LayeredWeather.CLEAR, new LayeredBodies(), 1, fair,
                flatOnly);
            long[] steps = new long[span * span];
            for (int chunk = 0; chunk < FLAT_CHUNKS * FLAT_CHUNKS; chunk++) {
                ChunkVoxels voxels = new ChunkVoxels();
                field.sample(new ChunkKey(grid, 0, chunk % FLAT_CHUNKS, chunk / FLAT_CHUNKS), voxels);
                for (int column = 0; column < ChunkKey.CELLS * ChunkKey.CELLS; column++) {
                    int x = column % ChunkKey.CELLS;
                    int z = column / ChunkKey.CELLS;
                    steps[chunk % FLAT_CHUNKS * ChunkKey.CELLS + x + (chunk / FLAT_CHUNKS * ChunkKey.CELLS + z) * span] = voxels.low[ChunkVoxels.index(x, z)];
                }
            }
            for (int start = 0; start < steps.length && found.size() < count; start++) {
                LayeredBodies.Body cloud = steps[start] == 0L ? null : takeFlatCloud(steps, span, start);
                if (cloud != null) {
                    found.add(cloud);
                }
            }
        }
        return found;
    }

    /** Takes the cloud a column belongs to out of a square of sky; null where the square's border cuts it, or for a crumb. */
    private static LayeredBodies.Body takeFlatCloud(long[] steps, int span, int start) {
        long[] cloud = new long[steps.length];
        int[] open = new int[steps.length];
        int waiting = 0;
        open[waiting++] = start;
        cloud[start] = steps[start];
        steps[start] = 0L;
        int columns = 0;
        boolean cut = false;
        while (waiting > 0) {
            int at = open[--waiting];
            columns++;
            int x = at % span;
            int z = at / span;
            if (x == 0 || z == 0 || x == span - 1 || z == span - 1) {
                cut = true;
            }
            int[] beside = {x > 0 ? at - 1 : -1, x < span - 1 ? at + 1 : -1, at - span, at + span < steps.length ? at + span : -1};
            for (int next : beside) {
                if (next >= 0 && steps[next] != 0L) {
                    cloud[next] = steps[next];
                    steps[next] = 0L;
                    open[waiting++] = next;
                }
            }
        }
        return cut || columns < LEAST_FLAT_COLUMNS ? null
            : LayeredBodies.trimmed(new LayeredBodies.Body(0, 0, span, span, cloud, new long[cloud.length], 0, 0));
    }

    static double median(List<ShapeStatistics> readings, ToDoubleFunction<ShapeStatistics> reading) {
        double[] values = readings.stream().mapToDouble(reading).sorted().toArray();
        return values[values.length / 2];
    }

    static double share(List<ShapeStatistics> readings, java.util.function.Predicate<ShapeStatistics> which) {
        return readings.stream().filter(which).count() / (double) readings.size();
    }

    /** The middle reading of many clouds, on one line. */
    static String line(List<ShapeStatistics> readings) {
        double mean = readings.stream().mapToInt(ShapeStatistics::columns).average().orElseThrow();
        return String.format(Locale.ROOT, "summits %.0f (one: %.0f %%), widest at %.2f, hull %.2f, outline %.2f, one height %.0f %%, near flat %.0f %%, "
                + "near lowest %.0f %%, open air %.0f %%, upright %.0f %%, wall %.0f (most %d), pieces %d, faces %.0f, columns %.0f (mean %.0f), steps %.0f",
            median(readings, ShapeStatistics::summits), 100 * share(readings, each -> each.summits == 1), median(readings, ShapeStatistics::widestAt),
            median(readings, ShapeStatistics::hullFilled), median(readings, ShapeStatistics::outline),
            100 * median(readings, ShapeStatistics::atOneHeight), 100 * median(readings, ShapeStatistics::nearFlat),
            100 * median(readings, ShapeStatistics::nearLowest), 100 * median(readings, ShapeStatistics::openAir),
            100 * median(readings, ShapeStatistics::upright), median(readings, ShapeStatistics::tallestWall),
            readings.stream().mapToInt(ShapeStatistics::tallestWall).max().orElseThrow(),
            readings.stream().mapToInt(ShapeStatistics::pieces).max().orElseThrow(), median(readings, ShapeStatistics::faces),
            median(readings, ShapeStatistics::columns), mean, median(readings, ShapeStatistics::steps));
    }
}
