package com.thenathe.lightwork.render.feature.water;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The foam along the shore and the waves' waterline in every arrangement of land and water three blocks
 * by three, set against a straight coast: checkerboards, inside corners, inlets, spits, steps, lone
 * blocks. No block may be left out of either line, and the lines must join from block to block.
 */
class TightShoresTest {
    private static final int MIN_Y = -64;
    /** Water at sea level, its block's top at the beach's level. */
    private static final double SEA = 62.0 + 8.0 / 9.0;
    private static final int LEVEL = 63;
    private static final int PATTERNS = 1 << 9;
    private static final int WATER = FluidColumnGrid.column(SEA, MIN_Y, 60, false, false, false, false);
    private static final int LAND = FluidColumnGrid.column(Double.NaN, MIN_Y, LEVEL, false, false, false, false);
    private static final int OCEAN = OceanColumns.OCEAN_BIOME | OceanColumns.STILL | OceanColumns.SCANNED;

    private static boolean landIn(int pattern, int x, int z) {
        return (pattern >> (x + z * 3) & 1) != 0;
    }

    private static String picture(int pattern) {
        StringBuilder picture = new StringBuilder("pattern " + pattern);
        for (int z = 0; z < 3; z++) {
            picture.append('\n');
            for (int x = 0; x < 3; x++) {
                picture.append(landIn(pattern, x, z) ? '#' : '~');
            }
        }
        return picture.toString();
    }

    // --- The foam along the shore (FluidColumnGrid) ---

    /** Where in the world the patterns stand: inside a chunk, across a chunk's border, and where the grid wraps. */
    private static final int[] PLACES = {5, 14, 15, 126, 127};

    /** The pattern with water north of it (or land, for ponds) and land on its other sides. */
    private static FluidColumnGrid coast(int pattern, int place, boolean sea) {
        FluidColumnGrid grid = new FluidColumnGrid();
        grid.setWindow(-128, -128);
        grid.setShoreOnlyAgainstBlocks(true);
        grid.setFoamMinBlocks(1);
        for (int z = -20; z < 24; z++) {
            for (int x = -20; x < 24; x++) {
                boolean inPattern = x >= 0 && x < 3 && z >= 0 && z < 3;
                boolean land = inPattern ? landIn(pattern, x, z) : !sea || z >= 0;
                grid.set(place + x, place + z, land ? LAND : WATER);
            }
        }
        return grid;
    }

    /** lightwork_fluid_shore_distance of include/water/common.glsl. */
    private static double foamDistance(int mask, double x, double z) {
        double distance = 2.0;
        for (int[] neighbour : FluidColumnGrid.NEIGHBOURS) {
            if ((mask & neighbour[2]) != 0) {
                distance = Math.min(distance, distanceToBlock(x, z, neighbour[0], neighbour[1]));
            }
        }
        return distance;
    }

    private static double distanceToBlock(double x, double z, int blockX, int blockZ) {
        double outsideX = Math.max(Math.abs(x - blockX - 0.5) - 0.5, 0.0);
        double outsideZ = Math.max(Math.abs(z - blockZ - 0.5) - 0.5, 0.0);
        return Math.sqrt(outsideX * outsideX + outsideZ * outsideZ);
    }

    @Test
    void theFoamLinesEveryEdgeOfEveryShape() {
        for (int place : PLACES) {
            // Near the window's end the land runs out of the grid, which is no shore; the shape itself is well inside.
            int at = Math.min(place, 124);
            for (int pattern = 0; pattern < PATTERNS; pattern++) {
                everyEdgeFoams(coast(pattern, at, true), at, pattern, true);
                everyEdgeFoams(coast(pattern, at, false), at, pattern, false);
            }
        }
    }

    private static void everyEdgeFoams(FluidColumnGrid grid, int place, int pattern, boolean sea) {
        for (int z = sea ? -1 : 0; z < 3; z++) {
            for (int x = 0; x < 3; x++) {
                if (!FluidColumnGrid.hasFluid(grid.get(place + x, place + z))) {
                    continue;
                }
                int mask = grid.texel(place + x, place + z) >>> 16 & 0xFF;
                if (alone(grid, place + x, place + z)) {
                    assertEquals(0, mask, "a lone block of water has no foam at the default");
                    continue;
                }
                // Along the block's edges and through its middle, against the nearest land there really is.
                for (int along = 0; along <= 8; along++) {
                    for (int across = 0; across <= 8; across++) {
                        double inX = along / 8.0;
                        double inZ = across / 8.0;
                        double nearest = 2.0;
                        for (int dz = -1; dz <= 1; dz++) {
                            for (int dx = -1; dx <= 1; dx++) {
                                if (grid.get(place + x + dx, place + z + dz) == LAND) {
                                    nearest = Math.min(nearest, distanceToBlock(inX, inZ, dx, dz));
                                }
                            }
                        }
                        assertEquals(nearest, foamDistance(mask, inX, inZ), 1.0e-9,
                            picture(pattern) + "\nat " + (x + inX) + ", " + (z + inZ) + (sea ? " by the sea" : " in land") + ", x from " + place);
                    }
                }
            }
        }
    }

    /** Whether a block of water touches no other, not even at a corner. */
    private static boolean alone(FluidColumnGrid grid, int x, int z) {
        for (int[] neighbour : FluidColumnGrid.NEIGHBOURS) {
            if (FluidColumnGrid.hasFluid(grid.get(x + neighbour[0], z + neighbour[1]))) {
                return false;
            }
        }
        return true;
    }

