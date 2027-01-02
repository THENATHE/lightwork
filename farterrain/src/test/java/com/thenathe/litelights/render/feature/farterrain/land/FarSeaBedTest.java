package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The owner's report of 2026-12-31, "you can see far off caves underwater": the bed of deep water was
 * left out, with a level face where the water's light runs out in its place that hid what lies below
 * from above alone. What counts is that no line of sight finds a hole, from over the water and from
 * the near water down to its real bed; what stands in for the deep bed is the mesher's business, and
 * should be cheap.
 */
class FarSeaBedTest {
    private static final int SURFACE = 62;
    private static final int HEIGHT = 128;

    private final TestLooks looks = new TestLooks();

    @Test
    void aDiverSeesNoHoleInAnUnevenBed() {
        assertNoHoles(sea(false), 60_000);
    }

    @Test
    void aDiverSeesNoHoleUnderIce() {
        assertNoHoles(sea(true), 60_000);
    }

    @Test
    void aDiverSeesNoHoleAtCoarseLevels() {
        for (int level = 1; level <= 4; level++) {
            assertNoHoles(coarser(sea(false), level), 60_000);
        }
    }

    @Test
    void aDiverSeesNoHoleBesideIcebergsOverDeepWater() {
        TileVoxels[] tiles = sea(false);
        for (TileVoxels tile : tiles) {
            for (int z = 9; z < 24; z++) {
                for (int x = 5; x < 19; x++) {
                    for (int y = SURFACE - 6 - z % 5; y <= SURFACE + 9; y++) {
                        tile.states[TileVoxels.index(x, y, z)] = TestLooks.STONE;
                    }
                }
            }
        }
        assertNoHoles(tiles, 60_000);
        assertNoHoles(coarser(tiles, 1), 60_000);
    }

    @Test
    void theShoreAcrossATilesEdgeIsClosedUnderTheIceToo() {
        // The middle tile is sea with ice along its edges; the tiles round it are dry land with no sea of their own.
        TileVoxels[] tiles = new TileVoxels[9];
        for (int i = 0; i < 9; i++) {
            tiles[i] = i == 4 ? seaTile(i, false, (x, z) -> 20) : TestLooks.flatLand(HEIGHT, SURFACE + 8);
        }
        for (int along = 0; along < TileVoxels.SIZE; along++) {
            for (int edge : new int[] {0, TileVoxels.SIZE - 1}) {
                tiles[4].states[TileVoxels.index(along, SURFACE, edge)] = TestLooks.ICE;
                tiles[4].states[TileVoxels.index(edge, SURFACE, along)] = TestLooks.ICE;
            }
        }
        assertNoHoles(tiles, 60_000);
    }

    @Test
    void aFloodedCaveIsWalledPastTheShadeAndGoneInTheDeep() {
        TileVoxels[] tiles = new TileVoxels[9];
        for (int i = 0; i < 9; i++) {
            tiles[i] = seaTile(i, false, (x, z) -> x < 40 ? 20 : 58);
        }
        // Two water-filled tunnels into the step in the bed, one over the other, dead straight to the middle tile's far edge.
        for (int x = 40; x < 64; x++) {
            for (int y = 0; y < 4; y++) {
                for (int floor : new int[] {30, 52}) {
                    int index = TileVoxels.index(x - 32, floor + y, 10);
                    tiles[4].states[index] = TestLooks.WATER;
                    tiles[4].light[index] = 0;
                }
            }
        }
        SeeThrough view = SeeThrough.of(tiles, looks, true);
        assertTrue(view.hasFace(45, 51, 42, FarQuad.UP), "the upper tunnel's floor near its mouth");
        assertFalse(view.hasFace(62, 51, 42, FarQuad.UP), "none past the shade");
        assertTrue(view.hasFace(40 + FarMesher.SHADE_REACH_BLOCKS, 53, 42, FarQuad.WEST), "a wall where the shade ends");
        assertFalse(view.hasFace(45, 29, 42, FarQuad.UP), "nothing of the lower one, under the sea's floor");
        assertEquals(List.of(), view.castUnderWater(new Random(5), 60_000));
    }

    @Test
    void aFloodedCaveDeepUnderTheShoreIsClosedWhereTheNearTerrainEnds() {
        TileVoxels[] tiles = new TileVoxels[9];
        for (int i = 0; i < 9; i++) {
            // A ridge in the bed beside the cave lifts the far sea's floor over the cave's mouth.
            tiles[i] = seaTile(i, false, (x, z) -> x >= 40 ? SURFACE : z % TileVoxels.SIZE == 15 ? 45 : 20);
        }
        // A wide tunnel from the sea in under the land, past the chunk's border, with a pocket of dark air at its top.
        for (int x = 40; x < 60; x++) {
            for (int z = 4; z < 14; z++) {
                for (int y = 26; y < 36; y++) {
                    int index = TileVoxels.index(x - 32, y, z);
                    tiles[4].states[index] = y < 34 ? TestLooks.WATER : TestLooks.AIR;
                    tiles[4].light[index] = 0;
                }
            }
        }
        assertNoHoles(tiles, 60_000);
    }

