package com.thenathe.layeredclouds;

/**
 * The flat clouds of the low and middle levels in the {@link FairClouds.Shapes#ONE_NINE} clouds: patches of overlapping
 * flattened puffs ({@link Puff}), each with a crown and a belly, a smaller lobe or two on its rim and a height of its own,
 * where the older shapes cut a noise at a level and laid one or two steps on a floor.
 *
 * <p>The puffs stand on a grid of cells in cloud space, each off its cell's middle, and the level's own noises say how deep
 * inside a patch each lies. Deep in a patch they are broad and run together, toward its edge they shrink and stand apart,
 * and outside there are none. So the low level's patches are lumpy small clouds, and the middle level's fields of rounded
 * cells with narrow gaps, some drawn out into rolls.
 *
 * <p>Which puffs there are depends only on where they stand, so chunks agree whatever their box width.
 */
final class PuffFlats {
    /**
     * How a level's puffs are laid out and how thick they are.
     *
     * @param spacing     how far apart they stand, in blocks
     * @param leastRadius the radius at a patch's edge, as a share of the spacing
     * @param mostRadius  the radius deep in a patch
     * @param lobes       how many smaller puffs each has on its rim
     * @param crown       how far the broadest stand over their middle, in steps
     * @param belly       how far they hang under it
     * @param floor       how high the lowest puff's middle lies over the level's floor, in steps
     * @param wave        how far the puffs' height wanders over a patch or two, in steps
     * @param sparse      how much of the sky its patches take up for each part its puffs cover, where that is next to none
     * @param full        the same where they cover most of it
     * @param filling     how soon it goes from the one to the other, as a cover
     */
    private record Layout(double spacing, double leastRadius, double mostRadius, int lobes, double crown, double belly, double floor, double wave,
                          double sparse, double full, double filling) {
    }

    /** The last three of each are measured, so that each level covers what the rounded sky's does (PuffedShapesTest). */
    private static final Layout LOW = new Layout(64.0, 0.41, 0.67, 2, 2.8, 1.5, 2.2, 2.6, 0.66, 1.05, 0.17);
    private static final Layout MIDDLE = new Layout(100.0, 0.36, 0.6, 2, 3.4, 1.7, 1.9, 2.8, 0.74, 1.11, 0.13);

    /** How far off its cell's middle a puff may stand, as a share of the spacing. */
    private static final double JITTER = 0.34;
    /** Every other row stands half a cell along, so four cells never meet in a cross. */
    private static final double ROW_SHIFT = 0.5;
    /** How much a puff's radius differs from its neighbours', up or down. */
    private static final double RADIUS_VARIES = 0.15;
    private static final double RIM = 0.3;
    /** The smaller puffs on a puff's rim: how far out they stand and how large they are for its radius, and how far round it in turn. */
    private static final double LEAST_LOBE_OUT = 0.9;
    private static final double MOST_LOBE_OUT = 1.2;
    private static final double LEAST_LOBE = 0.45;
    private static final double MOST_LOBE = 0.75;
    private static final double LOBE_TURN = 2.2;
    /** How far one stands over or under the puff's middle, in steps, and how thick it is against the puff. */
    private static final double LOBE_HEIGHT = 0.8;
    private static final double LOBE_THICKNESS = 0.8;
    /** How much longer than wide the low level's puffs are. */
    private static final double LEAST_STRETCH = 1.2;
    private static final double MOST_STRETCH = 2.2;
    /** The furthest the middle level's rolls are drawn out, and how broad the stretches of rolls are, in blocks. */
    private static final double ROLL_STRETCH = 2.2;
    private static final double ROLL_REGION = 1_500.0;
    /** How far apart the height wave's rises are against the level's own noise. */
    private static final double WAVE_LENGTH = 2.5;
    /** How far neighbouring puffs differ in height, up or down, in steps. */
    private static final double OWN_HEIGHT = 0.7;
    private static final double BILLOW_STEPS = 1.1;
    private static final double SAG_STEPS = 1.0;
    /** The columns round a chunk that are filled too: its apron, and those the tidying looks at. */
    static final int AROUND = 4;
    private static final int SPAN = ChunkKey.CELLS + 2 * AROUND;
    /** How many columns a chunk's puffs are filled into. */
    static final int COLUMNS = SPAN * SPAN;
    /** The outlines are only tidied while a box is narrower than this share of the spacing; wider ones hold a puff or two. */
    private static final double TIDY_UNDER = 0.3;

