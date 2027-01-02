package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Layered clouds' field: which boxes of each level's grid hold cloud, for one world and one
 * moment. A pure function of the seed, the levels shown and the weather, so every player on a
 * world gets the same sky and a chunk sampled twice comes out the same.
 *
 * <p>What makes up a level:
 * <ul>
 *   <li><b>Flat clouds</b> on every level: fractal noise down to the level's own cell size, cut at
 *   the share of sky the level covers there (which varies over a few kilometres, so some stretches
 *   are busy and some clear), one or two steps thick, thickest in their middle. The levels above
 *   are thickened or thinned by the overcast as their numbers say.</li>
 *   <li><b>Bodies</b> on the low grid ({@link LayeredBodies}): clumps, and tall terraced clouds that
 *   reach up through the levels above as one connected shape.</li>
 *   <li><b>Decks</b> on the low grid where it rains: a slab whose ragged edge follows the storm's
 *   outline (or closes over the whole sky in vanilla rain), thicker toward its middle; storm bodies
 *   stand up out of it.</li>
 * </ul>
 *
 * <p>The fair-weather settings ({@link FairClouds}) set how much flat cloud and how many bodies
 * there are and how big they grow: with size variation a level's flat clouds are two noises, small
 * puffs and large patches, covering together what one would. Clear patches ({@link ClearPatches})
 * thin every level's flat clouds and the fair-weather bodies together toward open sky.
 *
 * <p>Since 1.5.0, with the rounded shapes, two more things: the flat clouds of the low and middle levels ride a gentle
 * height wave ({@link #wave}), so neighbouring clouds stand a step or two apart instead of sharing one floor; and seen
 * from below, the fair-weather clouds thin toward the horizon ({@link HorizonThinning}).
 *
 * <p>Since 1.6.0 the rounded sky's flat clouds are broader and leave out the crumbs that fringed them, the low level's
 * medium and large ones heap up a step or two in their middle ({@link #roundedLayerSteps}), and a level's clouds are a
 * little less likely under the level above's ({@link #crowding}); each level covers what it did.
 *
 * <p>Since 1.7.0 a rounded body's underside may lie a few steps over the floor ({@link RoundedSurface}): no flat cloud
 * is drawn under such a body, and a storm's deck under one rises to meet it, so the deck stays one ceiling.
 *
 * <p>Since 1.9.0 the puffed sky ({@link FairClouds#puffed}) keeps the levels, covers and sizes of the rounded one, and
 * changes what the clouds are made of: the bodies ({@link PuffBody}) and the flat clouds of the low and middle levels
 * ({@link PuffFlats}) are heaped from flattened puffs, so a column may hold several runs of cloud with open air between.
 * Those flat clouds need no lanes in the height wave, as a puff has its own height, and may run into a body.
 *
 * <p>Cells are in cloud space, which rides the wind: fair-weather clouds keep their shape and
 * only drift. Distant chunks sample one point per wider box and leave out noise finer than it.
 */
public final class LayeredField {
    /** The overcast deck's own noise size, in blocks. */
    private static final double DECK_FEATURE = 220.0;
    /** How much of a storm's area the deck covers when whole. */
    private static final float DECK_COVER = 0.97f;
    /** The size of the stretches of busier and clearer sky, in blocks. */
    private static final double REGION_SIZE = 2_600.0;
    /** A body narrower than this share of a far chunk's box is left out of it (it would fall between the points sampled). */
    private static final double SMALLEST_BODY_SHARE = 0.5;
    /**
     * At full size variation, the share of a level's flat cloud carried by its own large patches (as big as the largest
     * setting makes them); the rest are puffs this share of the level's own noise size.
     */
    private static final double LARGE_PATCH_SHARE = 0.45;
    private static final double SMALLEST_PATCH = 0.6;

    private final long seed;
    private final int levels;
    private final LayeredWeather weather;
    private final LayeredBodies bodies;
    private final long build;
    private final FairClouds fair;
    /** How much of each kind of fair-weather cloud there is, against 1.0.0. */
    private final FairAmounts amounts;
    private final ClearPatches clearPatches;
    /** Whether the fair-weather shapes are rounded ({@link FairClouds#rounded}). */
    private final boolean rounded;
    /** Each level's flat clouds' noise sizes, in blocks: the puffs, and the large patches that only size variation brings. */
    private final double[] puffFeature = new double[LayeredLevels.GRIDS.size()];
    private final double[] patchFeature = new double[LayeredLevels.GRIDS.size()];
    private final double patchShare;
    private final double[] headingCos = new double[LayeredLevels.GRIDS.size()];
    private final double[] headingSin = new double[LayeredLevels.GRIDS.size()];
    private final HorizonThinning thinning;
    private final CloudCover cover;
    /** As one object each, since every body in reach of every chunk is asked for with them. */
    private final LayeredBodies.Keep kept = this::keep;
    private final LayeredBodies.Crowding bodyCrowding = this::bodyCrowding;

    /**
     * @param seed    the sky's seed (the world's hashed seed, salted)
     * @param levels  how many levels are shown, 1 to 4
     * @param bodies  the bodies kept between builds
     * @param build   counts builds, so bodies no longer asked for are forgotten
     */
    public LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build) {
        this(seed, levels, weather, bodies, build, FairClouds.AS_ONE_ZERO);
    }

    /** @param fair the fair-weather clouds' settings */
    LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build, FairClouds fair) {
        this(seed, levels, weather, bodies, build, fair, FairAmounts.of(fair, levels), HorizonThinning.NONE, CloudCover.ALL);
    }

    /** @param thinning how the fair-weather clouds thin toward the horizon; only the rounded shapes thin */
    LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build, FairClouds fair, HorizonThinning thinning) {
        this(seed, levels, weather, bodies, build, fair, thinning, CloudCover.ALL);
    }

    /** @param cover how much of its fair-weather cloud each place keeps */
    LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build, FairClouds fair, HorizonThinning thinning,
                 CloudCover cover) {
        this(seed, levels, weather, bodies, build, fair, FairAmounts.of(fair, levels), thinning, cover);
    }

    /** With the amounts given, for tests that take one kind of cloud away. */
    LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build, FairClouds fair, FairAmounts amounts) {
        this(seed, levels, weather, bodies, build, fair, amounts, HorizonThinning.NONE, CloudCover.ALL);
    }

    private LayeredField(long seed, int levels, LayeredWeather weather, LayeredBodies bodies, long build, FairClouds fair,
                         FairAmounts amounts, HorizonThinning thinning, CloudCover cover) {
        this.seed = seed;
        this.levels = Math.clamp(levels, 1, LayeredLevels.MOST_LEVELS);
        this.weather = weather;
        this.bodies = bodies;
        this.build = build;
        this.fair = fair;
        this.amounts = amounts;
        clearPatches = ClearPatches.of(seed, fair);
        rounded = fair.rounded();
        this.thinning = rounded ? thinning : HorizonThinning.NONE;
        this.cover = cover;
        double variation = fair.variation() / 100.0;
        double largest = fair.largest() / 100.0;
        patchShare = variation * LARGE_PATCH_SHARE;
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            // Without variation every flat cloud is scaled by the largest setting; with it, the puffs shrink toward
            // SMALLEST_PATCH of the level's size and the large patches keep the largest scale. The rounded sky's are
            // broader still (since 1.6.0), the puffs the most.
            puffFeature[grid.index()] = grid.feature() * (largest + (SMALLEST_PATCH - largest) * variation)
                * (rounded ? ROUNDED_PUFF_GROWTH[grid.index()] : 1.0);
            patchFeature[grid.index()] = grid.feature() * largest * (rounded ? ROUNDED_PATCH_GROWTH : 1.0);
            double heading = LayeredNoise.unit(LayeredNoise.hash(gridSeed(grid.index()), 0x4EAD)) * Math.PI * 2.0;
            headingCos[grid.index()] = StrictMath.cos(heading);
            headingSin[grid.index()] = StrictMath.sin(heading);
        }
    }

    /** The Layered clouds' own seed from the world's hashed seed, so their sky differs from every other noise made from it. */
    public static long skySeed(long worldSeed) {
        return LayeredNoise.hash(worldSeed, 0x1A7E2EDL);
    }

    public int levels() {
        return levels;
    }

    public LayeredWeather weather() {
        return weather;
    }

    HorizonThinning thinning() {
        return thinning;
    }

    /** How far round itself a chunk looks for this field's fair-weather bodies, in blocks. */
    int fairFarthest() {
        return LayeredBodies.fairFarthest(fair);
    }

    /** How far round a chunk its flat clouds read the sky, in blocks: 0 but for puffs, which reach in from outside. */
    double flatReadsAround(ChunkKey key) {
        LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
        return fair.puffed() && PuffFlats.drawn(grid) ? PuffFlats.reach(grid) + (double) PuffFlats.AROUND * key.scale() * grid.cell() : 0.0;
    }

    /**
     * What a chunk is worked out in, used again for the next one: everything in it is written before it is read. One for
     * each thread.
     */
    static final class Scratch {
        private final LayeredWeather.Sample weather = new LayeredWeather.Sample();
        private final PuffColumns.Room puffs = new PuffColumns.Room(PuffFlats.COLUMNS);
        private final RoundedColumns rounded = new RoundedColumns();
        private final int[] patchSteps = new int[FlatPatch.COLUMNS];
        private final float[] patchDecks = new float[FlatPatch.COLUMNS];
        private final float[] patchStorms = new float[FlatPatch.COLUMNS];
    }

    /** Fills a chunk's columns, apron included. Safe to call from many threads at once. */
    public void sample(ChunkKey key, ChunkVoxels into) {
        sample(key, into, new Scratch());
    }

    /** The same for a caller that samples many chunks. */
    void sample(ChunkKey key, ChunkVoxels into, Scratch scratch) {
        sample(key, into, scratch, bodiesIn(key, scratch));
    }

    /** The bodies that stand in a chunk or near enough to count there, none but on the low grid. */
    List<LayeredBodies.Standing> bodiesIn(ChunkKey key, Scratch scratch) {
        if (key.grid() != 0) {
            return List.of();
        }
        LayeredLevels.Grid grid = LayeredLevels.grid(0);
        double box = (double) grid.cell() * key.scale();
        // A raised flat cloud keeps clear of the bodies by a box, so the bodies need finding a box further out.
        double margin = ridesWave(grid) ? 2.0 * box : box;
        return bodiesOver(key.minX() - margin, key.minZ() - margin, key.minX() + key.widthBlocks() + margin,
            key.minZ() + key.widthBlocks() + margin, box, scratch.weather);
    }

    /** Whether a level's flat clouds ride the height wave in this sky. */
    private boolean ridesWave(LayeredLevels.Grid grid) {
        return rounded && !(fair.puffed() && PuffFlats.drawn(grid)) && waves(grid);
    }

    /** Whether a chunk's weather is that of another sky with no storm near enough in either to count, not even for its bodies. */
    boolean sameStormlessWeather(ChunkKey key, LayeredWeather other) {
        double margin = (double) LayeredLevels.grid(key.grid()).cell() * key.scale()
            + Math.max(fairFarthest() + LayeredBodies.FAIR_SPACING, LayeredBodies.STORM_FARTHEST + LayeredBodies.STORM_SPACING);
        double minX = key.minX() - margin;
        double minZ = key.minZ() - margin;
        double maxX = key.minX() + key.widthBlocks() + margin;
        double maxZ = key.minZ() + key.widthBlocks() + margin;
        return weather.sameOvercast(other) && !weather.touches(minX, minZ, maxX, maxZ) && !other.touches(minX, minZ, maxX, maxZ);
    }

    /** What another weather with everything else the same makes of a chunk. */
    enum Change {
        /** Surely the same boxes, as stormy as before. */
        NONE,
        /** Surely the same boxes, lighter or darker: {@link LayeredField#darken} is enough. */
        DARKNESS,
        ANY
    }

    /**
     * What may have changed of a chunk since another weather.
     *
     * @param bodies       what {@link #bodiesIn} gives for the chunk now
     * @param looksBefore  how those it gave then looked
     */
    Change changeSince(ChunkKey key, LayeredWeather before, List<LayeredBodies.Standing> bodies, List<LayeredBodies.Look> looksBefore) {
        if (bodies.size() != looksBefore.size()) {
            return Change.ANY;
        }
        boolean sameLooks = true;
        for (int index = 0; index < bodies.size(); index++) {
            LayeredBodies.Standing now = bodies.get(index);
            LayeredBodies.Look was = looksBefore.get(index);
            if (!now.shape().equals(was.shape())) {
                return Change.ANY;
            }
            sameLooks &= now.storm() == was.storm();
        }
        LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
        double box = (double) grid.cell() * key.scale();
        // The puffs further out than one reaches are read as well, but never get here.
        double around = fair.puffed() && PuffFlats.drawn(grid) ? PuffFlats.AROUND * box + PuffFlats.reachOfOne(grid) : FLAT_READS_AROUND * box;
        double minX = key.minX() - around;
        double minZ = key.minZ() - around;
        double maxX = key.minX() + key.widthBlocks() + around;
        double maxZ = key.minZ() + key.widthBlocks() + around;
        LayeredWeather.Span now = weather.over(minX, minZ, maxX, maxZ);
        LayeredWeather.Span was = before.over(minX, minZ, maxX, maxZ);
        boolean sameDeck = now.evenDeck() && was.evenDeck() && now.leastDeck == was.leastDeck;
        boolean sameStorm = now.evenStorm() && was.evenStorm() && now.leastStorm == was.leastStorm;
        if (sameDeck && sameStorm || weather.sameStormsOver(before, minX, minZ, maxX, maxZ)) {
            return sameLooks ? Change.NONE : Change.DARKNESS;
        }
        // A deck is thicker the stormier it is, in whole steps; the levels above have none.
        boolean sameThickness = key.grid() != 0 || deckStormSteps(now.leastStorm) == deckStormSteps(now.mostStorm)
            && deckStormSteps(was.leastStorm) == deckStormSteps(was.mostStorm)
            && deckStormSteps(now.leastStorm) == deckStormSteps(was.leastStorm);
        return sameDeck && sameThickness ? Change.DARKNESS : Change.ANY;
    }

    /**
     * Fills a chunk from one with the same boxes, as stormy as this sky has them ({@link Change#DARKNESS}).
     *
     * @param overlapping what {@link #bodiesIn} gives for the chunk
     */
    void darken(ChunkKey key, ChunkVoxels from, ChunkVoxels into, Scratch scratch, List<LayeredBodies.Standing> overlapping) {
        System.arraycopy(from.low, 0, into.low, 0, into.low.length);
        System.arraycopy(from.high, 0, into.high, 0, into.high.length);
        System.arraycopy(from.weathered, 0, into.weathered, 0, into.weathered.length);
        LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
        int scale = key.scale();
        double box = (double) grid.cell() * scale;
        LayeredWeather near = weather.within(key.minX() - box, key.minZ() - box, key.minX() + key.widthBlocks() + box,
            key.minZ() + key.widthBlocks() + box);
        LayeredWeather.Sample sample = scratch.weather;
        for (int z = -1; z <= ChunkKey.CELLS; z++) {
            for (int x = -1; x <= ChunkKey.CELLS; x++) {
                int index = ChunkVoxels.index(x, z);
                if ((into.low[index] | into.high[index]) == 0L) {
                    into.storm[index] = 0;
                    continue;
                }
                int cellX = key.firstCellX() + x * scale;
                int cellZ = key.firstCellZ() + z * scale;
                float bodyStorm = 0.0f;
                for (int at = 0; at < overlapping.size(); at++) {
                    LayeredBodies.Body body = overlapping.get(at).body();
                    if (body.covers(cellX + scale / 2, cellZ + scale / 2)) {
                        int column = body.index(cellX + scale / 2, cellZ + scale / 2);
                        if ((body.low()[column] | body.high()[column]) != 0L) {
                            bodyStorm = Math.max(bodyStorm, overlapping.get(at).storm() / 31.0f);
                        }
                    }
                }
                near.sample((cellX + scale * 0.5) * grid.cell(), (cellZ + scale * 0.5) * grid.cell(), sample);
                into.storm[index] = stormLevel(into.weathered[index], sample.storm, bodyStorm);
            }
        }
    }

    /** What a column holds of the weather's clouds ({@link ChunkVoxels#weathered}): none, a flat cloud, or a deck this thick or more. */
    private static final int NO_WEATHER = 0;
    private static final int FLAT = 1;
    private static final int THINNEST_DECK = 2;
    private static final int DECK_SHADES = 6;

    /** How stormy a column is, 0 to 31: a deck by its thickness, a flat cloud half as much as the sky, a body as its middle. */
    private static byte stormLevel(int weathered, float storm, float bodyStorm) {
        float level = switch (weathered) {
            case NO_WEATHER -> 0.0f;
            case FLAT -> storm * 0.5f;
            // Thinner parts of a deck are lighter underneath, so its underside isn't one even slab.
            default -> storm * (0.55f + 0.45f * ((weathered - THINNEST_DECK) / (float) DECK_SHADES));
        };
        return (byte) Math.round(Math.clamp(Math.max(level, bodyStorm), 0.0f, 1.0f) * 31.0f);
    }

    /** @param overlapping what {@link #bodiesIn} gives for the chunk */
    void sample(ChunkKey key, ChunkVoxels into, Scratch scratch, List<LayeredBodies.Standing> overlapping) {
        into.clear();
        LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
        int scale = key.scale();
        double box = (double) grid.cell() * scale;
        double minX = key.minX() - box;
        double minZ = key.minZ() - box;
        double maxX = key.minX() + key.widthBlocks() + box;
        double maxZ = key.minZ() + key.widthBlocks() + box;
        // Rounded flat clouds look at the columns round the apron too.
        double margin = rounded ? box * ROUNDING_REACH : 0.0;
        // The columns only need the storms over the chunk; each body reads the whole sky at its own
        // middle, so it comes out the same from whichever chunk asks for it.
        LayeredWeather near = weather.within(minX - margin, minZ - margin, maxX + margin, maxZ + margin);
        LayeredWeather.Sample sample = scratch.weather;
        int puffOctaves = flatOctaves(puffFeature[grid.index()], box);
        int patchOctaves = flatOctaves(patchFeature[grid.index()], box);
        int deckOctaves = LayeredNoise.octavesFor(DECK_FEATURE, box);
        boolean puffs = fair.puffed() && PuffFlats.drawn(grid);
        boolean waved = ridesWave(grid);
        PuffColumns puffColumns = puffs ? puffFlat(key, grid, puffOctaves, patchOctaves, scratch) : null;
        RoundedColumns roundedColumns = rounded && !puffs ? roundedFlat(key, grid, near, puffOctaves, patchOctaves, scratch) : null;
        boolean[] besideBody = waved && !overlapping.isEmpty() ? besideBodies(key, overlapping) : null;

        for (int z = -1; z <= ChunkKey.CELLS; z++) {
            for (int x = -1; x <= ChunkKey.CELLS; x++) {
                int baseCellX = (key.firstCellX() / scale + x) * scale;
                int baseCellZ = (key.firstCellZ() / scale + z) * scale;
                double pointX = (baseCellX + scale * 0.5) * grid.cell();
                double pointZ = (baseCellZ + scale * 0.5) * grid.cell();
                int index = ChunkVoxels.index(x, z);
                if (roundedColumns != null) {
                    sample.deck = roundedColumns.deck[index];
                    sample.storm = roundedColumns.storm[index];
                } else {
                    near.sample(pointX, pointZ, sample);
                }
                long low = 0L;
                long high = 0L;
                int weathered = NO_WEATHER;
                long bodyLow = 0L;
                long bodyHigh = 0L;
                float bodyStorm = 0.0f;
                if (key.grid() == 0) {
                    int cellX = baseCellX + scale / 2;
                    int cellZ = baseCellZ + scale / 2;
                    for (LayeredBodies.Standing standing : overlapping) {
                        LayeredBodies.Body body = standing.body();
                        if (body.covers(cellX, cellZ)) {
                            int column = body.index(cellX, cellZ);
                            if ((body.low()[column] | body.high()[column]) != 0L) {
                                bodyLow |= body.low()[column];
                                bodyHigh |= body.high()[column];
                                bodyStorm = Math.max(bodyStorm, standing.storm() / 31.0f);
                            }
                        }
                    }
                }
                // Since 1.7.0 a body's underside may lie over the floor: a flat cloud under it would fill in its relief box
                // by box along the flat cloud's outline, so there the body's own underside is the cloud's.
                int bodyBottom = Long.numberOfTrailingZeros(bodyLow);
                boolean raisedBody = rounded && !puffs && bodyBottom > 0 && bodyBottom <= RoundedSurface.HIGHEST_UNDERSIDE;
                if (puffColumns != null) {
                    low = puffColumns.low[(x + PuffFlats.AROUND) + (z + PuffFlats.AROUND) * puffColumns.width];
                    weathered = low != 0L ? FLAT : NO_WEATHER;
                }
                int flat = puffColumns != null ? 0 : roundedColumns != null ? roundedColumns.flat[index]
                    : flatSteps(grid, pointX, pointZ, puffOctaves, patchOctaves, sample.deck);
                if (flat > 0 && !raisedBody) {
                    int raised = waved ? wave(grid, pointX, pointZ).steps : 0;
                    // A raised flat cloud beside a body would hang its floor off the body's: it gives way to the body.
                    if (raised > 0 && besideBody != null && besideBody[ChunkVoxels.index(x, z)]) {
                        flat = 0;
                    } else {
                        // A thickened middle (since 1.6.0) stays inside its level's room however high the wave lifts it.
                        flat = Math.min(flat, room(grid) - raised);
                        low = StepBits.lowRange(raised, raised + flat);
                        weathered = FLAT;
                    }
                }
                if (key.grid() == 0) {
                    int deck = deckSpan(pointX, pointZ, deckOctaves, sample);
                    if (deck != 0) {
                        int base = deck >>> 8;
                        int top = deck & 0xFF;
                        low |= StepBits.lowRange(base, top);
                        weathered = THINNEST_DECK + Math.clamp(top - base - 2, 0, DECK_SHADES);
                        if (raisedBody) {
                            // A deck under a body's lifted underside joins it, so no gap opens between the two: the rain
                            // still falls from one cloud, and the deck's own underside is the ceiling.
                            low |= StepBits.lowRange(top, bodyBottom);
                        }
                    }
                    boolean joined = puffs && low != 0L && (bodyLow | bodyHigh) != 0L;
                    low |= bodyLow;
                    high |= bodyHigh;
                    if (joined) {
                        // A flat cloud or a deck a step or two under a body joins it: a slit that thin would read as a crack.
                        low |= StepBits.gapsUpTo(low, high, MOST_JOINED_GAP);
                    }
                }
                into.low[index] = low;
                into.high[index] = high;
                into.weathered[index] = (byte) weathered;
                into.storm[index] = stormLevel(weathered, sample.storm, bodyStorm);
            }
        }
    }

    /**
     * A chunk's flat clouds, apron included (indexed as {@link ChunkVoxels#index}), with their outlines rounded: a broad
     * cloud's square corners are cut, lone boxes dropped, notches and pinholes filled, and the rim kept a step thick, so
     * the outlines curve rather than turn at right angles. Each column looks only at the columns within
     * {@link #ROUNDING_REACH} of it, so neighbouring chunks agree on their shared columns. The weather it reads at each
     * column is kept, so the chunk's columns are not sampled twice.
     */
    private RoundedColumns roundedFlat(ChunkKey key, LayeredLevels.Grid grid, LayeredWeather near, int puffOctaves, int patchOctaves,
                                      Scratch scratch) {
        FlatPatch patch = new FlatPatch(key, grid, near, puffOctaves, patchOctaves, scratch);
        RoundedColumns columns = scratch.rounded;
        for (int z = -1; z <= ChunkKey.CELLS; z++) {
            for (int x = -1; x <= ChunkKey.CELLS; x++) {
                int at = patch.at(x, z);
                int index = ChunkVoxels.index(x, z);
                columns.flat[index] = roundedSteps(patch, at);
                columns.deck[index] = patch.decks[at];
                columns.storm[index] = patch.storms[at];
            }
        }
        return columns;
    }

    /** A chunk's flat clouds as puffs ({@link PuffFlats}), since 1.9.0 on the low and middle levels of the puffed sky. */
    private PuffColumns puffFlat(ChunkKey key, LayeredLevels.Grid grid, int puffOctaves, int patchOctaves, Scratch scratch) {
        LayeredWeather.Sample sample = scratch.weather;
        double around = flatReadsAround(key);
        LayeredWeather near = weather.within(key.minX() - around, key.minZ() - around, key.minX() + key.widthBlocks() + around,
            key.minZ() + key.widthBlocks() + around);
        return PuffFlats.columns(key, grid, gridSeed(grid.index()), headingCos[grid.index()], headingSin[grid.index()], room(grid), scratch.puffs, (x, z) -> {
            near.sample(x, z, sample);
            return patchDepth(grid, x, z, puffOctaves, patchOctaves, sample.deck);
        });
    }

    /**
     * How deep inside a patch of a level's flat cloud a point lies, 0 or less outside and up to 1 in the middle: the deeper
     * of the level's two noises, the puffs' and the large patches', which between them have the sizes the settings ask for.
     */
    private double patchDepth(LayeredLevels.Grid grid, double x, double z, int puffOctaves, int patchOctaves, float deck) {
        double most = PuffFlats.patchCover(grid, Math.min(fairAmount(grid, x, z, deck, 1.0) * MOST_CROWDING_GAIN, MOST_FLAT_COVER));
        if (most <= 0.0) {
            return 0.0;
        }
        long gridSeed = gridSeed(grid.index());
        double puffNoise = flatNoise(grid, gridSeed, puffFeature[grid.index()], puffOctaves, x, z);
        double patchNoise = patchShare == 0.0 ? 1.0 : flatNoise(grid, LayeredNoise.hash(gridSeed, 0xB16), patchFeature[grid.index()], patchOctaves, x, z);
        if (puffNoise >= puffAmount(most) && patchNoise >= most * patchShare) {
            return 0.0;
        }
        double amount = PuffFlats.patchCover(grid, Math.min(fairAmount(grid, x, z, deck, crowding(grid, x, z, deck)), MOST_FLAT_COVER));
        double puffs = 1.0 - puffNoise / puffAmount(amount);
        double patches = patchShare == 0.0 ? 0.0 : 1.0 - patchNoise / (amount * patchShare);
        return Math.max(puffs, patches);
    }

    /** A chunk's rounded flat clouds and the weather read at each of its columns, apron included. */
    private static final class RoundedColumns {
        final int[] flat = new int[ChunkVoxels.SPAN * ChunkVoxels.SPAN];
        final float[] deck = new float[ChunkVoxels.SPAN * ChunkVoxels.SPAN];
        final float[] storm = new float[ChunkVoxels.SPAN * ChunkVoxels.SPAN];
    }

    /**
     * The unrounded flat clouds round a chunk, for rounding them: the chunk, its apron and the ring round that sampled at
     * once, with the weather read at each column kept; the furthest ring only where a corner test asks for it, which is
     * seldom, so rounding costs little more than the columns themselves.
     */
    private final class FlatPatch {
        private static final int UNSAMPLED = -1;
        private final ChunkKey key;
        private final LayeredLevels.Grid grid;
        private final LayeredWeather near;
        private final int puffOctaves;
        private final int patchOctaves;
        private final LayeredWeather.Sample sample;
        private static final int REACH = ROUNDING_REACH + 1;
        private static final int SPAN = ChunkKey.CELLS + 2 * REACH;
        static final int COLUMNS = SPAN * SPAN;
        final int span = SPAN;
        private final int[] raw;
        final float[] decks;
        final float[] storms;

        FlatPatch(ChunkKey key, LayeredLevels.Grid grid, LayeredWeather near, int puffOctaves, int patchOctaves, Scratch scratch) {
            this.key = key;
            this.grid = grid;
            this.near = near;
            this.puffOctaves = puffOctaves;
            this.patchOctaves = patchOctaves;
            sample = scratch.weather;
            raw = scratch.patchSteps;
            decks = scratch.patchDecks;
            storms = scratch.patchStorms;
            Arrays.fill(raw, UNSAMPLED);
            for (int z = 1 - REACH; z < ChunkKey.CELLS + REACH - 1; z++) {
                for (int x = 1 - REACH; x < ChunkKey.CELLS + REACH - 1; x++) {
                    sampleAt(at(x, z));
                }
            }
        }

        /** Where a column of the chunk (−1 and {@link ChunkKey#CELLS} the apron) is in the patch. */
        int at(int x, int z) {
            return (x + REACH) + (z + REACH) * span;
        }

        int steps(int at) {
            if (raw[at] == UNSAMPLED) {
                sampleAt(at);
            }
            return raw[at];
        }

        private void sampleAt(int at) {
            int scale = key.scale();
            int x = at % span - REACH;
            int z = at / span - REACH;
            double pointX = ((key.firstCellX() / scale + x) * scale + scale * 0.5) * grid.cell();
            double pointZ = ((key.firstCellZ() / scale + z) * scale + scale * 0.5) * grid.cell();
            near.sample(pointX, pointZ, sample);
            raw[at] = flatSteps(grid, pointX, pointZ, puffOctaves, patchOctaves, sample.deck);
            decks[at] = sample.deck;
            storms[at] = sample.storm;
        }
    }

    /**
     * Since 1.6.0, whether a column belongs to a crumb of cloud: fewer than {@link #LEAST_CLOUD_COLUMNS} of the columns
     * within {@link #ROUNDING_REACH} of it hold cloud, so it is a cloud of a few boxes, or a thin strand off one.
     */
    private static boolean isCrumb(FlatPatch patch, int at) {
        int clouded = 0;
        for (int dz = -ROUNDING_REACH; dz <= ROUNDING_REACH; dz++) {
            for (int dx = -ROUNDING_REACH; dx <= ROUNDING_REACH; dx++) {
                if (patch.steps(at + dx + dz * patch.span) > 0 && ++clouded >= LEAST_CLOUD_COLUMNS) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A column's flat cloud with its outline rounded ({@link #roundedFlat}), from the unrounded columns round it. */
    private static int roundedSteps(FlatPatch patch, int at) {
        int span = patch.span;
        int here = patch.steps(at);
        int sides = (patch.steps(at - 1) > 0 ? 1 : 0) + (patch.steps(at + 1) > 0 ? 1 : 0) + (patch.steps(at - span) > 0 ? 1 : 0)
            + (patch.steps(at + span) > 0 ? 1 : 0);
        if (here == 0) {
            // A notch in an edge, or a pinhole.
            return sides >= 3 ? 1 : 0;
        }
        if (sides == 0 && patch.steps(at - span - 1) == 0 && patch.steps(at - span + 1) == 0 && patch.steps(at + span - 1) == 0
            && patch.steps(at + span + 1) == 0) {
            return 0;
        }
        if (isCrumb(patch, at)) {
            return 0;
        }
        for (int cornerX = -1; cornerX <= 1; cornerX += 2) {
            for (int cornerZ = -span; cornerZ <= span; cornerZ += 2 * span) {
                // Open on two sides that meet, and cloud at least two deep on the other two: the corner of a broad cloud.
                boolean open = patch.steps(at + cornerX) == 0 && patch.steps(at + cornerZ) == 0 && patch.steps(at + cornerX + cornerZ) == 0;
                if (open && patch.steps(at - cornerX) > 0 && patch.steps(at - cornerZ) > 0 && patch.steps(at - cornerX - cornerZ) > 0
                    && patch.steps(at - 2 * cornerX) > 0 && patch.steps(at - 2 * cornerZ) > 0) {
                    return 0;
                }
            }
        }
        return sides < 4 ? 1 : here;
    }

    /**
     * How many steps thick a level's flat cloud is at a point, or 0 for none.
     *
     * @param deck the deck at the point, which thickens or thins the level by its numbers
     */
    int flatSteps(LayeredLevels.Grid grid, double x, double z, int puffOctaves, int patchOctaves, float deck) {
        long gridSeed = gridSeed(grid.index());
        long patchSeed = LayeredNoise.hash(gridSeed, 0xB16);
        double gain = 1.0;
        if (rounded) {
            gain = ROUNDED_COVER_GAIN * SIZES_COVER_GAIN[grid.index()];
            if (waves(grid)) {
                gain *= wave(grid, x, z).keep;
            }
        }
        double amount = fairAmount(grid, x, z, deck, 1.0) * gain;
        if (amount <= 0.0) {
            return 0;
        }
        double puffNoise = flatNoise(grid, gridSeed, puffFeature[grid.index()], puffOctaves, x, z);
        double patchNoise = patchShare == 0.0 ? 1.0 : flatNoise(grid, patchSeed, patchFeature[grid.index()], patchOctaves, x, z);
        if (rounded && grid.index() + 1 < levels) {
            // The level above is read only where a cloud could stand with the most the crowding ever gives, which is a
            // small share of the sky; elsewhere there is none either way.
            double most = Math.min(amount * MOST_CROWDING_GAIN, MOST_FLAT_COVER);
            if (puffNoise >= puffAmount(most) && patchNoise >= most * patchShare) {
                return 0;
            }
            amount = fairAmount(grid, x, z, deck, crowding(grid, x, z, deck)) * gain;
        }
        amount = Math.min(amount, MOST_FLAT_COVER);
        // With size variation, two noises of different sizes, their covers chosen so that together (each lying
        // independently of the other) they cover the same share of the sky as one would.
        double puffAmount = puffAmount(amount);
        double patchAmount = amount * patchShare;
        if (!rounded) {
            return Math.max(layerSteps(grid, puffNoise, puffAmount), patchShare == 0.0 ? 0 : layerSteps(grid, patchNoise, patchAmount));
        }
        int puffs = roundedLayerSteps(grid, puffNoise, gridSeed, puffFeature[grid.index()], puffAmount, x, z);
        int patches = patchShare == 0.0 ? 0 : roundedLayerSteps(grid, patchNoise, patchSeed, patchFeature[grid.index()], patchAmount, x, z);
        return Math.max(puffs, patches);
    }

    /** The share of the sky the puffs cover for a level to cover {@code amount}, the large patches covering their part. */
    private double puffAmount(double amount) {
        double patchAmount = amount * patchShare;
        return (amount - patchAmount) / (1.0 - patchAmount);
    }

    /**
     * How much of a level's sky its fair-weather flat clouds ask to cover at a point, before the rounded sky's own changes.
     *
     * @param crowding how much likelier the level's cloud is there for the clouds of the level above ({@link #crowding})
     */
    private double fairAmount(LayeredLevels.Grid grid, double x, double z, float deck, double crowding) {
        long gridSeed = gridSeed(grid.index());
        double region = LayeredNoise.value(LayeredNoise.hash(gridSeed, 0x2E61), x / REGION_SIZE, z / REGION_SIZE);
        // The density thins or thickens the fair-weather cover; as the overcast closes in it goes back to the weather's own.
        double levelShare = (grid.index() == 0 ? amounts.lowFlat() : amounts.flat()) * keep(x, z)
            * thinning.keepFlat(grid.index(), x, z) * crowding;
        double fairShare = levelShare + (1.0 - levelShare) * deck;
        double amount = grid.cover() * fairShare * (0.25 + 1.5 * region);
        return amount * (1.0 + (grid.inRain() - 1.0) * deck);
    }

    /** The share of its fair-weather cloud a point keeps, for the sky's clear patches and the cover asked for. */
    private double keep(double x, double z) {
        return clearPatches.keep(x, z) * cover.keep(x, z);
    }

    /**
     * How many steps thick one noise's flat cloud is at a point, or 0 for none, where it covers {@code amount} of the sky.
     *
     * @param share the noise there ({@link #flatNoise})
     */
    private static int layerSteps(LayeredLevels.Grid grid, double share, double amount) {
        if (share >= amount) {
            return 0;
        }
        // Thickest in the middle of a cloud, where the noise is furthest under the cut.
        int steps = 1 + (int) ((amount - share) / amount * grid.flatSteps() * 1.4);
        return Math.min(steps, grid.flatSteps());
    }

    /** One of a level's flat-cloud noises at a point, as an even share, drawn out along the level's heading. */
    private double flatNoise(LayeredLevels.Grid grid, long noiseSeed, double feature, int octaves, double x, double z) {
        double cos = headingCos[grid.index()];
        double sin = headingSin[grid.index()];
        double stretchRoot = Math.sqrt(grid.stretch());
        double along = (x * cos + z * sin) / (feature * stretchRoot);
        double across = (z * cos - x * sin) / (feature / stretchRoot);
        return LayeredNoise.evenFractal(noiseSeed, along, across, octaves);
    }

    /** How many octaves a level's flat-cloud noise of this size has in boxes this wide: the rounded sky's leave out the finest. */
    private int flatOctaves(double feature, double box) {
        int octaves = LayeredNoise.octavesFor(feature, box);
        return rounded ? Math.max(1, octaves - ROUNDED_FINEST_LEFT_OUT) : octaves;
    }

    /**
     * Since 1.6.0, how many steps thick one noise's rounded flat cloud is at a point, or 0 for none. Its noise without the
     * finer octaves tells how broad the cloud is round the point:
     * <ul>
     *   <li>where that lies well over the cut, only the fine octaves dipped under it, a crumb of a box or two off any
     *   cloud: there is none;</li>
     *   <li>on the low level, where it lies deep under the cut, the middle of a broad cloud: a step or two over the full
     *   thickness, so the medium and large clouds heap up in their middle while the small ones, and every rim, stay one
     *   or two steps thick.</li>
     * </ul>
     */
    private int roundedLayerSteps(LayeredLevels.Grid grid, double share, long noiseSeed, double feature, double amount, double x, double z) {
        int steps = layerSteps(grid, share, amount);
        if (steps == 0) {
            return 0;
        }
        double broad = flatNoise(grid, noiseSeed, feature, BROAD_OCTAVES, x, z);
        if (broad >= amount * CRUMB_REACH) {
            return 0;
        }
        if (grid.index() != 0 || steps < grid.flatSteps()) {
            return steps;
        }
        // Deep in both: the fine noise too, so a small cloud lying in a broad one's hollow stays thin.
        double depth = (amount - Math.max(broad, share)) / amount;
        if (depth < THICKER_FROM) {
            return steps;
        }
        return steps + Math.min(1 + (int) ((depth - THICKER_FROM) / THICKER_STEP), MOST_THICKER);
    }

    /**
     * Since 1.6.0, in the rounded sky: how much likelier a level's fair-weather cloud is at a point for the level above's
     * clouds there, a multiple of its cover. Under the level above's cloud (its noise read without the finer octaves, so a
     * little round each cloud too) a level's clouds are {@link #CROWDING} less likely, and a little likelier elsewhere by
     * as much as makes up for it, so the level covers what it did and only stacks less. Eases off as the overcast closes
     * in, and is 1 for the highest level shown, which has nothing over it.
     */
    double crowding(LayeredLevels.Grid grid, double x, double z, float deck) {
        int above = grid.index() + 1;
        if (!rounded || above >= levels || deck >= 1.0f) {
            return 1.0;
        }
        LayeredLevels.Grid over = LayeredLevels.grid(above);
        double amount = Math.min(fairAmount(over, x, z, deck, 1.0) * ROUNDED_COVER_GAIN * SIZES_COVER_GAIN[above], MOST_FLAT_COVER);
        if (amount <= 0.0) {
            return 1.0;
        }
        long overSeed = gridSeed(above);
        boolean clouded;
        if (patchShare == 0.0) {
            clouded = flatNoise(over, overSeed, puffFeature[above], BROAD_OCTAVES, x, z) < amount;
        } else {
            // As the level above's own two noises share its cover, so that it is clouded over exactly that share.
            double patchAmount = amount * patchShare;
            double puffAmount = (amount - patchAmount) / (1.0 - patchAmount);
            clouded = flatNoise(over, overSeed, puffFeature[above], BROAD_OCTAVES, x, z) < puffAmount
                || flatNoise(over, LayeredNoise.hash(overSeed, 0xB16), patchFeature[above], BROAD_OCTAVES, x, z) < patchAmount;
        }
        double crowding = CROWDING * (1.0 - deck);
        return (clouded ? 1.0 - crowding : 1.0) / (1.0 - crowding * amount);
    }

    /**
     * The deck at a point as its lowest step (high byte) and the step over its top (low byte), or
     * 0 for none. Its underside is stepped: pockets where it is lifted a step or two, so from below a
     * storm's ceiling has terraces and lighter thin parts rather than one flat slab; it is thicker
     * toward a storm's middle and the stormier.
     */
    private int deckSpan(double x, double z, int octaves, LayeredWeather.Sample sample) {
        float amount = sample.deck * DECK_COVER;
        if (amount <= 0.0f) {
            return 0;
        }
        long deckSeed = LayeredNoise.hash(seed, 0xDEC4);
        double share = LayeredNoise.evenFractal(deckSeed, x / DECK_FEATURE, z / DECK_FEATURE, octaves);
        if (share >= amount) {
            return 0;
        }
        double inside = Math.clamp((amount - share) / 0.3, 0.0, 1.0);
        int lumps = LayeredNoise.octavesFor(DECK_UNDERSIDE, DECK_UNDERSIDE / 4.0);
        double underside = LayeredNoise.evenFractal(LayeredNoise.hash(deckSeed, 1), x / DECK_UNDERSIDE, z / DECK_UNDERSIDE, Math.min(octaves, lumps));
        double swell = LayeredNoise.evenFractal(LayeredNoise.hash(deckSeed, 2), x / (DECK_UNDERSIDE * 2.0), z / (DECK_UNDERSIDE * 2.0),
            Math.min(octaves, lumps));
        // Lifted most near the edge, where the deck thins out, and in pockets all over.
        int base = (int) Math.floor(underside * 2.6 + (1.0 - inside) * 0.8);
        base = Math.clamp(base, 0, 2);
        int thickness = 3 + (int) (inside * 3.0) + deckStormSteps(sample.storm) + (int) Math.round((swell - 0.5) * 4.0);
        int top = Math.min(base + Math.max(thickness, 3), LayeredLevels.LOW_LEVEL_STEPS);
        return base << 8 | top;
    }

    /** How many steps thicker a deck is for how stormy it is. */
    private static int deckStormSteps(float storm) {
        return Math.round(storm * 2.0f);
    }

    /**
     * How much more cover rounded flat clouds ask for before their outlines are rounded, which trims them: so each level
     * covers what it did (RoundedShapesTest).
     */
    private static final double ROUNDED_COVER_GAIN = 1.08;
    /**
     * Since 1.6.0, how much more cover each level's rounded flat clouds ask for, so that with their crumbs left out and
     * the crowding each level covers what it did in 1.5.0 (CloudSizesTest).
     */
    private static final double[] SIZES_COVER_GAIN = {1.09, 1.01, 1.035, 1.06};
    /** The most of a level's sky its flat clouds may cover at a point. */
    private static final double MOST_FLAT_COVER = 0.92;

    /**
     * Since 1.6.0, the rounded sky's flat clouds are this much broader for their level: the puffs the most, the high
     * levels' finest the most of all, and the patches a little.
     */
    private static final double[] ROUNDED_PUFF_GROWTH = {1.4, 1.3, 1.6, 1.8};
    private static final double ROUNDED_PATCH_GROWTH = 1.15;
    /**
     * Since 1.6.0, the rounded sky's flat-cloud noise leaves out this many of its finest octaves, which made the ragged
     * crumbs of a box or two round the clouds' edges.
     */
    private static final int ROUNDED_FINEST_LEFT_OUT = 1;
    /** How many octaves a flat cloud's noise is read with to tell how broad the cloud is round a point, or the level above's. */
    private static final int BROAD_OCTAVES = 2;
    /** Since 1.6.0, the fewest of the 25 columns round a rounded flat cloud's column that hold cloud, or it is left out. */
    private static final int LEAST_CLOUD_COLUMNS = 8;
    /** Since 1.6.0: a flat cloud's column is a crumb, and left out, where its broad noise lies past this many times its cover. */
    private static final double CRUMB_REACH = 2.0;
    /**
     * Since 1.6.0: a low flat cloud's middle is a step thicker where its broad noise lies this share of its cover under the
     * cut, another for each further {@link #THICKER_STEP}, up to {@link #MOST_THICKER} steps.
     */
    private static final double THICKER_FROM = 0.6;
    private static final double THICKER_STEP = 0.25;
    private static final int MOST_THICKER = 2;
    /**
     * Since 1.6.0: how much less likely a level's cloud is under the level above's (a share, so 0.3 is 30 % less likely
     * there), made up for elsewhere. Mild on purpose: a level's clouds still often stand under the level above's.
     */
    static final double CROWDING = 0.3;
    /** The most the crowding ever raises a level's cover by at a point, where nothing is over it. */
    private static final double MOST_CROWDING_GAIN = 1.0 / (1.0 - CROWDING * MOST_FLAT_COVER);
    /** How many columns round itself a rounded flat cloud's column looks at to round its outline. */
    private static final int ROUNDING_REACH = 2;
    /** How many boxes outside a chunk its flat clouds are read at the most: past the apron and the ring that is rounded over. */
    static final int FLAT_READS_AROUND = ROUNDING_REACH + 3;

    /** How many steps of a level the flat clouds older than the puffs keep to, whatever the grid holds since. */
    private static final int LAYER_ROOM = 4;

    /** How many steps a level's flat clouds may stand up to over its floor: the low level's own share of its tall grid. */
    private int room(LayeredLevels.Grid grid) {
        if (grid.index() == 0) {
            return LayeredLevels.LOW_LEVEL_STEPS;
        }
        return fair.puffed() ? grid.steps() : Math.min(grid.steps(), LAYER_ROOM);
    }

    /** Whether a level's flat clouds ride the height wave: the low and middle levels; the high levels' wisps stay as they are. */
    static boolean waves(LayeredLevels.Grid grid) {
        return grid.index() <= 1;
    }

    /**
     * The height wave under a level's flat clouds at a point: a smooth field a few clouds long, cut into whole steps (0
     * to {@link #WAVE_STEPS} − 1 up from the level's floor), and how much of the flat cover is kept there. Where the
     * field crosses from one step to the next the cover thins to nothing in a lane a few boxes wide, so a cloud never
     * straddles two heights: every cloud is lifted whole. The cover is raised a little elsewhere to make up for the lanes.
     */
    Wave wave(LayeredLevels.Grid grid, double x, double z) {
        long waveSeed = LayeredNoise.hash(gridSeed(grid.index()), 0x3A7E);
        double size = grid.feature() * WAVE_LENGTH;
        double here = WAVE_STEPS * LayeredNoise.evenFractal(waveSeed, x / size, z / size, 1);
        int steps = Math.min((int) here, WAVE_STEPS - 1);
        // How far to the nearest change of step, in blocks: the field's distance to it over how fast it changes.
        double toChange = Double.MAX_VALUE;
        for (int change = 1; change < WAVE_STEPS; change++) {
            toChange = Math.min(toChange, Math.abs(here - change));
        }
        double nudge = grid.cell() * 0.5;
        double slopeX = (WAVE_STEPS * LayeredNoise.evenFractal(waveSeed, (x + nudge) / size, z / size, 1) - here) / nudge;
        double slopeZ = (WAVE_STEPS * LayeredNoise.evenFractal(waveSeed, x / size, (z + nudge) / size, 1) - here) / nudge;
        double slope = Math.hypot(slopeX, slopeZ);
        double blocks = slope > 0.0 ? toChange / slope : Double.MAX_VALUE;
        double clear = grid.cell() * WAVE_LANE_CLEAR;
        double t = Math.clamp((blocks - clear) / (grid.cell() * WAVE_LANE_RAMP), 0.0, 1.0);
        return new Wave(steps, t * t * (3.0 - 2.0 * t) * WAVE_COVER_GAIN[grid.index()]);
    }

    /** The wave at a point: how many steps up the flat cloud is lifted, and the share of its cover kept. */
    record Wave(int steps, double keep) {
    }

    /**
     * Which columns of a chunk, apron included (indexed as {@link ChunkVoxels#index}), are a body's or beside one through a
     * side.
     */
    private static boolean[] besideBodies(ChunkKey key, List<LayeredBodies.Standing> overlapping) {
        int scale = key.scale();
        int span = ChunkVoxels.SPAN + 2;
        boolean[] body = new boolean[span * span];
        for (int z = -2; z <= ChunkKey.CELLS + 1; z++) {
            for (int x = -2; x <= ChunkKey.CELLS + 1; x++) {
                int cellX = (key.firstCellX() / scale + x) * scale + scale / 2;
                int cellZ = (key.firstCellZ() / scale + z) * scale + scale / 2;
                for (LayeredBodies.Standing standing : overlapping) {
                    LayeredBodies.Body each = standing.body();
                    if (each.covers(cellX, cellZ)) {
                        int column = each.index(cellX, cellZ);
                        if ((each.low()[column] | each.high()[column]) != 0L) {
                            body[(x + 2) + (z + 2) * span] = true;
                            break;
                        }
                    }
                }
            }
        }
        boolean[] beside = new boolean[ChunkVoxels.SPAN * ChunkVoxels.SPAN];
        for (int z = -1; z <= ChunkKey.CELLS; z++) {
            for (int x = -1; x <= ChunkKey.CELLS; x++) {
                int at = (x + 2) + (z + 2) * span;
                beside[ChunkVoxels.index(x, z)] = body[at] || body[at - 1] || body[at + 1] || body[at - span] || body[at + span];
            }
        }
        return beside;
    }

    /** How many whole steps the height wave spans: a flat cloud stands 0, 1 or 2 steps over its level's floor. */
    static final int WAVE_STEPS = 3;
    /** The wave's length against the level's flat-cloud size: a few clouds from one rise to the next. */
    private static final double WAVE_LENGTH = 5.0;
    /** Where the wave changes step, the cover is nothing for this many boxes either side, then comes back over this many. */
    private static final double WAVE_LANE_CLEAR = 2.0;
    private static final double WAVE_LANE_RAMP = 2.0;
    /**
     * How much more cover the low and middle levels ask for away from the lanes, so each covers what it did
     * (RoundedShapesTest): the low level's lanes take a larger share of its shorter wave.
     */
    private static final double[] WAVE_COVER_GAIN = {1.17, 1.09};

    /** Since 1.9.0, a gap of this many steps or fewer between a puffed body and the flat cloud or deck under it is filled. */
    private static final int MOST_JOINED_GAP = 2;

    /** The size of a deck's underside pockets, in blocks. */
    private static final double DECK_UNDERSIDE = 72.0;

    /** The bodies that can reach into a rectangle of cloud space, from both lattices. */
    private List<LayeredBodies.Standing> bodiesOver(double minX, double minZ, double maxX, double maxZ, double box,
                                                 LayeredWeather.Sample scratch) {
        List<LayeredBodies.Standing> found = new ArrayList<>();
        double smallest = box * SMALLEST_BODY_SHARE;
        collect(false, LayeredBodies.FAIR_SPACING, fairFarthest(), minX, minZ, maxX, maxZ, smallest, scratch, found);
        // Storm bodies only stand where a storm is.
        double around = LayeredBodies.STORM_FARTHEST + LayeredBodies.STORM_SPACING;
        if (weather.touches(minX - around, minZ - around, maxX + around, maxZ + around)) {
            collect(true, LayeredBodies.STORM_SPACING, LayeredBodies.STORM_FARTHEST, minX, minZ, maxX, maxZ, smallest, scratch, found);
        }
        return found;
    }

    private void collect(boolean storm, int spacing, int farthest, double minX, double minZ, double maxX, double maxZ, double smallest,
                         LayeredWeather.Sample scratch, List<LayeredBodies.Standing> into) {
        int fromX = (int) Math.floor((minX - farthest) / spacing);
        int fromZ = (int) Math.floor((minZ - farthest) / spacing);
        int toX = (int) Math.floor((maxX + farthest) / spacing);
        int toZ = (int) Math.floor((maxZ + farthest) / spacing);
        int cell = LayeredLevels.grid(0).cell();
        for (int latticeZ = fromZ; latticeZ <= toZ; latticeZ++) {
            for (int latticeX = fromX; latticeX <= toX; latticeX++) {
                LayeredBodies.Standing standing = bodies.find(seed, storm, latticeX, latticeZ, weather, levels, build, scratch, fair,
                    amounts, kept, thinning, bodyCrowding);
                LayeredBodies.Body body = standing != null ? standing.body() : null;
                if (body == null || body.radiusBlocks() < smallest) {
                    continue;
                }
                double bodyMinX = (double) body.minX() * cell;
                double bodyMinZ = (double) body.minZ() * cell;
                if (bodyMinX > maxX || bodyMinZ > maxZ || bodyMinX + body.width() * cell < minX || bodyMinZ + body.depth() * cell < minZ) {
                    continue;
                }
                into.add(standing);
            }
        }
    }

    /** The low level's {@link #crowding} at a clump's or middling body's middle, for {@link LayeredBodies#get}. */
    private double bodyCrowding(double x, double z, float deck) {
        return crowding(LayeredLevels.grid(0), x, z, deck);
    }

    private long gridSeed(int grid) {
        return LayeredNoise.hash(seed, 0x6A1D + grid);
    }
}