    // --- The waves' waterline (ShoreField) ---

    private static final int N = ShoreField.SIZE;
    /** Patterns a row: each with five blocks of straight shore after it. */
    private static final int APART = 8;
    private static final int A_ROW = 28;
    private static final int COAST_Z = 100;

    /** Which land of the pattern is joined to the coast south of it, by sides and corners. */
    private static boolean[] joined(int pattern) {
        boolean[] joined = new boolean[9];
        for (int pass = 0; pass < 9; pass++) {
            for (int z = 2; z >= 0; z--) {
                for (int x = 0; x < 3; x++) {
                    boolean touches = z == 2;
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int nx = x + dx;
                            int nz = z + dz;
                            touches |= nx >= 0 && nx < 3 && nz >= 0 && nz < 3 && joined[nx + nz * 3];
                        }
                    }
                    joined[x + z * 3] |= landIn(pattern, x, z) && touches;
                }
            }
        }
        return joined;
    }

    @Test
    void theWaterlineRunsRoundEveryShapeJoinedToTheShore() {
        int[] columns = new int[N * N];
        byte[] kinds = new byte[N * N];
        int[] texels = new int[N * N];
        ShoreField shoreField = new ShoreField();
        for (int first = 0; first < PATTERNS; first += A_ROW) {
            for (int z = 0; z < N; z++) {
                for (int x = 0; x < N; x++) {
                    int pattern = first + (x - 16) / APART;
                    int inX = (x - 16) % APART;
                    int inZ = z - (COAST_Z - 3);
                    boolean inPattern = x >= 16 && inX < 3 && inZ >= 0 && inZ < 3 && pattern < Math.min(first + A_ROW, PATTERNS);
                    boolean land = inPattern ? landIn(pattern, inX, inZ) : z >= COAST_Z;
                    columns[x + z * N] = land ? LAND : WATER;
                    kinds[x + z * N] = (byte) (land ? 0 : OCEAN);
                }
            }
            shoreField.compute(columns, kinds, texels);
            ShoreDistanceMirror field = new ShoreDistanceMirror(texels);
            for (int pattern = first; pattern < Math.min(first + A_ROW, PATTERNS); pattern++) {
                wavesReachEveryBlock(texels, field, 16 + (pattern - first) * APART, pattern);
            }
        }
    }

    private static void wavesReachEveryBlock(int[] texels, ShoreDistanceMirror field, int atX, int pattern) {
        boolean[] joined = joined(pattern);
        for (int z = 0; z < 3; z++) {
            for (int x = 0; x < 3; x++) {
                int texel = texels[atX + x + (COAST_Z - 3 + z) * N];
                String where = picture(pattern) + "\nat " + x + ", " + z;
                assertTrue(ShoreField.swell(texel) > 0.9f, "the waves and the water they run up reach it: " + where);
                boolean shore = landIn(pattern, x, z) && joined[x + z * 3];
                assertEquals(shore, ShoreField.distance(texel) < 0.0f, "land joined to the shore is on its side of the waterline: " + where);
            }
        }
        // No jump from one point to the next, over the pattern and a block round it.
        double step = 0.02;
        for (double z = -1.0; z < 4.0; z += 0.1) {
            for (double x = -1.0; x < 4.0; x += 0.1) {
                double fieldX = atX + x;
                double fieldZ = COAST_Z - 3 + z;
                float here = field.distance(fieldX, fieldZ);
                float change = Math.max(Math.abs(field.distance(fieldX + step, fieldZ) - here), Math.abs(field.distance(fieldX, fieldZ + step) - here));
                assertTrue(change < 4.0 * step, "a jump of " + change + " at " + x + ", " + z + ": " + picture(pattern));
            }
        }
    }

    @Test
    void aBlockByItselfOffTheShoreStillLetsTheWavesPass() {
        int[] columns = new int[N * N];
        byte[] kinds = new byte[N * N];
        int[] texels = new int[N * N];
        for (int i = 0; i < N * N; i++) {
            boolean land = i / N >= COAST_Z || i == 50 + (COAST_Z - 4) * N;
            columns[i] = land ? LAND : WATER;
            kinds[i] = (byte) (land ? 0 : OCEAN);
        }
        new ShoreField().compute(columns, kinds, texels);
        assertTrue(ShoreField.distance(texels[50 + (COAST_Z - 4) * N]) > 0.0f);
    }

    @Test
    void aNarrowDeckOverTheWaterIsNotTakenForTheShore() {
        int[] columns = new int[N * N];
        byte[] kinds = new byte[N * N];
        int[] texels = new int[N * N];
        for (int i = 0; i < N * N; i++) {
            int x = i % N;
            int z = i / N;
            boolean pier = z >= COAST_Z - 12 && z < COAST_Z && x >= 50 && x < 52;
            columns[i] = z >= COAST_Z || pier ? LAND : WATER;
            kinds[i] = (byte) (pier ? OceanColumns.DECK : z >= COAST_Z ? 0 : OCEAN);
        }
        new ShoreField().compute(columns, kinds, texels);
        assertTrue(ShoreField.distance(texels[51 + (COAST_Z - 10) * N]) > 0.0f, "out along the pier the waves pass under it");
    }
}