    @Test
    void theEdgeOfSeenLandIsWalledFromTheSeasFloorDown() {
        FarMesh mesh = new FarMesher().mesh(seaTile(4, false, (x, z) -> 20), EdgeTops.UNKNOWN, looks, true);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int i = 0; i < mesh.quadCount()[FarQuad.EAST]; i++) {
            int offset = (mesh.firstQuad()[FarQuad.EAST] + i) * FarQuad.INTS;
            if (FarQuad.x(mesh.quads(), offset) == TileVoxels.SIZE - 1) {
                lowest = Math.min(lowest, FarQuad.y(mesh.quads(), offset));
                highest = Math.max(highest, FarQuad.y(mesh.quads(), offset) + FarQuad.extentB(mesh.quads(), offset) - 1);
            }
        }
        assertEquals(20, highest, "up to the floor");
        assertEquals(20 - FarMesher.UNSEEN_WALL_BLOCKS + 1, lowest, "and as far under it as under dry land");
        int lowestWater = Integer.MAX_VALUE;
        for (int i = 0; i < mesh.quadCount()[FarMesh.WATER]; i++) {
            int offset = (mesh.firstQuad()[FarMesh.WATER] + i) * FarQuad.INTS;
            lowestWater = Math.min(lowestWater, FarQuad.y(mesh.quads(), offset));
        }
        assertEquals(21, lowestWater, "the water's side reaches the floor");
    }

    @Test
    void anUnevenDeepBedCostsAFewQuads() {
        // Steps in every other column, all of it deep, over caves: one floor, and a curtain on each side of the chunks' borders.
        TileVoxels[] tiles = new TileVoxels[9];
        for (int i = 0; i < 9; i++) {
            tiles[i] = seaTile(i, false, (x, z) -> 20 + (x * 7 + z * 3) % 13);
        }
        FarMesh mesh = SeeThrough.of(tiles, looks, true).mesh(1, 1);
        assertEquals(1, mesh.quadCount()[FarQuad.UP], "the floor");
        for (int face = FarQuad.NORTH; face <= FarQuad.EAST; face++) {
            assertEquals(2, mesh.quadCount()[face], "a curtain in the middle of the tile and one at its edge");
        }
        assertNoHoles(tiles, 60_000);
    }

    private void assertNoHoles(TileVoxels[] tiles, int rays) {
        SeeThrough view = SeeThrough.of(tiles, looks, true);
        Random random = new Random(11);
        List<SeeThrough.Hole> holes = new ArrayList<>(view.castUnderWater(random, rays));
        holes.addAll(view.cast(random, rays / 3, 2, 88));
        assertEquals(List.of(), holes, () -> SeeThrough.byKind(holes).toString());
    }

    private interface Bed {
        int row(int x, int z);
    }

    /** Three by three tiles of sea over a bed from row 14 to 56 that steps up and down, caves dark and lit under it. */
    private static TileVoxels[] sea(boolean iced) {
        TileVoxels[] tiles = new TileVoxels[9];
        for (int i = 0; i < 9; i++) {
            tiles[i] = seaTile(i, iced, (x, z) -> 35 + (int) Math.round(12 * Math.sin(x * 0.21) + 9 * Math.cos(z * 0.17 + x * 0.05)));
            for (int x = 3; x < 32; x++) {
                for (int z = 6; z < 18; z++) {
                    int dark = TileVoxels.index(x, 6 + x % 3, z);
                    int lit = TileVoxels.index(x, 10, z);
                    tiles[i].states[dark] = TestLooks.AIR;
                    tiles[i].states[lit] = TestLooks.AIR;
                    tiles[i].light[lit] = 13;
                }
            }
        }
        return tiles;
    }

    private static TileVoxels seaTile(int place, boolean iced, Bed bed) {
        TileVoxels tile = TestLooks.flatLand(HEIGHT, 5);
        int originX = place % 3 * TileVoxels.SIZE;
        int originZ = place / 3 * TileVoxels.SIZE;
        for (int z = 0; z < TileVoxels.SIZE; z++) {
            for (int x = 0; x < TileVoxels.SIZE; x++) {
                int bedRow = bed.row(originX + x, originZ + z);
                for (int y = 0; y <= SURFACE; y++) {
                    int index = TileVoxels.index(x, y, z);
                    boolean ice = iced && y == SURFACE && (originX + x) % 11 < 7;
                    tile.states[index] = y <= bedRow ? TestLooks.STONE : ice ? TestLooks.ICE : TestLooks.WATER;
                    tile.light[index] = (byte) (y <= bedRow ? 0 : Math.max(0, 14 - (SURFACE - y)) << 4);
                }
            }
        }
        return tile;
    }

    /** The middle of the same sea seen {@code level} levels coarser: the nine tiles each repeated over their parent. */
    private TileVoxels[] coarser(TileVoxels[] tiles, int level) {
        TileVoxels[] built = tiles;
        for (int step = 1; step <= level; step++) {
            TileVoxels[] parents = new TileVoxels[9];
            for (int i = 0; i < 9; i++) {
                TileVoxels[] children = {built[i], built[(i + 1) % 9], built[(i + 3) % 9], built[(i + 4) % 9]};
                parents[i] = LevelBuilder.build(children, step, tiles[0].minY, HEIGHT, looks);
            }
            built = parents;
        }
        return built;
    }
}
