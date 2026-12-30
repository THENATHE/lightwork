package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds clouds of every kind in one shape set's skies. The fair-weather kinds are cut out of the sky the field answers,
 * each the whole of what a player sees as one cloud. A storm's masses merge with its deck and with each other there, so
 * those are the library's bodies on their own.
 */
final class ShapeSamples {
    /** A square of every level this many cells wide is searched for clouds in each sky. */
    private static final int SEARCHED_CELLS = 16 * ChunkKey.CELLS;
    /** A sky has hundreds of small flat clouds, so only this many of each level's are taken from one, to have them from several skies. */
    private static final int FLAT_PER_SKY = 16;
    private static final int DECK_SQUARE_CELLS = 2 * ChunkKey.CELLS;
    private static final int DECK_SQUARES_PER_SKY = 4;
    /** Storm bodies are taken from the lattice this far round the storm's middle, in blocks. */
    private static final int STORM_SEARCHED = 1_664;
    /** From this lift a body counts as raised by the storm: about a third, so the storm's weakest edge is left out. */
    private static final float LEAST_LIFT = 0.3f;

    /**
     * A cloud and what made it.
     *
     * @param place     names the same cloud in every shape set that has it: its kind, its sky and its lattice cell or place
     * @param body      the body in it, or null for a flat cloud, a deck or several bodies
     * @param flatColumns how many of its columns the bodies in it do not reach: flat cloud joined to them
     */
    record Sample(ShapeKind kind, int skyNumber, ShapeWeather weather, String place, CloudCells cells, Origin body, int bodies,
                  int flatColumns) {
    }

    /** Where a body comes from: its lattice cell and that cell's hash, its rank from smallest (0) to largest (1) and how far a storm lifts it. */
    record Origin(boolean storm, int latticeX, int latticeZ, long cellHash, double rank, float lift) {
    }

    private record Placed(Origin origin, LayeredBodies.Body body) {
    }

    private final FairClouds fair;
    private final FairClouds anvils;
    private final int enough;
    private final Map<ShapeKind, List<Sample>> found = new EnumMap<>(ShapeKind.class);
    /** The kinds the sky being searched is searched for: those without enough clouds from the skies before it. */
    private final Set<ShapeKind> wanted = EnumSet.allOf(ShapeKind.class);

    /**
     * @param anvils the settings whose anvils decide which storm masses count as having one in every set: rounded ones, whose
     *               masses have open air under nothing else
     * @param enough with this many clouds of a kind, no further sky is searched for it
     */
    ShapeSamples(FairClouds fair, FairClouds anvils, int enough) {
        this.fair = fair;
        this.anvils = anvils;
        this.enough = enough;
        for (ShapeKind kind : ShapeKind.values()) {
            if (kind.in(fair)) {
                found.put(kind, new ArrayList<>());
            }
        }
        wanted.retainAll(found.keySet());
    }

    Map<ShapeKind, List<Sample>> found() {
        return found;
    }

