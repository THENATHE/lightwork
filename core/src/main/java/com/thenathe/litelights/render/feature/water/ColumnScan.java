package com.thenathe.litelights.render.feature.water;

import com.thenathe.litelights.render.feature.climate.LocalClimate;
import com.thenathe.litelights.render.feature.vegetation.LeafColours;
import com.thenathe.litelights.render.feature.weather.snow.FakeSnow;
import com.thenathe.litelights.render.feature.weather.snow.RealSnow;
import com.thenathe.litelights.render.feature.weather.snow.SnowHosts;
import com.thenathe.litelights.render.feature.weather.snow.SnowState;
import com.thenathe.litelights.render.feature.weather.snow.VisualSnow;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/**
 * Reads the 256 columns of one chunk for the {@link FluidColumnMap} and holds what it found until the map takes it over: two
 * heightmaps and a few block states for each column. It only reads the level and writes to nothing but itself, so it can run on
 * any thread, for one chunk at a time. Used again for other chunks, which keeps its arrays and what it knows of blocks.
 *
 * <p>A block can change while another thread reads it here. The map hears of every change and reads the chunk again then.
 */
final class ColumnScan {
    /** What a scan notes besides the fluids: each is only read while something shows it. */
    record Parts(boolean flow, boolean waves, boolean groundLeaves, boolean snowCover, boolean visualPlants, boolean fanTrees,
                 boolean fanOverhangs) {
        /** Snow fans in under trees or overhangs. */
        boolean fanning() {
            return fanTrees || fanOverhangs;
        }
    }

    static final int COLUMNS = 16 * 16;
    /** Taller drops than this aren't followed down; the landing is simply not recorded. */
    private static final int LONGEST_FALL = 96;
    /** Leaves more than this far above the surface don't drop leaves on it. */
    private static final int CANOPY_REACH = 16;
    /** How far below an overhang its ground may be, in blocks: eight since visual-snow-117 (six before), for higher roofs and balconies. */
    private static final int OVERHANG_REACH = 8;
    /** In place of a tint that wasn't read. */
    static final int NO_TINT = -1;

    /** What was found, a value for each column by {@code x + z * 16}, as the grids of {@link FluidColumnMap} take them. */
    final int[] columns = new int[COLUMNS];
    final int[] rainTops = new int[COLUMNS];
    final int[] flows = new int[COLUMNS];
    final int[] oceanKinds = new int[COLUMNS];
    final int[] canopyColours = new int[COLUMNS];
    final int[] leafGround = new int[COLUMNS];
    final int[] leafTints = new int[COLUMNS];
    final int[] snowFlags = new int[COLUMNS];
    final int[] snowCanopies = new int[COLUMNS];
    final int[] snowGround = new int[COLUMNS];
    final byte[] fanKinds = new byte[COLUMNS];
    final int[] fanHeights = new int[COLUMNS];
    final LongArrayList landingPositions = new LongArrayList();
    final IntArrayList landingDrops = new IntArrayList();
    /** How many columns have water or ice at their top. */
    int reflective;

    private final RainGaps rainGaps = new RainGaps();
    /** Whether each kind of leaves is a needle-leaved tree's, worked out once per block. */
    private final Reference2BooleanOpenHashMap<Block> conifers = new Reference2BooleanOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos probeCursor = new BlockPos.MutableBlockPos();
    private ClientLevel level;
    private Parts parts;
    private int minY;

