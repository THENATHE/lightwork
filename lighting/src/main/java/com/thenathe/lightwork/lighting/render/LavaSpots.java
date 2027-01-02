package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.lighting.render.ShadowSpots.Glowing;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Patch;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Shift;
import com.thenathe.lightwork.lighting.render.ShadowSpots.Spot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the shadows of lava come from. A lake is one large light, and is made of points a block above its surface, one for
 * every {@link #TILE} by {@link #TILE} blocks of it. A place that some of them get to and others don't is in part of the shadow,
 * so the shadow of a large lake is soft without any more rays than its points have.
 */
public final class LavaSpots {
    /** Has to divide a section, as every section is worked out by itself. */
    static final int TILE = 8;
    /**
     * How many of the points cast shadows, the nearest. They have a limit of their own: the seas of the Nether have thousands,
     * which would leave none of "Most torch shadows" to anything else.
     */
    static final int MOST = 32;

    /**
     * Beside the corner of a tile there is more light than its middle has left there. What the game has above what the lamps
     * can explain counts as light from elsewhere, which no shadow takes, and this many levels are still not (lamp_shade.glsl).
     */
    private static final double UNEXPLAINED = 1.5;
    /**
     * Above the bottom of the lava's block, which is still in the block of air over it. Seen from the ground around the lake a
     * point right above the surface is so low that the ground counts as turned away from it, and would be darker without
     * anything in the way.
     */
    private static final double HEIGHT = 1.9;
    private static final Shift ABOVE = new Shift(0, 1, 0);

    private LavaSpots() {
    }

    /** {@code surface} is all still lava of a section that has air above it. */
    public static List<Spot> find(List<Glowing> surface) {
        Map<Patch, List<Glowing>> tiles = new LinkedHashMap<>();
        List<Spot> spots = new ArrayList<>();

        for (Glowing lava : surface) {
            ShadowSpots.add(tiles, lava, ABOVE, TILE);
        }

        for (List<Glowing> inTile : tiles.values()) {
            while (!inTile.isEmpty()) {
                List<Glowing> pool = ShadowSpots.takeTouching(inTile);
                spots.add(reachingItsEdge(ShadowSpots.spotOf(pool, ABOVE), pool));
            }
        }

        return spots;
    }

    private static Spot reachingItsEdge(Spot spot, List<Glowing> pool) {
        double farthest = 0.0;
        int level = 0;

        for (Glowing lava : pool) {
            farthest = Math.max(farthest, Math.abs(lava.pos().getX() + 0.5 - spot.x()) + Math.abs(lava.pos().getZ() + 0.5 - spot.z()));
            level = Math.max(level, lava.caster().level());
        }

        float atEdge = (float) (level - 1 + farthest - UNEXPLAINED);
        return new Spot(spot.block(), spot.state(), spot.x(), spot.block().getY() + HEIGHT, spot.z(), Math.max(spot.level(), atEdge));
    }
}