    /** How deep in a patch of its level a point lies: 0 or less outside, up to 1 in the middle. */
    @FunctionalInterface
    interface Depth {
        double at(double x, double z);
    }

    private PuffFlats() {
    }

    /** Whether a level's flat clouds are puffs: the low and middle levels'. The high levels' wisps stay as they are. */
    static boolean drawn(LayeredLevels.Grid grid) {
        return grid.index() <= 1;
    }

    /** The furthest a puff reaches from its cell's corner, in blocks: how far round a chunk the level's noises are read. */
    static double reach(LayeredLevels.Grid grid) {
        Layout layout = layout(grid);
        return layout.spacing * (1.5 + ROW_SHIFT) + reachOfOne(grid);
    }

    /** The furthest a puff reaches from its own middle, its lobes included, in blocks. */
    static double reachOfOne(LayeredLevels.Grid grid) {
        Layout layout = layout(grid);
        return layout.spacing * layout.mostRadius * (1.0 + RADIUS_VARIES) * (MOST_LOBE_OUT * Math.sqrt(ROLL_STRETCH) + MOST_LOBE * (1.0 + RIM));
    }

    /**
     * How much of the sky a level's patches have to take up for their puffs to cover {@code cover} of it, over 1 where they
     * have to be deep everywhere: there are gaps between the puffs, and those at a patch's edge reach out of it.
     */
    static double patchCover(LayeredLevels.Grid grid, double cover) {
        Layout layout = layout(grid);
        return cover * (layout.sparse + (layout.full - layout.sparse) * (1.0 - Math.exp(-cover / layout.filling)));
    }

    private static Layout layout(LayeredLevels.Grid grid) {
        return grid.index() == 0 ? LOW : MIDDLE;
    }

    /**
     * A chunk's flat clouds, {@link #AROUND} columns round it included.
     *
     * @param seed    the level's own
     * @param cos     the level's heading, which its rolls are drawn out along
     * @param room    the steps the clouds may stand in
     * @param into    the room of {@link #COLUMNS} columns they are filled into, which holds them until it is used again
     */
    static PuffColumns columns(ChunkKey key, LayeredLevels.Grid grid, long seed, double cos, double sin, int room, PuffColumns.Room into, Depth depth) {
        Layout layout = layout(grid);
        int scale = key.scale();
        int box = grid.cell() * scale;
        int span = SPAN;
        long puffSeed = LayeredNoise.hash(seed, 0x90FF);
        PuffColumns columns = new PuffColumns(grid.cell(), scale, key.firstCellX() / scale - AROUND, key.firstCellZ() / scale - AROUND, span, span, room,
            LayeredNoise.hash(puffSeed, 1), into);
        double minX = (double) columns.minX * box;
        double minZ = (double) columns.minZ * box;
        double reach = reach(grid);
        double reachOfOne = reachOfOne(grid);
        double maxX = minX + span * box;
        double maxZ = minZ + span * box;
        int fromX = (int) Math.floor((minX - reach) / layout.spacing);
        int toX = (int) Math.floor((maxX + reach) / layout.spacing);
        int fromZ = (int) Math.floor((minZ - reach) / layout.spacing);
        int toZ = (int) Math.floor((maxZ + reach) / layout.spacing);
        for (int cellZ = fromZ; cellZ <= toZ; cellZ++) {
            for (int cellX = fromX; cellX <= toX; cellX++) {
                long hash = LayeredNoise.hash(puffSeed, cellX, cellZ);
                double x = (cellX + 0.5 + ((cellZ & 1) == 0 ? 0.0 : ROW_SHIFT) + JITTER * (2.0 * LayeredNoise.unit(LayeredNoise.hash(hash, 1)) - 1.0))
                    * layout.spacing;
                double z = (cellZ + 0.5 + JITTER * (2.0 * LayeredNoise.unit(LayeredNoise.hash(hash, 2)) - 1.0)) * layout.spacing;
                if (x < minX - reachOfOne || x > maxX + reachOfOne || z < minZ - reachOfOne || z > maxZ + reachOfOne) {
                    continue;
                }
                double deep = depth.at(x, z);
                if (deep > 0.0) {
                    Puff puff = puff(layout, grid, seed, hash, x, z, Math.min(deep, 1.0), cos, sin);
                    columns.add(puff, BILLOW_STEPS, SAG_STEPS);
                    for (int lobe = 0; lobe < layout.lobes; lobe++) {
                        columns.add(lobe(puff, LayeredNoise.hash(hash, 16 + lobe), lobe), BILLOW_STEPS, SAG_STEPS);
                    }
                }
            }
        }
        if (box < layout.spacing * TIDY_UNDER) {
            columns.tidyOutlines();
        }
        return columns;
    }

