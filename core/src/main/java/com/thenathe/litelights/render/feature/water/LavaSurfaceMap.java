package com.thenathe.litelights.render.feature.water;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Keeps the {@link LavaSurfaceGrid} for the 16 x 16 chunks around the camera current, and its texels
 * in the {@link FluidDataTexture}, while Lava crust is on.
 *
 * <p>Lava has a surface where the block over it isn't lava and doesn't close it off: under glass or
 * stone there is no air for it to cool in, so the lava of a lamp in the floor stays bright. A lake
 * under the open sky, one in a cave and a basin under a roof all follow that rule, whatever lies above
 * the air over them. Under cover, lava only a block wide has none: that is a forge's fire, a lamp or a
 * trickle, which the crust would put out from edge to edge.
 *
 * <p>Works like {@link FluidColumnMap}: chunks are read on the render thread when they come into
 * range, load or change, nearest first and a little each frame. Only sections that hold lava are
 * read, so most chunks cost a look at their palettes.
 */
final class LavaSurfaceMap implements AutoCloseable {
    private static final int CHUNKS = LavaSurfaceGrid.SIZE / 16;
    private static final int SLOT_COUNT = CHUNKS * CHUNKS;
    /** A frame's reading stops once it has taken this long, in nanoseconds. One chunk is always read. */
    private static final long SCAN_NANOS_PER_FRAME = 150_000L;
    private static final long NO_CHUNK = Long.MIN_VALUE;
    /** Stands for the highest lava of a chunk without any: every block is above it. */
    private static final int NO_LAVA = Integer.MIN_VALUE;
    private static final Predicate<BlockState> IS_LAVA = LavaSurfaceMap::isLava;
    /** What the column map's heightmap stops at: anything solid but leaves, and any fluid. */
    private static final Predicate<BlockState> ENDS_COLUMNS = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque();
    /** Slot offsets from the camera's chunk, nearest first. */
    private static final int[][] OFFSETS_NEAREST_FIRST = FluidColumnMap.offsetsNearestFirst();

    private final LavaSurfaceGrid grid = new LavaSurfaceGrid();
    private final LavaSurfaceGrid.Shores shores = this::endsLava;
    private final long[] slotChunk = new long[SLOT_COUNT];
    private final boolean[] needsScan = new boolean[SLOT_COUNT];
    /** The height of each slot's highest lava block, covered or not: changes far above it don't matter. */
    private final int[] highestLava = new int[SLOT_COUNT];
    /** Slots with lava at their edge beside a chunk that wasn't loaded when they were read. */
    private final boolean[] awaitsNeighbour = new boolean[SLOT_COUNT];
    /** Slots whose texels in the texture hold any surface. */
    private final boolean[] textureHoldsLava = new boolean[SLOT_COUNT];
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos neighbourCursor = new BlockPos.MutableBlockPos();
    private final ByteBuffer uploadBuffer = MemoryUtil.memAlloc(16 * 16 * LavaSurfaceGrid.LAYERS * 4).order(ByteOrder.LITTLE_ENDIAN);

    private @Nullable ClientLevel level;
    private int minY;
    private boolean covered;
    private int originChunkX;
    private int originChunkZ;
    private boolean hasOrigin;
    private boolean scanWanted;
    /** The texture the texels were last written to, by {@link FluidDataTexture#generation}. */
    private int textureGeneration = -1;
    private @Nullable LevelChunk scanning;
    private boolean metMissingChunk;

    LavaSurfaceMap() {
        Arrays.fill(slotChunk, NO_CHUNK);
        Arrays.fill(highestLava, NO_LAVA);
    }

    /**
     * Once per frame while Lava crust is on, with no render pass open. {@code includeCovered} takes in
     * lava with something over it; without it only a column's topmost fluid counts.
     */
    void update(ClientLevel currentLevel, double cameraX, double cameraZ, boolean includeCovered, FluidDataTexture target) {
        if (currentLevel != level || includeCovered != covered) {
            reset();
            level = currentLevel;
            covered = includeCovered;
            minY = currentLevel.getMinY();
        }
        if (textureGeneration != target.generation()) {
            textureGeneration = target.generation();
            uploadAll(target);
        }
        int newOriginX = (int) Math.floor(cameraX / 16.0) - CHUNKS / 2;
        int newOriginZ = (int) Math.floor(cameraZ / 16.0) - CHUNKS / 2;
        if (!hasOrigin || newOriginX != originChunkX || newOriginZ != originChunkZ) {
            originChunkX = newOriginX;
            originChunkZ = newOriginZ;
            hasOrigin = true;
            claimSlots(target);
        }
        if (scanWanted) {
            scanSome(currentLevel, target);
        }
    }