    /** Goes through the chunk's columns. What was found before is gone. */
    void read(ClientLevel level, LevelChunk chunk, Parts parts) {
        this.level = level;
        this.parts = parts;
        minY = level.getMinY();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        landingPositions.clear();
        landingDrops.clear();
        Arrays.fill(leafTints, NO_TINT);
        reflective = 0;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int index = x + z * 16;
                int worldX = baseX + x;
                int worldZ = baseZ + z;
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                int rainTop = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                cursor.set(worldX, top, worldZ);
                BlockState state = chunk.getBlockState(cursor);
                if (parts.snowCover()) {
                    noteSnowCover(chunk, worldX, worldZ, rainTop, top, state);
                }
                // A top slab with water in it hides that water: seen from beside it, it is a block like any other.
                boolean closedTop = state.isFaceSturdy(chunk, cursor, Direction.UP);
                FluidState fluid = closedTop ? Fluids.EMPTY.defaultFluidState() : state.getFluidState();
                // Something thin floating on the fluid (a lily pad) hides it from the heightmap.
                if (fluid.isEmpty() && top > minY && !closedTop) {
                    cursor.setY(top - 1);
                    FluidState below = chunk.getBlockState(cursor).getFluidState();
                    if (!below.isEmpty()) {
                        fluid = below;
                    } else {
                        cursor.setY(top);
                    }
                }
                boolean ice = fluid.isEmpty() && state.is(BlockTags.ICE);
                double surfaceY = Double.NaN;
                boolean lava = false;
                boolean falls = false;
                int flow = 0;
                int ocean = 0;
                if (!fluid.isEmpty()) {
                    lava = fluid.is(FluidTags.LAVA);
                    surfaceY = cursor.getY() + fluid.getHeight(chunk, cursor);
                    if (!lava) {
                        if (parts.flow()) {
                            // Read through the level, not the chunk: the flow looks at the neighbours,
                            // which on the chunk's edge lie in the next chunk.
                            Vec3 current = fluid.getFlow(level, cursor);
                            flow = FluidFlowGrid.pack(current.x, current.z);
                        }
                        if (parts.waves()) {
                            ocean = oceanKind(chunk, fluid);
                        }
                        falls = recordFall(chunk, cursor.getX(), cursor.getY(), cursor.getZ());
                    }
                } else if (parts.waves() && isDeck(chunk, state, worldX, top, worldZ)) {
                    ocean = OceanColumns.DECK;
                }
                rainTops[index] = RainTopGrid.pack(rainTop, minY, rainGaps.groundBelow(chunk, probeCursor, worldX, rainTop, worldZ, minY));
                flows[index] = flow;
                oceanKinds[index] = ocean;
                int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                boolean canopy = false;
                int canopyColour = -1;
                if (surface > top && surface - top <= CANOPY_REACH) {
                    BlockState leaves = chunk.getBlockState(cursor.set(worldX, surface, worldZ));
                    canopy = leaves.is(BlockTags.LEAVES);
                    if (canopy && parts.groundLeaves()) {
                        canopyColour = LeafColours.leaves(leaves, level, cursor);
                    }
                }
                columns[index] = FluidColumnGrid.column(surfaceY, minY, top + 1, lava, ice, canopy, falls);
                if (parts.groundLeaves()) {
                    boolean holdsLeaves = fluid.isEmpty() && leavesCanLieOn(chunk, state, worldX, top, worldZ);
                    canopyColours[index] = canopyColour;
                    leafGround[index] = holdsLeaves ? top : Integer.MIN_VALUE;
                }
                if ((!Double.isNaN(surfaceY) && !lava) || ice) {
                    reflective++;
                }
            }
        }
        this.level = null;
    }

    Parts parts() {
        return parts;
    }

    /**
     * Reads the ground's tint where fallen leaves will show it, so that it is there when the texels are made. Only once the
     * chunks around are there: the game blends the tint across their borders.
     */
    void readTints(ClientLevel level, LevelChunk chunk) {
        if (!parts.groundLeaves()) {
            return;
        }
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int index = x + z * 16;
                if (leafGround[index] != Integer.MIN_VALUE && hasCanopyNear(x, z)) {
                    cursor.set(baseX + x, leafGround[index], baseZ + z);
                    leafTints[index] = LeafColours.tint(chunk.getBlockState(cursor), level, cursor);
                }
            }
        }
    }

    private boolean hasCanopyNear(int x, int z) {
        for (int nearZ = Math.max(0, z - GroundLeavesGrid.RADIUS); nearZ <= Math.min(15, z + GroundLeavesGrid.RADIUS); nearZ++) {
            for (int nearX = Math.max(0, x - GroundLeavesGrid.RADIUS); nearX <= Math.min(15, x + GroundLeavesGrid.RADIUS); nearX++) {
                if (canopyColours[nearX + nearZ * 16] >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private void setSnow(int x, int z, int flags, int canopyY, int groundY) {
        int index = (x & 15) + (z & 15) * 16;
        snowFlags[index] = flags;
        snowCanopies[index] = canopyY;
        snowGround[index] = groundY;
    }

    private void setFan(int x, int z, byte kind, int height) {
        int index = (x & 15) + (z & 15) * 16;
        fanKinds[index] = kind;
        fanHeights[index] = height;
    }

    /**
     * Whether fallen leaves may lie on a column's top block: grass, dirt, podzol, mycelium, moss or a
     * path, not snowed on, with no leaf litter, snow or water on it. Being the column's top block
     * (leaves aside) already means nothing but leaves hangs over it, so a floor under a roof never
     * qualifies.
     */
    private boolean leavesCanLieOn(LevelChunk chunk, BlockState ground, int x, int y, int z) {
        boolean soil = ground.is(BlockTags.GRASS_BLOCKS) || ground.is(BlockTags.DIRT) || ground.is(BlockTags.MOSS_BLOCKS)
            || ground.is(Blocks.DIRT_PATH) || ground.is(Blocks.MOSS_CARPET) || ground.is(Blocks.PALE_MOSS_CARPET);
        if (!soil || ground.getValueOrElse(BlockStateProperties.SNOWY, false)) {
            return false;
        }
        BlockState above = chunk.getBlockState(probeCursor.set(x, y + 1, z));
        return !above.is(Blocks.LEAF_LITTER) && !above.is(BlockTags.SNOW) && above.getFluidState().isEmpty();
    }

    /**
     * Notes where snow can gather in a column: on its canopy if the highest block rain and snow stop
     * on is leaves (vanilla's snow layers don't stop them, so a canopy already carrying one still
     * counts), and on the ground under that canopy if it is bare ground with a full top, the kind
     * vanilla's own snow skips under trees. A log as the top block but for leaves is a trunk.
     */
    private void noteSnowCover(LevelChunk chunk, int x, int z, int rainTop, int groundY, BlockState ground) {
        int flags = ground.is(BlockTags.LOGS) ? SnowCoverGrid.TRUNK : 0;
        // With the visual snow on, a plant stands in snow by its own snow at its base and, as without
        // it, by real snow lying beside it: up to 1.1.4 only the first counted then, so a plant whose
        // own point the season's share hadn't reached stayed green between real snow layers.
        if (standsInSnow(chunk, x, groundY + 1, z) || (parts.visualPlants() && standsInVisualSnow(x, groundY + 1, z))) {
            flags |= SnowCoverGrid.PLANT_IN_SNOW;
        }
        setFan(x, z, SnowFanField.BLOCKED, groundY);
        BlockState canopy = rainTop > groundY ? chunk.getBlockState(probeCursor.set(x, rainTop, z)) : ground;
        if (rainTop <= groundY || !canopy.is(BlockTags.LEAVES)) {
            if (parts.fanning()) {
                flags |= noteOpenOrOverhang(chunk, x, z, rainTop, ground);
                if ((flags & SnowCoverGrid.OVERHANG) != 0) {
                    return;
                }
            }
            setSnow(x, z, flags, 0, groundY);
            return;
        }
        flags |= SnowCoverGrid.CANOPY;
        // The biome where the snow lands on the canopy, as vanilla's snow asks it (above the top block).
        probeCursor.setY(rainTop + 1);
        Holder<Biome> biome = chunk.getBiome(x, rainTop + 1, z);
        if (LocalClimate.fallAt(level, biome, probeCursor) == Biome.Precipitation.SNOW) {
            flags |= SnowCoverGrid.SNOWS;
        }
        if (isConifer(canopy.getBlock())) {
            flags |= SnowCoverGrid.CONIFER;
        }
        if (dustCanLieOn(chunk, ground, x, groundY, z)) {
            flags |= SnowCoverGrid.GROUND;
            if (parts.fanTrees() && (flags & SnowCoverGrid.SNOWS) != 0) {
                setFan(x, z, SnowFanField.UNDER_TREE, groundY);
            }
        }
        setSnow(x, z, flags, rainTop, groundY);
    }

    /**
     * For the fanning, a column without a canopy: open with snow on its top (real snow, or the visual
     * snow's on a stair or a slab), where the fanning starts; or a roof or another overhang with bare
     * ground under it in a place where it snows, where it spreads (then the column's texel is written
     * here, and the overhang's flags are returned). Otherwise nothing.
     */
    private int noteOpenOrOverhang(LevelChunk chunk, int x, int z, int top, BlockState topState) {
        // An overhang first: a roof may carry snow of its own, but what the fanning needs is the ground under it.
        if (parts.fanOverhangs() && chunk.getBlockState(probeCursor.set(x, top - 1, z)).getCollisionShape(chunk, probeCursor).isEmpty()) {
            for (int y = top - 2; y >= top - OVERHANG_REACH && y > minY; y--) {
                BlockState floor = chunk.getBlockState(probeCursor.set(x, y, z));
                if (floor.getCollisionShape(chunk, probeCursor).isEmpty()) {
                    continue;
                }
                if (!dustCanLieOn(chunk, floor, x, y, z)) {
                    break;
                }
                probeCursor.set(x, y + 1, z);
                Holder<Biome> biome = chunk.getBiome(x, y + 1, z);
                if (LocalClimate.fallAt(level, biome, probeCursor) != Biome.Precipitation.SNOW) {
                    break;
                }
                int flags = SnowCoverGrid.OVERHANG | SnowCoverGrid.GROUND | SnowCoverGrid.SNOWS;
                setFan(x, z, SnowFanField.UNDER_OVERHANG, y);
                setSnow(x, z, flags, 0, y);
                return flags;
            }
        }
        BlockState above = chunk.getBlockState(probeCursor.set(x, top + 1, z));
        if (above.getBlock() instanceof SnowLayerBlock || topState.is(Blocks.SNOW_BLOCK)
            || topState.getValueOrElse(BlockStateProperties.SNOWY, false) || visualSnowOnTop(x, top, z)) {
            setFan(x, z, SnowFanField.SOURCE, top);
        }
        return 0;
    }

    /** Whether the visual snow lies on a column's top block (a stair, a slab, a wall). */
    private boolean visualSnowOnTop(int x, int y, int z) {
        SnowState snow = VisualSnow.state();
        if (!snow.blocks()) {
            return false;
        }
        BlockPos pos = probeCursor.set(x, y, z).immutable();
        if (!SnowHosts.cached(level.getBlockState(pos)).tops().isEmpty()) {
            return FakeSnow.onTop(snow, level, level.getBiome(pos), pos, false) > 0;
        }
        return false;
    }

    /**
     * With the visual snow's Snow on blocks on, a plant stands in snow where the visual snow (or
     * LambdaBetterGrass) draws snow in its space, so the grass the shader whitens is the grass the
     * snow is drawn around.
     */
    private boolean standsInVisualSnow(int x, int y, int z) {
        SnowState snow = VisualSnow.state();
        BlockPos pos = new BlockPos(x, y, z);
        BlockState here = level.getBlockState(pos);
        if (!SnowHosts.cached(here).base()) {
            return false;
        }
        if (RealSnow.layersAt(level, pos, here, snow.betterSnow()) > 0) {
            return true;
        }
        return snow.blocks() && FakeSnow.atBase(snow, level, level.getBiome(pos), pos, here, false) > 0;
    }

    /**
     * Whether the block on a column's ground is something small that snow layers lie around (grass, a
     * fern, a flower): no snow itself, nothing to walk into, and snow on at least two of its four
     * sides, which is where LambdaBetterGrass draws its snow through such a block too. Neighbours in
     * chunks that aren't loaded count as bare.
     */
    private boolean standsInSnow(LevelChunk chunk, int x, int y, int z) {
        BlockState here = chunk.getBlockState(probeCursor.set(x, y, z));
        if (here.isAir() || here.is(BlockTags.SNOW) || !here.getFluidState().isEmpty()
            || !here.getCollisionShape(chunk, probeCursor).isEmpty()) {
            return false;
        }
        int snowy = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int sideX = x + side.getStepX();
            int sideZ = z + side.getStepZ();
            LevelChunk sideChunk = chunk;
            if (sideX >> 4 != chunk.getPos().x() || sideZ >> 4 != chunk.getPos().z()) {
                sideChunk = level.getChunkSource().getChunk(sideX >> 4, sideZ >> 4, ChunkStatus.FULL, false);
            }
            if (sideChunk != null && sideChunk.getBlockState(probeCursor.set(sideX, y, sideZ)).is(BlockTags.SNOW)) {
                snowy++;
            }
        }
        return snowy >= 2;
    }

    /** Bare ground under a canopy: a full top face, no fluid, not a trunk, snow or ice, and no snow layer on it already. */
    private boolean dustCanLieOn(LevelChunk chunk, BlockState ground, int x, int y, int z) {
        if (!ground.getFluidState().isEmpty() || ground.is(BlockTags.LOGS) || ground.is(BlockTags.SNOW) || ground.is(BlockTags.ICE)) {
            return false;
        }
        if (!ground.isFaceSturdy(chunk, probeCursor.set(x, y, z), Direction.UP) && !doorstep(ground)) {
            return false;
        }
        return !chunk.getBlockState(probeCursor.set(x, y + 1, z)).is(BlockTags.SNOW);
    }

    /** A bottom slab or the lower half of a stair: a doorstep's top takes the dusting too (visual-snow-117). */
    private static boolean doorstep(BlockState ground) {
        if (ground.getBlock() instanceof SlabBlock) {
            return ground.getValueOrElse(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE) == SlabType.BOTTOM;
        }
        return ground.getBlock() instanceof StairBlock && ground.getValueOrElse(BlockStateProperties.HALF, Half.TOP) == Half.BOTTOM;
    }

    /** Spruce and, for other mods' trees, leaves named for a needle-leaved tree hold more snow. */
    private boolean isConifer(Block leaves) {
        if (conifers.containsKey(leaves)) {
            return conifers.getBoolean(leaves);
        }
        String name = BuiltInRegistries.BLOCK.getKey(leaves).getPath();
        boolean conifer = leaves == Blocks.SPRUCE_LEAVES || name.contains("spruce") || name.contains("pine") || name.contains("fir")
            || name.contains("larch") || name.contains("hemlock") || name.contains("cedar") || name.contains("redwood");
        conifers.put(leaves, conifer);
        return conifer;
    }

    /**
     * The ocean waves' bits for the water surface at the cursor: an ocean or beach biome there, and
     * a surface that doesn't flow (the game's own flow, so Streams Reflowing's currents count).
     */
    private int oceanKind(LevelChunk chunk, FluidState fluid) {
        int kind = OceanColumns.SCANNED;
        var biome = chunk.getBiome(cursor.getX(), cursor.getY(), cursor.getZ());
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH)) {
            kind |= OceanColumns.OCEAN_BIOME;
        }
        if (fluid.isSource() && fluid.getFlow(level, cursor).lengthSqr() < 0.01) {
            kind |= OceanColumns.STILL;
        }
        return kind;
    }

    /**
     * Whether a dry column's top is a deck rather than ground: anything of wood, which takes in a
     * pier's posts, its last planks, where they rest on the lake's bed, and village streets (the game
     * lays them over water by swapping the water's top block for planks), or a built block with water
     * right under it. The world's own ground is never a deck: a shore often has water under its edge,
     * and a block of sandstone there stayed dry in the middle of a wet beach.
     */
    private boolean isDeck(LevelChunk chunk, BlockState topState, int x, int top, int z) {
        return topState.is(BlockTags.MINEABLE_WITH_AXE)
            || chunk.getFluidState(probeCursor.set(x, top - 1, z)).is(FluidTags.WATER) && !isGround(topState);
    }

    /** What the overworld's shores are made of. */
    private static boolean isGround(BlockState state) {
        return state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.TERRACOTTA)
            || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.CALCITE);
    }

    /**
     * Follows falling water down from just below the column's top fluid block. When it falls at
     * least two blocks, records where it lands (the first block below the fall) and how far it fell.
     */
    private boolean recordFall(LevelChunk chunk, int x, int topY, int z) {
        int y = topY - 1;
        int lowest = Math.max(minY, topY - LONGEST_FALL);
        while (y >= lowest && isFallingWater(chunk.getBlockState(cursor.set(x, y, z)).getFluidState())) {
            y--;
        }
        int drop = topY - y - 1;
        cursor.set(x, topY, z);
        if (drop < 2 || y < lowest) {
            return false;
        }
        landingPositions.add(BlockPos.asLong(x, y, z));
        landingDrops.add(drop);
        return true;
    }

    private static boolean isFallingWater(FluidState fluid) {
        return fluid.is(FluidTags.WATER) && fluid.isFalling();
    }
}