    /** A smaller puff on another's rim, a little higher or lower, so one that stands alone is no disc. */
    private static Puff lobe(Puff puff, long hash, int lobe) {
        // Where round the puff, from its long axis, the second standing off from the first.
        double angle = LayeredNoise.unit(puff.seed()) * Math.PI * 2.0 + lobe * LOBE_TURN + LayeredNoise.unit(LayeredNoise.hash(hash, 1)) - 0.5;
        double along = StrictMath.cos(angle) * Math.sqrt(puff.stretch());
        double across = StrictMath.sin(angle) / Math.sqrt(puff.stretch());
        double out = puff.radius() * (LEAST_LOBE_OUT + (MOST_LOBE_OUT - LEAST_LOBE_OUT) * LayeredNoise.unit(LayeredNoise.hash(hash, 2)));
        double size = LEAST_LOBE + (MOST_LOBE - LEAST_LOBE) * LayeredNoise.unit(LayeredNoise.hash(hash, 3));
        double raised = LOBE_HEIGHT * LayeredLevels.STEP * (2.0 * LayeredNoise.unit(LayeredNoise.hash(hash, 4)) - 1.0);
        return Puff.round(puff.x() + (along * puff.cos() - across * puff.sin()) * out, puff.z() + (along * puff.sin() + across * puff.cos()) * out,
            puff.y() + raised, puff.radius() * size, puff.up() * LOBE_THICKNESS, puff.down() * LOBE_THICKNESS, RIM, LayeredNoise.hash(hash, 5));
    }

    private static Puff puff(Layout layout, LayeredLevels.Grid grid, long seed, long hash, double x, double z, double deep, double cos, double sin) {
        // Broad soon after the edge: a square root, so few puffs are at their narrowest.
        double share = Math.sqrt(deep);
        double radius = layout.spacing * (layout.leastRadius + (layout.mostRadius - layout.leastRadius) * share)
            * (1.0 + RADIUS_VARIES * (2.0 * LayeredNoise.unit(LayeredNoise.hash(hash, 3)) - 1.0));
        double waveSize = grid.feature() * WAVE_LENGTH;
        double wave = LayeredNoise.value(LayeredNoise.hash(seed, 0x3A7F), x / waveSize, z / waveSize) * layout.wave;
        double own = OWN_HEIGHT * (2.0 * LayeredNoise.unit(LayeredNoise.hash(hash, 4)) - 1.0);
        double y = (layout.floor + wave + own) * LayeredLevels.STEP;
        double plump = (0.55 + 0.45 * share) * LayeredLevels.STEP;
        double rolled = LayeredNoise.value(LayeredNoise.hash(seed, 0x2011), x / ROLL_REGION, z / ROLL_REGION);
        double stretch = grid.index() == 0 ? LEAST_STRETCH + (MOST_STRETCH - LEAST_STRETCH) * LayeredNoise.unit(LayeredNoise.hash(hash, 5))
            : 1.0 + (ROLL_STRETCH - 1.0) * Math.clamp((rolled - 0.4) * 3.0, 0.0, 1.0);
        return new Puff(x, z, y, radius, layout.crown * plump, layout.belly * plump, RIM, stretch, cos, sin, LayeredNoise.hash(hash, 6));
    }
}