    /** Forgets the level, as after leaving the world; the next update starts over. */
    void reset() {
        level = null;
        Arrays.fill(slotChunk, NO_CHUNK);
        hasOrigin = false;
    }

    /** A block changed: it may have opened, closed or edged a lava surface, in its own chunk or beside it. */
    void markBlock(BlockPos pos, BlockState oldState, BlockState newState) {
        boolean lavaItself = isLava(oldState) || isLava(newState);
        for (int chunkZ = pos.getZ() - 1 >> 4; chunkZ <= pos.getZ() + 1 >> 4; chunkZ++) {
            for (int chunkX = pos.getX() - 1 >> 4; chunkX <= pos.getX() + 1 >> 4; chunkX++) {
                int slot = slotOf(chunkX, chunkZ);
                int highest = highestLava[slot];
                boolean withinReach = highest != NO_LAVA && (!covered || pos.getY() <= highest + 1);
                if (lavaItself || withinReach) {
                    markSlot(slot, chunkX, chunkZ);
                }
            }
        }
    }

    /** A chunk arrived or left. Lava that ended at its edge, for all that was known, is looked at again. */
    void markChunk(int chunkX, int chunkZ) {
        for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
            for (int x = chunkX - 1; x <= chunkX + 1; x++) {
                int slot = slotOf(x, z);
                if (awaitsNeighbour[slot] || x == chunkX && z == chunkZ) {
                    markSlot(slot, x, z);
                }
            }
        }
    }

    /** Every chunk in the window that is here has been read (for the QA harness). */
    boolean isComplete() {
        return !scanWanted;
    }

    /** QA only: how many surfaces the grid holds in a column. */
    int surfacesForQa(int x, int z) {
        int surfaces = 0;
        while (surfaces < LavaSurfaceGrid.LAYERS && grid.texel(x, z, surfaces) != 0) {
            surfaces++;
        }
        return surfaces;
    }

    private void markSlot(int slot, int chunkX, int chunkZ) {
        if (slotChunk[slot] == FluidColumnMap.chunkKey(chunkX, chunkZ)) {
            needsScan[slot] = true;
            scanWanted = true;
        }
    }

    /** Points every slot at the chunk it holds in the current window; slots whose chunk changed start empty. */
    private void claimSlots(FluidDataTexture target) {
        for (int chunkZ = originChunkZ; chunkZ < originChunkZ + CHUNKS; chunkZ++) {
            for (int chunkX = originChunkX; chunkX < originChunkX + CHUNKS; chunkX++) {
                int slot = slotOf(chunkX, chunkZ);
                long key = FluidColumnMap.chunkKey(chunkX, chunkZ);
                if (slotChunk[slot] == key) {
                    continue;
                }
                slotChunk[slot] = key;
                needsScan[slot] = true;
                scanWanted = true;
                empty(slot, chunkX, chunkZ);
                // The texture still holds the lava of the chunk that left the slot, sixteen chunks from here.
                upload(slot, chunkX, chunkZ, target);
            }
        }
    }

    private void scanSome(ClientLevel currentLevel, FluidDataTexture target) {
        long started = System.nanoTime();
        boolean scannedAny = false;
        for (int[] offset : OFFSETS_NEAREST_FIRST) {
            int chunkX = originChunkX + CHUNKS / 2 + offset[0];
            int chunkZ = originChunkZ + CHUNKS / 2 + offset[1];
            int slot = slotOf(chunkX, chunkZ);
            if (!needsScan[slot]) {
                continue;
            }
            if (scannedAny && System.nanoTime() - started >= SCAN_NANOS_PER_FRAME) {
                return;
            }
            needsScan[slot] = false;
            empty(slot, chunkX, chunkZ);
            LevelChunk chunk = currentLevel.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            // One that isn't here yet stays empty until its load event marks it again.
            if (chunk != null) {
                scan(chunk, slot);
                scannedAny = true;
            }
            upload(slot, chunkX, chunkZ, target);
        }
        scanWanted = false;
    }

    private void empty(int slot, int chunkX, int chunkZ) {
        if (highestLava[slot] != NO_LAVA) {
            grid.clearChunk(chunkX, chunkZ);
        }
        highestLava[slot] = NO_LAVA;
        awaitsNeighbour[slot] = false;
    }

    private void scan(LevelChunk chunk, int slot) {
        scanning = chunk;
        metMissingChunk = false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (!section.hasOnlyAir() && section.maybeHas(IS_LAVA)) {
                readSection(chunk, section, SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index)), slot);
            }
        }
        awaitsNeighbour[slot] = metMissingChunk;
        scanning = null;
    }

    private void readSection(LevelChunk chunk, LevelChunkSection section, int baseY, int slot) {
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        PalettedContainer<BlockState> states = section.getStates();
        BlockState notLava = null;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = states.get(x, y, z);
                    // Most blocks are the same as the one before them.
                    if (state == notLava) {
                        continue;
                    }
                    if (!isLava(state)) {
                        notLava = state;
                        continue;
                    }
                    int worldY = baseY + y;
                    highestLava[slot] = Math.max(highestLava[slot], worldY);
                    boolean underSky = isTopOfColumn(chunk, x, worldY, z);
                    if (!underSky && !covered || !hasAirAbove(chunk, baseX + x, worldY, baseZ + z)) {
                        continue;
                    }
                    int shoreMask = LavaSurfaceGrid.shoreMask(baseX + x, worldY, baseZ + z, shores);
                    if (underSky || !LavaSurfaceGrid.isNarrow(shoreMask)) {
                        double surfaceY = worldY + state.getFluidState().getOwnHeight();
                        grid.add(baseX + x, baseZ + z, surfaceY, minY, shoreMask);
                    }
                }
            }
        }
    }

    /** Whether a block is its column's topmost but for leaves and something thin lying on it, as the column map reads it. */
    private static boolean isTopOfColumn(LevelChunk chunk, int inChunkX, int y, int inChunkZ) {
        return y >= chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, inChunkX, inChunkZ) - 1;
    }

    /** Whether lava in a block has a surface with air to cool in. */
    private boolean hasAirAbove(LevelChunk chunk, int x, int y, int z) {
        BlockState above = chunk.getBlockState(cursor.set(x, y + 1, z));
        return !isLava(above) && !above.isCollisionShapeFullBlock(chunk, cursor);
    }

    /**
     * For {@link LavaSurfaceGrid#shoreMask}: anything that stands in the lava's way at its own level, as
     * the heightmap judges it, or water. More lava doesn't, nor does open air, where the lava runs over
     * an edge, nor a chunk that isn't loaded.
     */
    private boolean endsLava(int x, int y, int z) {
        LevelChunk chunk = scanning;
        if (chunk == null || level == null) {
            return false;
        }
        if (x >> 4 != chunk.getPos().x() || z >> 4 != chunk.getPos().z()) {
            chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
            if (chunk == null) {
                metMissingChunk = true;
                return false;
            }
        }
        BlockState state = chunk.getBlockState(neighbourCursor.set(x, y, z));
        return !isLava(state) && ENDS_COLUMNS.test(state);
    }

    /** Writes a slot's texels, unless it holds no lava and the texture has none there either. */
    private void upload(int slot, int chunkX, int chunkZ, FluidDataTexture target) {
        boolean holdsLava = highestLava[slot] != NO_LAVA;
        if (!holdsLava && !textureHoldsLava[slot]) {
            return;
        }
        textureHoldsLava[slot] = holdsLava;
        uploadBuffer.clear();
        grid.putChunk(chunkX, chunkZ, uploadBuffer);
        uploadBuffer.flip();
        target.writeLavaSurfaces((slot % CHUNKS) * 16, (slot / CHUNKS) * 16, uploadBuffer);
    }

    /** A new texture holds nothing that can be relied on, so every texel is written once. */
    private void uploadAll(FluidDataTexture target) {
        ByteBuffer everything = MemoryUtil.memAlloc(LavaSurfaceGrid.SIZE * LavaSurfaceGrid.ROWS * 4).order(ByteOrder.LITTLE_ENDIAN);
        try {
            grid.putAll(everything);
            target.writeAllLavaSurfaces(everything);
        } finally {
            MemoryUtil.memFree(everything);
        }
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            textureHoldsLava[slot] = highestLava[slot] != NO_LAVA;
        }
    }

    private static boolean isLava(BlockState state) {
        return state.getFluidState().is(FluidTags.LAVA);
    }

    private static int slotOf(int chunkX, int chunkZ) {
        return FluidColumnMap.slotOf(chunkX, chunkZ);
    }

    @Override
    public void close() {
        MemoryUtil.memFree(uploadBuffer);
    }
}
