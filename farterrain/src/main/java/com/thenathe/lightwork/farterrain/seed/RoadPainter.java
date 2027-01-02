package com.thenathe.lightwork.farterrain.seed;

import com.thenathe.lightwork.farterrain.land.BlockKinds;
import com.thenathe.lightwork.farterrain.land.TileVoxels;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Puts planned roads and village streets ({@link CellRoads}) on predicted land, in two ways.
 *
 * <p>{@link #lay} works on a square of every block column (levels 0 and 1), right after the terrain
 * is sampled and before trees and features, as Milestones lays a road right after a chunk's terrain
 * is made: the walked columns are cut or filled to the road's planned height and paved with the
 * biome's road block, the ground beside them is sloped to meet it, bridges get their deck and
 * piles, and tunnels are left alone, as nothing of them shows from above. Street columns take the
 * street's paving on whatever their ground is.
 *
 * <p>{@link #paint} works on a tile's voxels from level 1 up, after they are made. A voxel there is
 * two to eight blocks wide and takes the block of whichever of its columns stands highest, so a
 * road three blocks wide, cut into the ground, would show in some voxels and not in the next. The
 * road is therefore drawn as a line: every voxel column its middle line passes through shows the
 * road's block on its ground, one voxel wide at every level, so it has no gaps and never comes and
 * goes as the level changes. A street shows in the voxel columns it covers at least a quarter of.
 *
 * <p>One per sampler.
 */
final class RoadPainter {
    /** How far from a road's middle line its banks can reach, in blocks: Milestones' bank width and half a wide road. */
    private static final int REACH = 9;
    /** Free blocks over a road. */
    private static final int HEADROOM = 4;
    /** A bank higher than this isn't cut back. */
    private static final int HIGHEST_BANK = 9;
    /** Ground further down than this is a hole under the road, and gets planks across instead of a dam. */
    private static final int DEEPEST_FILL = 6;
    private static final int DEEPEST_FORD = 2;
    private static final int BANK_WIDTH = 6;
    private static final double RAGGED_EDGE = 0.8;
    /** Over this many blocks before a village's street a road turns into what the street is paved with. */
    private static final int STREET_BLEND = 10;
    private static final int PILE_SPACING = 6;
    private static final int LONGEST_PILE = 24;
    /** A cut this shallow into soil still ends on soil; predicted rock under it may not have had its rules run. */
    private static final int SOIL_DEPTH = 3;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();

    private float[] distances = new float[0];
    /** Per column, the run and the station nearest to it: {@code run << 16 | station}, -1 for none. */
    private int[] places = new int[0];
    private int[] covered = new int[TileVoxels.COLUMNS];
    private final Map<String, Block> pavings = new HashMap<>();
    /** A bridge is of one wood from shore to shore, as Milestones builds it. By where it begins; of the tile being made. */
    private final Map<BlockPos, RoadPalette> bridges = new HashMap<>();

    private TerrainColumns columns;
    private BlockState[] blocks;
    private int column;
    /** The row of the column that is walked on, or the deck's under a rail: kept clear of snow; -1 for neither. */
    private int clearRow;

    // ---- every block column: levels 0 and 1 ---------------------------------------------------------------------

    void lay(TerrainColumns columns, CellRoads roads) {
        this.columns = columns;
        bridges.clear();
        int size = columns.size;
        int count = size * size;
        if (places.length < count) {
            places = new int[count];
            distances = new float[count];
        }
        Arrays.fill(places, 0, count, -1);
        Arrays.fill(distances, 0, count, Float.MAX_VALUE);
        for (int run = 0; run < roads.runs().size(); run++) {
            footprint(roads.runs().get(run), run);
        }
        for (column = 0; column < count; column++) {
            if (places[column] >= 0) {
                CellRoads.Run run = roads.runs().get(places[column] >> 16);
                blocks = columns.columns[column];
                clearRow = -1;
                layColumn(run, places[column] & 0xFFFF, distances[column]);
                findTop();
                if (clearRow >= 0) {
                    columns.keepClear(column, clearRow);
                }
            }
        }
        for (CellRoads.Streets village : roads.streets()) {
            layStreets(village);
        }
    }

    /** Which road each column belongs to and where on it the column is, as Milestones' own footprint of a chunk finds it. */
    private void footprint(CellRoads.Run run, int index) {
        int size = columns.size;
        double half = run.width() / 2.0;
        for (int station = 0; station < Math.max(1, run.length() - 1); station++) {
            double x = run.x(station);
            double z = run.z(station);
            int fromX = Math.max(columns.originX, (int) Math.floor(x) - REACH);
            int toX = Math.min(columns.originX + size - 1, (int) Math.floor(x) + REACH);
            int fromZ = Math.max(columns.originZ, (int) Math.floor(z) - REACH);
            int toZ = Math.min(columns.originZ + size - 1, (int) Math.floor(z) + REACH);
            if (fromX > toX || fromZ > toZ) {
                continue;
            }
            int next = Math.min(station + 1, run.length() - 1);
            double alongX = run.x(next) - x;
            double alongZ = run.z(next) - z;
            double lengthSquared = Math.max(1e-9, alongX * alongX + alongZ * alongZ);
            for (int blockZ = fromZ; blockZ <= toZ; blockZ++) {
                for (int blockX = fromX; blockX <= toX; blockX++) {
                    double awayX = blockX + 0.5 - x;
                    double awayZ = blockZ + 0.5 - z;
                    double along = Math.clamp((awayX * alongX + awayZ * alongZ) / lengthSquared, 0.0, 1.0);
                    float distance = (float) Math.hypot(awayX - along * alongX, awayZ - along * alongZ);
                    if (distance > REACH) {
                        continue;
                    }
                    int at = blockX - columns.originX + (blockZ - columns.originZ) * size;
                    int present = places[at];
                    boolean takes;
                    if (present < 0 || present >> 16 == index) {
                        takes = distance < distances[at] - 1e-6f;
                    } else if (distances[at] <= half) {
                        // What an earlier road walks on stays its own.
                        takes = false;
                    } else {
                        takes = distance <= half || distance < distances[at];
                    }
                    if (takes) {
                        distances[at] = distance;
                        places[at] = index << 16 | (along < 0.5 ? station : next);
                    }
                }
            }
        }
    }

    private void layColumn(CellRoads.Run run, int station, double distance) {
        int floor = run.floor(station) - columns.minY();
        if (floor < 1 || floor + HEADROOM + 2 >= blocks.length) {
            return;
        }
        byte kind = run.kinds()[station];
        if (kind == CellRoads.TUNNEL) {
            return;
        }
        double half = run.width() / 2.0;
        boolean walked = distance <= half;
        boolean edge = !walked && distance <= half + 1;
        boolean slab = run.isSlab(station);
        RoadPalette palette = kind == CellRoads.BRIDGE ? bridgePalette(run, station) : RoadPalette.of(columns.biomes[column]);
        int blockX = columns.originX + column % columns.size;
        int blockZ = columns.originZ + column / columns.size;
        if (kind == CellRoads.BRIDGE) {
            if (!walked && !edge) {
                return;
            }
            clearOver(floor);
            if (edge) {
                layRail(palette, floor, run.first() + station);
                return;
            }
            layDeck(palette, floor, slab);
            return;
        }
        if (!walked) {
            if (edge && isOpenBelow(floor)) {
                layRail(palette, floor, run.first() + station);
                return;
            }
            boolean ragged = distance <= half + RAGGED_EDGE && hash(blockX, blockZ, 1) < 0.4;
            layBank(floor, distance - half);
            if (ragged && !slab && ground() == floor && isSoil(blocks[floor])) {
                set(floor, hash(blockX, blockZ, 2) < 0.5 ? palette.surface() : palette.edge());
            }
            return;
        }
        clearOver(floor);
        int solid = firstSolidBelow(floor);
        if (floor - solid > DEEPEST_FILL) {
            layDeck(palette, floor, slab);
            return;
        }
        BlockState soil = soilFor(blocks[solid], palette);
        for (int row = solid + 1; row < floor; row++) {
            blocks[row] = soil;
        }
        if (slab) {
            set(floor, palette.lining());
            set(floor + 1, palette.steps());
        } else {
            set(floor, surfaceBlock(run, station, palette, blockX, blockZ));
        }
        clearRow = slab ? floor + 1 : floor;
    }

    private void layDeck(RoadPalette palette, int floor, boolean slab) {
        set(floor, palette.planks());
        if (slab) {
            set(floor + 1, palette.plankSteps());
        }
        clearRow = slab ? floor + 1 : floor;
    }

    /** What a bridge is built of: the wood of the biome it begins in, whatever biomes it crosses. */
    private RoadPalette bridgePalette(CellRoads.Run run, int station) {
        return bridges.computeIfAbsent(run.bridgeShore(station), shore -> RoadPalette.of(columns.zoomedBiome(shore.getX(), shore.getY(), shore.getZ())));
    }

    /** Takes away what stands over the road: the hill it is cut into, or only its headroom under something much higher. */
    private void clearOver(int floor) {
        int top = ground();
        clear(floor + 1, top - floor > HIGHEST_BANK ? floor + HEADROOM : Math.max(top, floor + HEADROOM));
    }

    /** Slopes the ground beside the road up or down to where it meets the land. */
    private void layBank(int floor, double out) {
        if (out > BANK_WIDTH) {
            return;
        }
        int top = ground();
        if (top < 0) {
            return;
        }
        BlockState cover = blocks[top];
        int highest = floor + (int) Math.ceil(isSoil(cover) ? out : out * 2);
        int lowest = floor - (int) Math.ceil(out);
        if (top > highest && top - floor <= HIGHEST_BANK) {
            clear(highest + 1, top);
            if (isSoil(cover) && (isSoil(blocks[highest]) || top - highest <= SOIL_DEPTH)) {
                blocks[highest] = cover;
            }
        } else if (top < lowest && floor - top <= DEEPEST_FILL && isAir(blocks[top + 1]) && isSoil(cover)) {
            BlockState soil = soilFor(cover, null);
            for (int row = top; row < lowest; row++) {
                blocks[row] = soil;
            }
            blocks[lowest] = cover;
        }
    }

    /** The side of a bridge or of a deck over a hole: planks, and every few blocks a pile if it reaches the ground. */
    private void layRail(RoadPalette palette, int floor, int station) {
        clear(floor + 1, floor + HEADROOM);
        set(floor, palette.planks());
        // The fence that stands on it, which isn't drawn, leaves no room for snow.
        clearRow = floor;
        if (station % PILE_SPACING == PILE_SPACING / 2) {
            int solid = firstSolidBelow(floor);
            for (int row = floor - 1; row > solid && floor - solid <= LONGEST_PILE; row--) {
                set(row, palette.log());
            }
        }
    }

    private boolean isOpenBelow(int floor) {
        int drop = floor - firstSolidBelow(floor);
        return ground() < floor && (drop > DEEPEST_FILL || drop > DEEPEST_FORD && !isDry(blocks[floor - 1]));
    }

    /**
     * Patches are a few blocks across, so mended places look mended and not sprinkled. Before a
     * village's street more and more of the road is what the street is made of.
     */
    private Block surfaceBlock(CellRoads.Run run, int station, RoadPalette palette, int blockX, int blockZ) {
        int toStreet = run.blocksToStreet(station);
        if (toStreet < STREET_BLEND) {
            Block street = paving(run.streetPaving(station, STREET_BLEND));
            if (street != Blocks.AIR && hash(blockX, blockZ, 5) < 1 - toStreet / (double) STREET_BLEND) {
                return street;
            }
        }
        return hash(blockX >> 1, blockZ >> 1, 3) < 0.12 || hash(blockX, blockZ, 4) < 0.04 ? palette.patches() : palette.surface();
    }

    private void layStreets(CellRoads.Streets village) {
        int size = columns.size;
        Block paving = paving(village.paving());
        int[] boxes = village.boxes();
        for (int box = 0; box + 3 < boxes.length; box += 4) {
            int fromX = Math.max(boxes[box], columns.originX);
            int fromZ = Math.max(boxes[box + 1], columns.originZ);
            int toX = Math.min(boxes[box + 2], columns.originX + size - 1);
            int toZ = Math.min(boxes[box + 3], columns.originZ + size - 1);
            for (int blockZ = fromZ; blockZ <= toZ; blockZ++) {
                for (int blockX = fromX; blockX <= toX; blockX++) {
                    column = blockX - columns.originX + (blockZ - columns.originZ) * size;
                    int place = places[column];
                    int top = columns.tops[column];
                    if (top < 0 || place >= 0 && distances[column] <= 1.5f) {
                        continue;
                    }
                    blocks = columns.columns[column];
                    RoadPalette palette = RoadPalette.of(columns.biomes[column]);
                    if (!isDry(blocks[top])) {
                        // Over water the game lays a street as planks.
                        set(top, palette.planks());
                        columns.keepClear(column, top);
                    } else {
                        set(top, paving != Blocks.AIR ? paving : palette.surface());
                    }
                }
            }
        }
    }

    /** The paving a street or a road's end names, or air if it names no full block. */
    private Block paving(String id) {
        return pavings.computeIfAbsent(id, name -> {
            Identifier parsed = name.isEmpty() ? null : Identifier.tryParse(name);
            Block block = parsed == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getOptional(parsed).orElse(Blocks.AIR);
            return block.defaultBlockState().isAir() || !block.defaultBlockState().getFluidState().isEmpty() ? Blocks.AIR : block;
        });
    }

    /** The row of the column's highest block that is neither air nor a fluid, or -1. */
    private int ground() {
        for (int row = Math.min(columns.tops[column], blocks.length - 1); row >= 0; row--) {
            if (isSolid(blocks[row])) {
                return row;
            }
        }
        return -1;
    }

    private int firstSolidBelow(int row) {
        int solid = row - 1;
        while (solid > 0 && !isSolid(blocks[solid])) {
            solid--;
        }
        return solid;
    }

    private void findTop() {
        int top = -1;
        for (int row = blocks.length - 1; row >= 0; row--) {
            if (!isAir(blocks[row])) {
                top = row;
                break;
            }
        }
        columns.tops[column] = top;
    }

    private void set(int row, Block block) {
        blocks[row] = block.defaultBlockState();
    }

    private void clear(int from, int to) {
        for (int row = Math.max(0, from); row <= Math.min(to, blocks.length - 1); row++) {
            if (!isAir(blocks[row])) {
                blocks[row] = AIR;
            }
        }
    }

    private static boolean isAir(BlockState state) {
        return state == null || state.isAir();
    }

    private static boolean isDry(BlockState state) {
        return state == null || state.getFluidState().isEmpty();
    }

    private static boolean isSolid(BlockState state) {
        return state != null && !state.isAir() && state.getFluidState().isEmpty();
    }

    private static boolean isSoil(BlockState state) {
        return state != null
            && (state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK));
    }

    /** What to fill up with over a block: more of the same, but nothing grows under the surface. */
    private static BlockState soilFor(BlockState ground, RoadPalette palette) {
        if (ground == null) {
            return DIRT;
        }
        if (isSoil(ground) && !ground.is(BlockTags.SAND)) {
            return DIRT;
        }
        if (ground.is(BlockTags.BASE_STONE_OVERWORLD) || palette == null) {
            return ground;
        }
        return palette.lining().defaultBlockState();
    }

    /** Milestones' own hash of a column, so patches and ragged edges fall where the real road has them. */
    private static double hash(int x, int z, int salt) {
        long mixed = (x * 3129871L ^ z * 116129781L) + salt * 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return ((mixed ^ mixed >>> 31) >>> 11) * 0x1.0p-53;
    }

    // ---- a tile's voxels: level 1 and up ------------------------------------------------------------------------

    /**
     * @param offsetX the tile's first column in the sampled square (levels 1: block columns; above: the corner grid)
     * @param trees   the ids of leaves and logs, which are taken off a road
     */
    void paint(TileVoxels tile, CellRoads roads, TerrainColumns columns, int offsetX, int offsetZ, TileIds ids, IntSet trees,
               ToIntFunction<BlockState> idOf) {
        this.columns = columns;
        bridges.clear();
        int level = tile.level;
        int voxel = 1 << level;
        int originX = level == 1 ? columns.originX + offsetX : columns.originX;
        int originZ = level == 1 ? columns.originZ + offsetZ : columns.originZ;
        for (CellRoads.Run run : roads.runs()) {
            int last = -1;
            for (int station = 0; station < run.length(); station++) {
                byte kind = run.kinds()[station];
                int vx = Math.floorDiv((int) Math.floor(run.x(station)) - originX, voxel);
                int vz = Math.floorDiv((int) Math.floor(run.z(station)) - originZ, voxel);
                if (kind == CellRoads.TUNNEL || vx < 0 || vz < 0 || vx >= TileVoxels.SIZE || vz >= TileVoxels.SIZE) {
                    last = -1;
                    continue;
                }
                int at = TileVoxels.column(vx, vz) << 2 | kind;
                if (at == last) {
                    continue;
                }
                last = at;
                if (kind == CellRoads.BRIDGE) {
                    RoadPalette palette = bridgePalette(run, station);
                    paintDeck(tile, vx, vz, run.floor(station) - columns.minY(), idOf.applyAsInt(palette.planks().defaultBlockState()));
                } else {
                    RoadPalette palette = RoadPalette.of(biome(columns, level, offsetX, offsetZ, vx, vz));
                    paintGround(tile, vx, vz, ids, trees, idOf.applyAsInt(palette.surface().defaultBlockState()));
                }
            }
        }
        for (CellRoads.Streets village : roads.streets()) {
            paintStreets(tile, village, columns, originX, originZ, offsetX, offsetZ, ids, trees, idOf);
        }
    }

    private static Holder<Biome> biome(TerrainColumns columns, int level, int offsetX, int offsetZ, int vx, int vz) {
        int source = level == 1 ? offsetX + vx * 2 + (offsetZ + vz * 2) * columns.size : vx + vz * columns.size;
        return columns.biomes[source];
    }

    /** The road's block on the ground of a voxel column, with any tree standing there taken away. Water is left as it is. */
    private static void paintGround(TileVoxels tile, int vx, int vz, TileIds ids, IntSet trees, int road) {
        for (int vy = tile.height - 1; vy >= 0; vy--) {
            int index = TileVoxels.index(vx, vy, vz);
            int state = tile.states[index];
            if (state == 0 || ids.kind(state) == BlockKinds.AIR) {
                continue;
            }
            if (trees.contains(state)) {
                tile.states[index] = 0;
                tile.light[index] = 0;
                continue;
            }
            if (ids.kind(state) == BlockKinds.SOLID) {
                tile.states[index] = road;
            }
            return;
        }
    }

    /** A bridge's deck at its planned height, in the voxel that holds it. */
    private static void paintDeck(TileVoxels tile, int vx, int vz, int row, int planks) {
        int voxel = 1 << tile.level;
        int vy = Math.floorDiv(row, voxel);
        if (vy < 0 || vy >= tile.height) {
            return;
        }
        int index = TileVoxels.index(vx, vy, vz);
        tile.states[index] = planks;
        // How far below the voxel's top the deck lies (TileVoxels.inset).
        tile.light[index] = (byte) (voxel - (row - vy * voxel + 1));
    }

    private void paintStreets(TileVoxels tile, CellRoads.Streets village, TerrainColumns columns, int originX, int originZ, int offsetX, int offsetZ,
                              TileIds ids, IntSet trees, ToIntFunction<BlockState> idOf) {
        int level = tile.level;
        int voxel = 1 << level;
        Arrays.fill(covered, 0);
        int[] boxes = village.boxes();
        boolean any = false;
        for (int box = 0; box + 3 < boxes.length; box += 4) {
            int fromX = Math.max(boxes[box] - originX, 0);
            int fromZ = Math.max(boxes[box + 1] - originZ, 0);
            int toX = Math.min(boxes[box + 2] - originX, TileVoxels.SIZE * voxel - 1);
            int toZ = Math.min(boxes[box + 3] - originZ, TileVoxels.SIZE * voxel - 1);
            for (int vz = fromZ >> level; vz <= toZ >> level; vz++) {
                int deep = Math.min(toZ, (vz + 1) * voxel - 1) - Math.max(fromZ, vz * voxel) + 1;
                for (int vx = fromX >> level; vx <= toX >> level; vx++) {
                    int wide = Math.min(toX, (vx + 1) * voxel - 1) - Math.max(fromX, vx * voxel) + 1;
                    covered[TileVoxels.column(vx, vz)] += wide * deep;
                    any = true;
                }
            }
        }
        if (!any) {
            return;
        }
        Block paving = paving(village.paving());
        int needed = streetShare(level);
        for (int vz = 0; vz < TileVoxels.SIZE; vz++) {
            for (int vx = 0; vx < TileVoxels.SIZE; vx++) {
                if (covered[TileVoxels.column(vx, vz)] >= needed) {
                    Block block = paving != Blocks.AIR ? paving : RoadPalette.of(biome(columns, level, offsetX, offsetZ, vx, vz)).surface();
                    paintGround(tile, vx, vz, ids, trees, idOf.applyAsInt(block.defaultBlockState()));
                }
            }
        }
    }

    /**
     * How many of a voxel column's block columns a street has to cover to show in it: half at level
     * 1, then 5 of 16 and 16 of 64, so that a street three wide that straddles two voxels shows in
     * the one that holds two of its three blocks and not in both.
     */
    static int streetShare(int level) {
        int columns = 1 << (level * 2);
        return level == 1 ? 2 : level == 2 ? 5 : columns / 4;
    }
}