    void search(int skyNumber) {
        wanted.removeIf(kind -> found.get(kind).size() >= enough);
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            if (wanted.contains(ShapeKind.flatOn(grid.index())) || grid.index() == 0 && wantsAny(ShapeKind.HEAPS)) {
                fairClouds(skyNumber, grid.index());
            }
        }
        if (wanted.contains(ShapeKind.RAIN_MASS)) {
            stormBodies(skyNumber, ShapeWeather.RAIN);
        }
        if (wantsAny(ShapeKind.UNDER_THUNDER)) {
            stormBodies(skyNumber, ShapeWeather.THUNDER);
        }
        if (wanted.contains(ShapeKind.RAIN_DECK)) {
            deckSquares(skyNumber);
        }
    }

    private boolean wantsAny(Set<ShapeKind> kinds) {
        return kinds.stream().anyMatch(wanted::contains);
    }

    static LayeredField field(int skyNumber, ShapeWeather weather, FairClouds fair, LayeredBodies bodies, HorizonThinning thinning) {
        return new LayeredField(LayeredField.skySeed(skyNumber), LayeredLevels.MOST_LEVELS, weather.over(skyNumber), bodies, 1, fair, thinning);
    }

    private void fairClouds(int skyNumber, int grid) {
        LayeredBodies kept = new LayeredBodies();
        LayeredField field = field(skyNumber, ShapeWeather.CLEAR, fair, kept, HorizonThinning.NONE);
        SkyPieces sky = new SkyPieces(SkyPieces.sample(field, grid, -SEARCHED_CELLS / 2, SEARCHED_CELLS));
        Map<Integer, List<Placed>> bodiesIn = grid == 0 ? fairBodies(sky, skyNumber, field, kept) : Map.of();
        List<Sample> flat = new ArrayList<>();
        for (int piece = 0; piece < sky.pieces().size(); piece++) {
            CloudCells cells = sky.pieces().get(piece).cells();
            if (sky.pieces().get(piece).cut()) {
                continue;
            }
            List<Placed> bodies = bodiesIn.getOrDefault(piece, List.of());
            Origin only = bodies.size() == 1 ? bodies.getFirst().origin : null;
            ShapeKind kind = bodies.isEmpty() ? ShapeKind.flatOn(grid) : only == null ? ShapeKind.JOINED : ShapeKind.ofBody(only.rank, only.cellHash, fair);
            String place = only != null ? only.latticeX + "/" + only.latticeZ : cells.minX() + ":" + cells.minZ();
            Sample sample = new Sample(kind, skyNumber, ShapeWeather.CLEAR, place, cells, only, bodies.size(), columnsOutside(cells, bodies));
            if (bodies.isEmpty()) {
                flat.add(sample);
            } else {
                add(sample);
            }
        }
        flat.sort(Comparator.comparing(sample -> LayeredNoise.mix(sample.place.hashCode())));
        flat.stream().limit(FLAT_PER_SKY).forEach(this::add);
    }

    /** The bodies the field stood in a searched square, by the piece of sky that holds each. */
    private Map<Integer, List<Placed>> fairBodies(SkyPieces sky, int skyNumber, LayeredField field, LayeredBodies kept) {
        Map<Integer, List<Placed>> bodiesIn = new HashMap<>();
        int blocks = SEARCHED_CELLS / 2 * LayeredLevels.grid(0).cell();
        int reach = blocks + LayeredBodies.fairFarthest(fair);
        for (Placed placed : bodies(false, reach, skyNumber, ShapeWeather.CLEAR, field, kept, fair)) {
            int piece = sky.pieceOf(placed.body);
            if (piece >= 0) {
                bodiesIn.computeIfAbsent(piece, ignored -> new ArrayList<>()).add(placed);
            }
        }
        return bodiesIn;
    }

    private void stormBodies(int skyNumber, ShapeWeather weather) {
        LayeredBodies kept = new LayeredBodies();
        LayeredField field = field(skyNumber, weather, fair, kept, HorizonThinning.NONE);
        Map<String, Placed> rounded = new HashMap<>();
        for (Placed placed : bodies(true, STORM_SEARCHED, skyNumber, weather, field, kept, anvils)) {
            rounded.put(placed.origin.latticeX + "/" + placed.origin.latticeZ, placed);
        }
        for (Placed placed : bodies(true, STORM_SEARCHED, skyNumber, weather, field, kept, fair)) {
            if (placed.origin.lift < LEAST_LIFT) {
                continue;
            }
            Placed alike = rounded.get(placed.origin.latticeX + "/" + placed.origin.latticeZ);
            ShapeKind kind = weather == ShapeWeather.RAIN ? ShapeKind.RAIN_MASS
                : hasOpenAir(alike == null ? placed.body : alike.body) ? ShapeKind.STORM_ANVIL : ShapeKind.STORM_MASS;
            addBody(kind, skyNumber, weather, placed);
        }
        if (weather == ShapeWeather.THUNDER) {
            for (Placed placed : bodies(false, STORM_SEARCHED, skyNumber, weather, field, kept, fair)) {
                if (placed.origin.lift >= LEAST_LIFT && placed.origin.rank >= LayeredBodies.clumpsBelow(fair)) {
                    addBody(ShapeKind.LIFTED, skyNumber, weather, placed);
                }
            }
        }
    }

    /** Squares of the rain deck under vanilla's rain alone, away from any storm's core. */
    private void deckSquares(int skyNumber) {
        LayeredWeather rain = LayeredWeather.of(ShapeWeather.RAIN.over(skyNumber).overcast(), 0.35f, List.of());
        LayeredField field = new LayeredField(LayeredField.skySeed(skyNumber), LayeredLevels.MOST_LEVELS, rain, new LayeredBodies(), 1, fair);
        for (int square = 0; square < DECK_SQUARES_PER_SKY; square++) {
            int first = (square * 5 - 8) * ChunkKey.CELLS;
            CloudCells cells = SkyPieces.sample(field, 0, first, DECK_SQUARE_CELLS);
            if (cells.columns() > 0) {
                add(new Sample(ShapeKind.RAIN_DECK, skyNumber, ShapeWeather.RAIN, first + ":" + first, cells, null, 0, cells.columns()));
            }
        }
    }

    private void addBody(ShapeKind kind, int skyNumber, ShapeWeather weather, Placed placed) {
        add(new Sample(kind, skyNumber, weather, placed.origin.latticeX + "/" + placed.origin.latticeZ, CloudCells.of(placed.body),
            placed.origin, 1, 0));
    }

    private void add(Sample sample) {
        if (wanted.contains(sample.kind)) {
            found.get(sample.kind).add(sample);
        }
    }

    /** Every body of one lattice whose middle lies within {@code reach} blocks of cloud space's 0, 0, asked for as {@link LayeredField} does. */
    private static List<Placed> bodies(boolean storm, int reach, int skyNumber, ShapeWeather weather, LayeredField field, LayeredBodies kept,
                                       FairClouds fair) {
        long seed = LayeredField.skySeed(skyNumber);
        LayeredWeather over = weather.over(skyNumber);
        FairAmounts amounts = FairAmounts.of(fair, LayeredLevels.MOST_LEVELS);
        ClearPatches clearPatches = ClearPatches.of(seed, fair);
        LayeredWeather.Sample scratch = new LayeredWeather.Sample();
        int spacing = storm ? LayeredBodies.STORM_SPACING : LayeredBodies.FAIR_SPACING;
        int around = reach / spacing + 1;
        List<Placed> found = new ArrayList<>();
        for (int latticeZ = -around; latticeZ < around; latticeZ++) {
            for (int latticeX = -around; latticeX < around; latticeX++) {
                LayeredBodies.Body body = kept.get(seed, storm, latticeX, latticeZ, over, LayeredLevels.MOST_LEVELS, 1, scratch, fair, amounts,
                    clearPatches, HorizonThinning.NONE, (x, z, deck) -> field.crowding(LayeredLevels.grid(0), x, z, deck));
                if (body != null) {
                    // The library read the weather at the body's middle into the scratch sample, and its rank is the first draw of its hash.
                    long cellHash = LayeredNoise.hash(seed, storm ? 0x5704L : 0xFA14L, LayeredNoise.hash(latticeX, latticeZ));
                    double rank = LayeredNoise.unit(LayeredNoise.mix(cellHash + 0x9E3779B97F4A7C15L));
                    found.add(new Placed(new Origin(storm, latticeX, latticeZ, cellHash, rank, scratch.lift), body));
                }
            }
        }
        return found;
    }

    private static int columnsOutside(CloudCells cells, List<Placed> bodies) {
        int outside = 0;
        for (int column = 0; column < cells.low().length; column++) {
            if (cells.empty(column)) {
                continue;
            }
            int cellX = cells.minX() + column % cells.width();
            int cellZ = cells.minZ() + column / cells.width();
            boolean reached = false;
            for (Placed placed : bodies) {
                LayeredBodies.Body body = placed.body;
                reached |= body.covers(cellX, cellZ) && (body.low()[body.index(cellX, cellZ)] | body.high()[body.index(cellX, cellZ)]) != 0L;
            }
            outside += reached ? 0 : 1;
        }
        return outside;
    }

    /** Whether any column has open air between two parts, which among the rounded storm masses only an anvil makes. */
    private static boolean hasOpenAir(LayeredBodies.Body body) {
        for (int column = 0; column < body.low().length; column++) {
            long low = body.low()[column];
            long high = body.high()[column];
            if ((low | high) != 0L && StepBits.lowestRunTop(low, high) <= StepBits.highest(low, high)) {
                return true;
            }
        }
        return false;
    }
}
