package com.thenathe.lightwork.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.farterrain.land.TileKey;
import com.thenathe.lightwork.farterrain.land.TileVoxels;
import com.thenathe.lightwork.farterrain.seed.TerrainSamplerTest.TableIds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Planned roads and village streets on land predicted from the seed: a straight road over dry land
 * is laid block for block at full detail, is an unbroken line of voxels at every coarser level that
 * shows roads, and changes nothing at the levels that don't.
 */
class RoadsOnPredictedLandTest {
    private static final long SEED = 1234567L;
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private static PredictionInputs inputs;
    private static TableIds ids;
    /** The origin of a level-0 tile of grassy, fairly level land, and its ground's height in the middle. */
    private static int landX;
    private static int landZ;
    private static int landY;

    @BeforeAll
    static void load() {
        inputs = VanillaGenerationData.get().inputsFor("minecraft:overworld", SEED).orElseThrow();
        VanillaGenerationData.readyBlocks();
        ids = new TableIds();
        TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null);
        for (int tile = 0; tile < 1600; tile++) {
            int x = (tile % 40 - 20) * 352;
            int z = (tile / 40 - 20) * 352;
            TileVoxels land = sampler.sample(TileKey.of(0, x >> 5, z >> 5));
            int lowest = Integer.MAX_VALUE;
            int highest = Integer.MIN_VALUE;
            boolean dry = true;
            for (int vz = 0; vz < TileVoxels.SIZE; vz++) {
                for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
                    int top = top(land, vx, vz);
                    // Grass: dry, and not so cold that snow covers whatever is laid on it.
                    dry &= top >= 0 && ids.state(land.states[TileVoxels.index(vx, top, vz)]).is(Blocks.GRASS_BLOCK);
                    lowest = Math.min(lowest, top);
                    highest = Math.max(highest, top);
                }
            }
            if (dry && highest - lowest <= 5) {
                landX = x & ~31;
                landZ = z & ~31;
                landY = MIN_Y + top(land, 16, 16);
                return;
            }
        }
        throw new IllegalStateException("No level, dry tile found for the test");
    }

    private static int top(TileVoxels tile, int vx, int vz) {
        for (int vy = tile.height - 1; vy >= 0; vy--) {
            if (tile.states[TileVoxels.index(vx, vy, vz)] != 0) {
                return vy;
            }
        }
        return -1;
    }

    /** A road three wide along x through the middle of the land tile, level at the ground's height there. */
    private static CellRoads.Run road() {
        int length = 64;
        int[] xs = new int[length];
        int[] zs = new int[length];
        int[] feet = new int[length];
        byte[] kinds = new byte[length];
        for (int station = 0; station < length; station++) {
            xs[station] = (landX - 16 + station) * CellRoads.UNITS + 4;
            zs[station] = (landZ + 16) * CellRoads.UNITS + 4;
            feet[station] = (landY + 1) * 2;
        }
        return new CellRoads.Run(3, 0, length, xs, zs, feet, kinds, "", "");
    }

    private static RoadLookup lookup(List<CellRoads.Run> roads, List<CellRoads.Streets> streets) {
        return key -> CellRoads.clip(CellRoads.cellOf(TileKey.originX(key)), CellRoads.cellOf(TileKey.originZ(key)), roads, streets);
    }

    private static TerrainSampler sampler(RoadLookup roads) {
        TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null);
        sampler.roads(roads);
        return sampler;
    }

    @Test
    void aRoadIsLaidBlockForBlockAtFullDetail() {
        TileVoxels tile = sampler(lookup(List.of(road()), List.of())).sample(TileKey.of(0, landX >> 5, landZ >> 5));
        int paved = 0;
        for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
            for (int vz = 15; vz <= 17; vz++) {
                int top = top(tile, vx, vz);
                assertEquals(landY - MIN_Y, top, "the road's columns are cut or filled to its height at " + vx + ", " + vz);
                BlockState block = ids.state(tile.states[TileVoxels.index(vx, top, vz)]);
                assertTrue(block.is(Blocks.DIRT_PATH) || block.is(Blocks.COBBLESTONE), "a road block at " + vx + ", " + vz + ": " + block);
                paved += block.is(Blocks.DIRT_PATH) ? 1 : 0;
            }
            BlockState beside = ids.state(tile.states[TileVoxels.index(vx, top(tile, vx, 22), 22)]);
            assertTrue(!beside.is(Blocks.DIRT_PATH), "no road six blocks beside it");
        }
        assertTrue(paved > 64, "mostly path, with a few mended patches: " + paved + " of 96");
    }

    @Test
    void aRoadIsAnUnbrokenLineAtEveryLevelThatShowsRoads() {
        TerrainSampler sampler = sampler(lookup(List.of(road()), List.of()));
        int path = ids.idOf(Blocks.DIRT_PATH.defaultBlockState());
        for (int level = 1; level <= CellRoads.MAX_LEVEL; level++) {
            int span = TileKey.span(level);
            long key = TileKey.of(level, Math.floorDiv(landX, span), Math.floorDiv(landZ, span));
            TileVoxels tile = sampler.sample(key);
            int voxel = 1 << level;
            int vz = (landZ + 16 - TileKey.originZ(key)) / voxel;
            int from = Math.max(0, (landX - 16 - TileKey.originX(key)) / voxel);
            int to = Math.min(TileVoxels.SIZE - 1, (landX + 47 - TileKey.originX(key)) / voxel);
            for (int vx = from; vx <= to; vx++) {
                assertEquals(path, tile.states[TileVoxels.index(vx, top(tile, vx, vz), vz)], "the road's voxel at level " + level + ", " + vx);
            }
        }
    }

    @Test
    void coarserLevelsAndLandWithoutRoadsStayAsTheyWere() {
        TerrainSampler plain = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null);
        TerrainSampler withRoad = sampler(lookup(List.of(road()), List.of()));
        int level = CellRoads.MAX_LEVEL + 1;
        long coarse = TileKey.of(level, Math.floorDiv(landX, TileKey.span(level)), Math.floorDiv(landZ, TileKey.span(level)));
        assertArrayEquals(plain.sample(coarse).states, withRoad.sample(coarse).states, "no road at level " + level);
        long elsewhere = TileKey.of(0, (landX >> 5) + 40, (landZ >> 5) + 40);
        TileVoxels expected = plain.sample(elsewhere);
        TileVoxels made = withRoad.sample(elsewhere);
        assertArrayEquals(expected.states, made.states, "land the road doesn't come near");
        assertArrayEquals(expected.light, made.light);
        TerrainSampler unknown = sampler(key -> null);
        assertArrayEquals(plain.sample(TileKey.of(0, landX >> 5, landZ >> 5)).states, unknown.sample(TileKey.of(0, landX >> 5, landZ >> 5)).states,
            "roads not known yet: the land alone");
    }

    @Test
    void aBridgeStandsAtItsHeightAndATunnelDoesNotShow() {
        CellRoads.Run level = road();
        byte[] bridge = new byte[level.length()];
        byte[] tunnel = new byte[level.length()];
        int[] high = new int[level.length()];
        for (int station = 0; station < bridge.length; station++) {
            bridge[station] = CellRoads.BRIDGE;
            tunnel[station] = CellRoads.TUNNEL;
            high[station] = (landY + 9) * 2;
        }
        long key = TileKey.of(0, landX >> 5, landZ >> 5);
        CellRoads.Run deck = new CellRoads.Run(3, 0, level.length(), level.xs(), level.zs(), high, bridge, "", "");
        TileVoxels bridged = sampler(lookup(List.of(deck), List.of())).sample(key);
        for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
            int top = top(bridged, vx, 16);
            assertEquals(landY + 8 - MIN_Y, top, "the deck's height");
            assertTrue(ids.state(bridged.states[TileVoxels.index(vx, top, 16)]).is(Blocks.OAK_PLANKS), "planks");
            assertEquals(0, bridged.states[TileVoxels.index(vx, top - 1, 16)], "open under the deck");
        }
        CellRoads.Run dug = new CellRoads.Run(3, 0, level.length(), level.xs(), level.zs(), level.feet(), tunnel, "", "");
        TileVoxels plain = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null).sample(key);
        assertArrayEquals(plain.states, sampler(lookup(List.of(dug), List.of())).sample(key).states, "a tunnel leaves the surface alone");
    }

    /** The middle of a level-0 tile of dry land that snow lies on. */
    private static int[] snowyLand() {
        TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null);
        for (int tile = 0; tile < 6400; tile++) {
            int x = (tile % 80 - 40) * 352;
            int z = (tile / 80 - 40) * 352;
            TileVoxels land = sampler.sample(TileKey.of(0, x >> 5, z >> 5));
            boolean snowy = true;
            int lowest = Integer.MAX_VALUE;
            int highest = Integer.MIN_VALUE;
            for (int vz = 0; vz < TileVoxels.SIZE && snowy; vz++) {
                for (int vx = 0; vx < TileVoxels.SIZE && snowy; vx++) {
                    int top = top(land, vx, vz);
                    snowy = top >= 0 && isSnow(land, vx, top, vz);
                    lowest = Math.min(lowest, top);
                    highest = Math.max(highest, top);
                }
            }
            if (snowy && highest - lowest <= 5) {
                return new int[] {x & ~31, MIN_Y + top(land, 16, 16), z & ~31};
            }
        }
        throw new IllegalStateException("No level tile under snow found for the test");
    }

    private static boolean isSnow(TileVoxels tile, int vx, int vy, int vz) {
        BlockState block = ids.state(tile.states[TileVoxels.index(vx, vy, vz)]);
        return block.is(Blocks.SNOW) || block.is(Blocks.SNOW_BLOCK);
    }

    @Test
    void snowStaysOffRoadsAndBridgesButNotOffTheLandBeside() {
        int[] land = snowyLand();
        for (byte kind : new byte[] {CellRoads.GROUND, CellRoads.BRIDGE}) {
            int length = 64;
            int[] xs = new int[length];
            int[] zs = new int[length];
            int[] feet = new int[length];
            byte[] kinds = new byte[length];
            for (int station = 0; station < length; station++) {
                xs[station] = (land[0] - 16 + station) * CellRoads.UNITS + 4;
                zs[station] = (land[2] + 16) * CellRoads.UNITS + 4;
                // Some of it is slabs.
                feet[station] = (land[1] + (kind == CellRoads.BRIDGE ? 6 : 1)) * 2 + (station / 8 & 1);
                kinds[station] = kind;
            }
            CellRoads.Run run = new CellRoads.Run(3, 0, length, xs, zs, feet, kinds, "", "");
            long parent = TileKey.of(1, land[0] >> 6, land[2] >> 6);
            TileVoxels[] made = sampler(lookup(List.of(run), List.of())).sampleWithChildren(parent);
            TileVoxels alone = sampler(lookup(List.of(run), List.of())).sample(TileKey.of(0, land[0] >> 5, land[2] >> 5));
            TileVoxels child = made[1 + ((land[0] >> 5) & 1) + 2 * ((land[2] >> 5) & 1)];
            int snowBeside = 0;
            for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
                for (int vz = 15; vz <= 17; vz++) {
                    int top = top(alone, vx, vz);
                    assertTrue(!isSnow(alone, vx, top, vz), "no snow on the road, kind " + kind + ", at " + vx + ", " + vz);
                    assertTrue(!isSnow(child, vx, top(child, vx, vz), vz), "nor where it is made with its parent");
                }
                snowBeside += isSnow(alone, vx, top(alone, vx, 28), 28) ? 1 : 0;
            }
            assertEquals(TileVoxels.SIZE, snowBeside, "the land a few blocks away is under snow as before");
            TileVoxels coarse = made[0];
            int vz = (land[2] + 16 - TileKey.originZ(parent)) / 2;
            int from = (land[0] - TileKey.originX(parent)) / 2;
            for (int vx = from; vx < from + 16; vx++) {
                assertTrue(!isSnow(coarse, vx, top(coarse, vx, vz), vz), "nor a level further out");
            }
        }
    }

    @Test
    void aCellKnowsWhereABridgeCutByItsEdgeBegins() {
        int length = 600;
        int[] xs = new int[length];
        int[] zs = new int[length];
        int[] feet = new int[length];
        byte[] kinds = new byte[length];
        for (int station = 0; station < length; station++) {
            xs[station] = station * CellRoads.UNITS;
            zs[station] = 100 * CellRoads.UNITS;
            feet[station] = 140;
            kinds[station] = station >= 200 && station < 400 ? CellRoads.BRIDGE : CellRoads.GROUND;
        }
        CellRoads.Run road = new CellRoads.Run(3, 0, length, xs, zs, feet, kinds, "", "");
        CellRoads.Run first = CellRoads.clip(0, 0, List.of(road), List.of()).runs().getFirst();
        CellRoads.Run second = CellRoads.clip(1, 0, List.of(road), List.of()).runs().getFirst();
        BlockPos shore = new BlockPos(200, 70, 100);
        assertEquals(shore, first.bridgeShore(230));
        assertEquals(shore, second.bridgeShore(50), "though the cell's stretch starts after it");
        assertNull(first.shore());
    }

    @Test
    void aStreetTakesItsPavingOnTheGroundAsItIs() {
        CellRoads.Streets street = new CellRoads.Streets(new int[] {landX + 8, landZ, landX + 10, landZ + 31}, "minecraft:cobblestone");
        RoadLookup lookup = lookup(List.of(), List.of(street));
        long key = TileKey.of(0, landX >> 5, landZ >> 5);
        TileVoxels plain = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, null).sample(key);
        TileVoxels paved = sampler(lookup).sample(key);
        for (int vz = 0; vz < TileVoxels.SIZE; vz++) {
            for (int vx = 8; vx <= 10; vx++) {
                int top = top(paved, vx, vz);
                assertEquals(top(plain, vx, vz), top, "a street lies on the ground");
                assertTrue(ids.state(paved.states[TileVoxels.index(vx, top, vz)]).is(Blocks.COBBLESTONE));
            }
            assertEquals(plain.states[TileVoxels.index(12, top(plain, 12, vz), vz)], paved.states[TileVoxels.index(12, top(paved, 12, vz), vz)]);
        }
        int cobble = ids.idOf(Blocks.COBBLESTONE.defaultBlockState());
        for (int level = 1; level <= CellRoads.MAX_LEVEL; level++) {
            int span = TileKey.span(level);
            long coarse = TileKey.of(level, Math.floorDiv(landX, span), Math.floorDiv(landZ, span));
            TileVoxels tile = sampler(lookup).sample(coarse);
            int voxel = 1 << level;
            int shown = 0;
            for (int vz = 0; vz < TileVoxels.SIZE; vz++) {
                for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
                    int top = top(tile, vx, vz);
                    shown += top >= 0 && tile.states[TileVoxels.index(vx, top, vz)] == cobble ? 1 : 0;
                }
            }
            int rows = 32 / voxel;
            assertTrue(shown >= rows && shown <= rows * 2, "a street one or two voxels wide at level " + level + ": " + shown + " voxels over " + rows + " rows");
        }
    }

    @Test
    void aCellKeepsOnlyItsOwnStretchOfARoad() {
        int length = 2000;
        int[] xs = new int[length];
        int[] zs = new int[length];
        for (int station = 0; station < length; station++) {
            xs[station] = (station - 1000) * CellRoads.UNITS;
            zs[station] = 100 * CellRoads.UNITS;
        }
        CellRoads.Run road = new CellRoads.Run(3, 0, length, xs, zs, new int[length], new byte[length], "minecraft:gravel", "");
        CellRoads cell = CellRoads.clip(1, 0, List.of(road), List.of(new CellRoads.Streets(new int[] {200, 0, 300, 10, 900, 0, 910, 10}, "")));
        assertEquals(1, cell.runs().size());
        CellRoads.Run kept = cell.runs().getFirst();
        assertTrue(kept.length() < 256 + 2 * (CellRoads.MARGIN + 6), "only the cell's stretch: " + kept.length());
        assertTrue(kept.x(0) < 256 - CellRoads.MARGIN && kept.x(kept.length() - 1) > 512 + CellRoads.MARGIN, "past its edges by the margin");
        assertEquals(kept.first() - 1000, (int) kept.x(0), "stations keep their place on the whole road");
        assertEquals(kept.first(), kept.blocksToStreet(0));
        assertArrayEquals(new int[] {256, 0, 300, 10}, cell.streets().getFirst().boxes(), "street boxes are cut to the cell");
        assertTrue(CellRoads.clip(5, 5, List.of(road), List.of()).isEmpty());
    }
}
