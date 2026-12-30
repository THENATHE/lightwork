package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.List;

/**
 * A square of sky with every level, as the mod builds it at full detail round its middle.
 *
 * @param levels     each level's boxes with nothing thinned: the sky as seen from among the clouds or above
 * @param fromGround the same as built for a player standing on the ground under the middle, where the library leaves out
 *                   some of the clouds further off ({@link HorizonThinning})
 */
record ShapeSky(int skyNumber, ShapeWeather weather, List<CloudCells> levels, List<CloudCells> fromGround) {
    /** The square's width in blocks, near enough: each level takes the whole cells that fit. */
    static final int BLOCKS = 2_048;
    /** The ground is this far under the clouds' floor, in blocks: sea level under the overworld's clouds. */
    static final double GROUND_BELOW = HorizonThinning.GROUND_BELOW;

    static ShapeSky of(int skyNumber, ShapeWeather weather, FairClouds fair) {
        return new ShapeSky(skyNumber, weather, sample(skyNumber, weather, fair, HorizonThinning.NONE),
            sample(skyNumber, weather, fair, HorizonThinning.from(0.0, 0.0, -GROUND_BELOW)));
    }

    private static List<CloudCells> sample(int skyNumber, ShapeWeather weather, FairClouds fair, HorizonThinning thinning) {
        LayeredField field = ShapeSamples.field(skyNumber, weather, fair, new LayeredBodies(), thinning);
        List<CloudCells> levels = new ArrayList<>();
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            int half = BLOCKS / 2 / grid.cell();
            levels.add(SkyPieces.sample(field, grid.index(), -half, half * 2));
        }
        return levels;
    }
}
