package com.thenathe.litelights.render.feature.water;

import com.thenathe.litelights.api.ArrivalBudget;
import com.thenathe.litelights.render.feature.climate.LocalClimate;
import com.thenathe.litelights.render.feature.vegetation.LeafColours;
import com.thenathe.litelights.render.feature.weather.snow.VisualSnow;
import com.thenathe.litelights.render.timing.AbTiming;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Keeps the {@link FluidColumnGrid} for the 16 x 16 chunks around the camera current, and its texels
 * in the corner of the {@link FluidDataTexture}.
 *
 * <p>Each chunk owns a fixed 16 x 16 slot of the wrapping grid (chunk x mod 16, chunk z mod 16), so
 * the camera moving a chunk only rescans the chunks that came into range. A chunk is scanned when
 * it enters the window, loads, or has a block changed ({@link ColumnScan}): on a thread of its own,
 * nearest first, and what it finds is taken over a few chunks per frame ({@link ArrivalBudget}).
 * Only where a block changes close to the camera is it done in the same frame. A changed chunk's
 * texels are written again together with those of the chunks around it, a few chunks per frame as
 * well: flying brings a row of chunks into the window at once, and all of that in one frame is a
 * frame the player sees.
 *
 * <p>The scan also finds where falling water lands, for the waterfall foam and mist particles,
 * where rain stops in each column ({@link RainTopGrid}), for weather on glass, while there are puddles
 * whether it is rain that falls there, while foam drifts,
 * which way the water at each surface flows ({@link FluidFlowGrid}), and while the ocean waves are
 * on, which water is in an ocean biome and still ({@link OceanColumns}), from which a background
 * job works out the {@link ShoreField} whenever the columns have changed. While Leaves under trees is
 * on it also notes the canopy's colour and the ground fallen leaves may lie on ({@link GroundLeavesGrid}),
 * and while Snowy leaves and ground is on, the canopies open to the sky, whether their biome snows and
 * the bare ground under them ({@link SnowCoverGrid}).
 */
final class FluidColumnMap implements AutoCloseable {
    private static final int CHUNKS = FluidColumnGrid.SIZE / 16;
    private static final int SLOT_COUNT = CHUNKS * CHUNKS;
    /** Chunks that are with the scans' own thread at once. */
    private static final int MOST_SCANS_AT_ONCE = 16;
    /** A chunk that isn't read after this many frames is read on the render thread. */
    private static final int MOST_FRAMES_READING = 20;
    /** A block that changes within this many chunks of the camera shows in the same frame. */
    private static final int CLOSE_CHUNKS = 2;
    /** Chunks a frame whose texels are written again, nearest first: a changed chunk with the eight around it. */
    private static final int UPLOADS_PER_FRAME = 9;
    /** No chunk's texels wait for more frames than this, however much nearer ones keep changing. */
    private static final int MOST_FRAMES_WAITING = 8;
    /** Chunks a frame whose columns are asked whether it rains on them (256 biome lookups each). */
    private static final int RAIN_NOTES_PER_FRAME = 2;
    private static final long NO_CHUNK = Long.MIN_VALUE;
    private static final int NOT_READING = 0;
    /** Frames between workings-out of the snow's fanning while chunks change. */
    private static final int FAN_FRAMES = 10;
    /** The shore field is worked out again at most this often while columns keep changing, in nanoseconds. */
    private static final long SHORE_FIELD_INTERVAL = 300_000_000L;
    /** Slot offsets from the camera's chunk, nearest first. */
    private static final int[][] OFFSETS_NEAREST_FIRST = offsetsNearestFirst();
    private static final Executor SCANNER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Lightwork water map");
        thread.setDaemon(true);
        return thread;
    });

    /** A chunk that is being read, and the slot and the request of it that the scan is for. */
    private record Reading(ColumnScan scan, LevelChunk chunk, int slot, int request, int startedIn, CompletableFuture<Void> work) {
    }

    private final FluidColumnGrid grid = new FluidColumnGrid();
    private final RainTopGrid rainTops = new RainTopGrid();
    private final FluidFlowGrid flows = new FluidFlowGrid();
    private final OceanColumns oceanColumns = new OceanColumns();
    private final GroundLeavesGrid groundLeaves = new GroundLeavesGrid();
    private final GroundLeavesGrid.Tints groundTints = this::groundTint;
    private final SnowCoverGrid snowCover = new SnowCoverGrid();
    private final long[] slotChunk = new long[SLOT_COUNT];
    private final boolean[] needsScan = new boolean[SLOT_COUNT];
    /** Slots whose next scan is done here, in the same frame. */
    private final boolean[] scansAtOnce = new boolean[SLOT_COUNT];
    /** The request whose scan a slot waits for. The result of any other is for a chunk that is gone, or was started again since. */
    private final int[] reading = new int[SLOT_COUNT];
    private int lastRequest;
    /** Those that were started, the first of them first. */
    private final List<Reading> scans = new ArrayList<>();
    private final List<ColumnScan> spareScans = new ArrayList<>();
    private final ColumnScan ownScan = new ColumnScan();
    /** Whether a slot's next scan counts as a change whatever it finds: more than a block may have changed since the last. */
    private final boolean[] countsAsChanged = new boolean[SLOT_COUNT];
    private final boolean[] needsUpload = new boolean[SLOT_COUNT];
    /** Slots whose texels are written in this frame whatever else waits: the texture holds another chunk's there, or nothing. */
    private final boolean[] uploadsAtOnce = new boolean[SLOT_COUNT];
    private final int[] framesWaiting = new int[SLOT_COUNT];
    /** How many chunks' texels the last frame left for the next. */
    private int uploadsLeft;
    private final boolean[] needsRainNote = new boolean[SLOT_COUNT];
    private boolean shoreOnlyAgainstBlocks;
    private int foamMinBlocks;
    private final int[] reflectiveColumns = new int[SLOT_COUNT];
    /**
     * The highest fluid surface in each slot's column texels as last written to the texture, in the
     * texels' height steps (0: none). What the texture really holds, so shaders may skip work above it.
     */
    private final int[] slotHighestSurface = new int[SLOT_COUNT];
    /** Whether each slot's snow cover texels, as last written, have a plant standing in snow. */
    private final boolean[] slotPlantsInSnow = new boolean[SLOT_COUNT];
    /** What the grids held of a chunk before it was scanned again, and what they hold after. */
    private final long[] columnsBefore = new long[16 * 16 * 3];
    private final long[] columnsAfter = new long[16 * 16 * 3];
    private final int[] tintsBefore = new int[16 * 16];
    private final LongArrayList[] landingPositions = new LongArrayList[SLOT_COUNT];
    private final IntArrayList[] landingDrops = new IntArrayList[SLOT_COUNT];
    private final BlockPos.MutableBlockPos probeCursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos tintCursor = new BlockPos.MutableBlockPos();
    private final CoveredWater coveredWater = new CoveredWater();
    private @Nullable LevelChunk scanning;
    private final ByteBuffer uploadBuffer = MemoryUtil.memAlloc(16 * 16 * 4).order(ByteOrder.LITTLE_ENDIAN);

    private @Nullable ClientLevel level;
    private int minY;
    private int originChunkX;
    private int originChunkZ;
    private boolean hasOrigin;
    /** A/B switch: side B walks the window for chunks to scan every frame, as 1.1.9 did. */
    static final String ALWAYS_WALK = "water.scan_walk_always";
    /** Counts the frames whose scans changed any column, so readers can tell nothing changed. */
    private long changes;
    /** Some chunk was marked for scanning since the last walk over the window that found nothing left. */
    private boolean scanWanted;
    /** Some chunk may be ready to be asked whether it rains on it. */
    private boolean rainNotesWanted;
    /** Whether the columns are asked whether rain falls on them (only while there are puddles or rain to make them). */
    private boolean recordRain;
    /** Whether scans record the surface flow (only while foam drifts: it reads a few more blocks per water column). */
    private boolean recordFlow;
    /** Whether scans record the ocean columns and the shore field is kept (only while Ocean waves is on). */
    private boolean recordWaves;
    /** Whether scans note the canopy's colour and the ground leaves may lie on, and their texels are written (Leaves under trees). */
    private boolean recordGroundLeaves;
    /** Whether scans note where snow can gather on leaves and under trees, and their texels are written (Snowy leaves and ground). */
    private boolean recordSnowCover;
    /** Visual snow: plants stand in snow by its rule (Snow on blocks), and snow fans in under trees and overhangs. */
    private boolean visualPlants;
    private boolean fanTrees;
    private boolean fanOverhangs;
    private long visualSnowChanges = -1;
    private boolean fanStale;
    private int framesSinceFan;
    private int climateChanges = LocalClimate.changes();
    /** QA: chunks scanned and the nanoseconds the scans took, since the last reading. */
    private int scansDone;
    private long scanNanos;
    private boolean shoreFieldStale;
    private boolean shoreFieldUploadWanted;
    private long shoreFieldStarted;
    private @Nullable CompletableFuture<ShoreFieldJob> shoreFieldJob;
    private @Nullable ShoreFieldJob shoreFieldReady;
    private @Nullable ShoreFieldJob spareShoreFieldJob;
    private @Nullable ByteBuffer shoreFieldUpload;

    FluidColumnMap() {
        Arrays.fill(slotChunk, NO_CHUNK);
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            landingPositions[slot] = new LongArrayList();
            landingDrops[slot] = new IntArrayList();
        }
    }

    /** Once per frame, with no render pass open. */
    void update(ClientLevel currentLevel, double cameraX, double cameraZ, FluidDataTexture target) {
        if (currentLevel != level) {
            level = currentLevel;
            minY = currentLevel.getMinY();
            Arrays.fill(slotChunk, NO_CHUNK);
            Arrays.fill(reading, NOT_READING);
            hasOrigin = false;
        }
        int newOriginX = (int) Math.floor(cameraX / 16.0) - CHUNKS / 2;
        int newOriginZ = (int) Math.floor(cameraZ / 16.0) - CHUNKS / 2;
        if (!hasOrigin || newOriginX != originChunkX || newOriginZ != originChunkZ) {
            boolean hadOrigin = hasOrigin;
            int oldOriginX = originChunkX;
            int oldOriginZ = originChunkZ;
            originChunkX = newOriginX;
            originChunkZ = newOriginZ;
            hasOrigin = true;
            grid.setWindow(originChunkX * 16, originChunkZ * 16);
            claimSlots();
            if (hadOrigin) {
                markWhereNeighboursLeft(oldOriginX, oldOriginZ);
            }
        }
        // Where it snows changes with the season: every canopy is noted again, and where it rains.
        if (climateChanges != LocalClimate.changes()) {
            climateChanges = LocalClimate.changes();
            noteRainEverywhere();
            if (recordSnowCover) {
                rescanEverything();
            }
        }
        // The visual snow's shares moved a step or its look changed: plants in snow are noted again.
        long snowChanges = VisualSnow.changes();
        if (snowChanges != visualSnowChanges) {
            visualSnowChanges = snowChanges;
            if (recordSnowCover && (visualPlants || fanTrees || fanOverhangs)) {
                rescanEverything();
            }
        }
        int scanned = scanSome(currentLevel);
        if (snowCover.fanning() && recordSnowCover) {
            fanStale |= scanned > 0;
            // The fanning looks across chunks, so it is worked out for the whole window at once, a few times a second at most.
            if (fanStale && ++framesSinceFan >= FAN_FRAMES) {
                framesSinceFan = 0;
                fanStale = false;
                snowCover.computeFan(originChunkX * 16, originChunkZ * 16, (x, z) -> markUpload(x >> 4, z >> 4));
            }
        }
        if (recordRain && rainNotesWanted) {
            noteRain(currentLevel);
        }
        uploadChanged(target);
        if (recordWaves) {
            if (scanned > 0) {
                shoreFieldStale = true;
            }
            updateShoreField(target);
        }
    }

    /** Forgets the level and every column, as after leaving the world. */
    void reset() {
        level = null;
        Arrays.fill(slotChunk, NO_CHUNK);
        Arrays.fill(reading, NOT_READING);
        // Those still at work belong to the old level, and would keep it in memory.
        scans.clear();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            landingPositions[slot].clear();
            landingDrops[slot].clear();
        }
        hasOrigin = false;
        // A computation still running belongs to the old level: its result is dropped.
        shoreFieldJob = null;
        shoreFieldReady = null;
        shoreFieldStale = recordWaves;
    }

    /** The texture was made again: every slot's texels must be written again. */
    /**
     * The highest fluid surface anywhere in the column texels the texture holds, in their height
     * steps (above the level's lowest block, 64 a block); 0 when they hold no fluid.
     */
    int highestSurface() {
        int highest = 0;
        for (int surface : slotHighestSurface) {
            highest = Math.max(highest, surface);
        }
        return highest;
    }

    /** Whether any plant stands in snow in the snow cover texels the texture holds. */
    boolean anyPlantInSnow() {
        for (boolean plants : slotPlantsInSnow) {
            if (plants) {
                return true;
            }
        }
        return false;
    }

    void requestFullUpload() {
        uploadEverythingAtOnce();
        shoreFieldUploadWanted = shoreFieldReady != null;
    }

    private void uploadEverythingAtOnce() {
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            needsUpload[slot] = slotChunk[slot] != NO_CHUNK;
            uploadsAtOnce[slot] = needsUpload[slot];
        }
    }

    /**
     * Edge foam against blocks only, or against any ground near the waterline. The shore masks are
     * worked out as the texels are written, so a change writes every slot again; nothing is scanned.
     */
    void setShoreOnlyAgainstBlocks(boolean onlyAgainstBlocks) {
        if (onlyAgainstBlocks == shoreOnlyAgainstBlocks) {
            return;
        }
        shoreOnlyAgainstBlocks = onlyAgainstBlocks;
        grid.setShoreOnlyAgainstBlocks(onlyAgainstBlocks);
        uploadEverythingAtOnce();
    }

    /**
     * Foam only on bodies of water with more columns than this (Foam needs more than). Like the row
     * above, a change writes every slot again; nothing is scanned.
     */
    void setFoamMinBlocks(int minBlocks) {
        if (minBlocks == foamMinBlocks) {
            return;
        }
        foamMinBlocks = minBlocks;
        grid.setFoamMinBlocks(minBlocks);
        uploadEverythingAtOnce();
    }

    /**
     * Starts or stops recording the surface flow. Every chunk is scanned again, so the flow appears
     * (or is cleared) everywhere at once.
     */
    void setRecordFlow(boolean record) {
        if (record == recordFlow) {
            return;
        }
        recordFlow = record;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (slotChunk[slot] != NO_CHUNK) {
                needsScan[slot] = true;
                countsAsChanged[slot] = true;
                scanWanted = true;
            }
        }
    }

    /** Starts or stops asking whether rain falls on each column, for the puddles. Starting asks again everywhere. */
    void setRecordRain(boolean record) {
        if (record != recordRain) {
            recordRain = record;
            noteRainEverywhere();
        }
    }

    private void noteRainEverywhere() {
        Arrays.fill(needsRainNote, true);
        rainNotesWanted = true;
    }

    /**
     * Starts or stops recording what the ocean waves need. Turning it on scans every chunk again and
     * then works out the shore field; turning it off forgets the field.
     */
    void setRecordWaves(boolean record) {
        if (record == recordWaves) {
            return;
        }
        recordWaves = record;
        shoreFieldReady = null;
        shoreFieldStale = record;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (slotChunk[slot] != NO_CHUNK) {
                needsScan[slot] = true;
                countsAsChanged[slot] = true;
                scanWanted = true;
            }
        }
    }

    /**
     * Starts or stops noting where fallen leaves lie under trees. Every chunk is scanned again, so
     * they appear everywhere at once; while off the scan reads nothing more for them.
     */
    void setRecordGroundLeaves(boolean record) {
        if (record != recordGroundLeaves) {
            recordGroundLeaves = record;
            rescanEverything();
        }
    }

    /**
     * Starts or stops noting where snow can gather on leaves and under trees. Every chunk is
     * scanned again, so the snow shows everywhere at once; while off the scan reads nothing more for it.
     */
    void setRecordSnowCover(boolean record) {
        if (record != recordSnowCover) {
            recordSnowCover = record;
            rescanEverything();
        }
    }

    /**
     * Visual snow's parts the snow cover region carries: plants standing in snow by the visual snow's
     * own rule, and snow fanning in under trees and under overhangs. A change scans every chunk again.
     */
    void setVisualSnow(boolean plants, boolean trees, boolean overhangs) {
        if (plants != visualPlants || trees != fanTrees || overhangs != fanOverhangs) {
            visualPlants = plants;
            fanTrees = trees;
            fanOverhangs = overhangs;
            snowCover.setFanning(trees || overhangs);
            fanStale = true;
            if (recordSnowCover) {
                rescanEverything();
            }
        }
    }

    /** The block textures changed (a resource reload): the canopy colours are read again. */
    void leafColoursChanged() {
        if (recordGroundLeaves) {
            rescanEverything();
        }
    }

    void rescanEverything() {
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (slotChunk[slot] != NO_CHUNK) {
                needsScan[slot] = true;
                countsAsChanged[slot] = true;
                scanWanted = true;
            }
        }
    }

    /** How long the last shore field took to work out on its background thread, in milliseconds (for QA). */
    double shoreFieldMillis() {
        return shoreFieldReady == null ? Double.NaN : shoreFieldReady.nanos / 1.0e6;
    }

    /** The shore field's texel at a world column (0 outside the field or without one), for QA. */
    int shoreFieldForQa(int x, int z) {
        ShoreFieldJob shown = shoreFieldReady;
        if (shown == null || x < shown.minX || z < shown.minZ
            || x >= shown.minX + ShoreField.SIZE || z >= shown.minZ + ShoreField.SIZE) {
            return 0;
        }
        return shown.texels[x - shown.minX + (z - shown.minZ) * ShoreField.SIZE];
    }

    /** Whether a shore field for the current columns is in the texture, so the waves may read it. */
    boolean hasShoreField() {
        return recordWaves && shoreFieldReady != null && !shoreFieldUploadWanted;
    }

    /**
     * A block changed. The flow at a column depends on its neighbours, so while it is recorded a
     * change on a chunk's edge also rescans the chunk across that edge.
     */
    void markBlock(int x, int z) {
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        markChanged(chunkX, chunkZ);
        if (!recordFlow) {
            return;
        }
        int inX = x & 15;
        int inZ = z & 15;
        if (inX == 0 || inX == 15) {
            markChanged(chunkX + (inX == 0 ? -1 : 1), chunkZ);
        }
        if (inZ == 0 || inZ == 15) {
            markChanged(chunkX, chunkZ + (inZ == 0 ? -1 : 1));
        }
    }

    /** What changes close to the camera is there to see in the same frame. */
    private void markChanged(int chunkX, int chunkZ) {
        boolean isClose = Math.max(Math.abs(chunkX - originChunkX - CHUNKS / 2), Math.abs(chunkZ - originChunkZ - CHUNKS / 2)) <= CLOSE_CHUNKS;
        scansAtOnce[slotOf(chunkX, chunkZ)] |= isClose;
        markBlocksOf(chunkX, chunkZ);
    }

    /** A chunk arrived or left. */
    void markChunk(int chunkX, int chunkZ) {
        int slot = slotOf(chunkX, chunkZ);
        if (slotChunk[slot] == chunkKey(chunkX, chunkZ)) {
            countsAsChanged[slot] = true;
        }
        markBlocksOf(chunkX, chunkZ);
    }

    /** Blocks of a chunk changed, most often ones its columns don't show: a farm, a door, redstone. */
    private void markBlocksOf(int chunkX, int chunkZ) {
        int slot = slotOf(chunkX, chunkZ);
        if (slotChunk[slot] == chunkKey(chunkX, chunkZ)) {
            needsScan[slot] = true;
            scanWanted = true;
        }
    }

    /** Goes up whenever a scan changed columns (or emptied a chunk's). */
    long changes() {
        return changes;
    }

    int originBlockX() {
        return originChunkX * 16;
    }

    int originBlockZ() {
        return originChunkZ * 16;
    }

    int minY() {
        return minY;
    }

    boolean hasOrigin() {
        return hasOrigin;
    }

    /** Whether any water or ice surface is in range (when not, the scene copy is skipped). */
    boolean hasReflectiveSurface() {
        for (int count : reflectiveColumns) {
            if (count > 0) {
                return true;
            }
        }
        return false;
    }

    /** Every chunk in the window that exists has been scanned and its texels written (for the QA harness). */
    boolean isComplete() {
        return hasOrigin && !scanWanted && scans.isEmpty() && uploadsLeft == 0;
    }

    /** QA only: a column's packed value and its shader texel, or zeros outside the map. */
    int[] columnForQa(int x, int z) {
        if (!contains(x, z)) {
            return new int[] {0, 0};
        }
        return new int[] {grid.get(x, z), grid.texel(x, z)};
    }

    /** QA only: a column's ground leaves texel, or 0 outside the map or while Leaves under trees is off. */
    int groundLeavesForQa(int x, int z) {
        if (!contains(x, z) || !recordGroundLeaves) {
            return 0;
        }
        return groundLeaves.texel(x, z, minY, grid, groundTints);
    }

    /** QA only: a column's snow cover texel, or 0 outside the map or while Snowy leaves and ground is off. */
    int snowCoverForQa(int x, int z) {
        if (!contains(x, z) || !recordSnowCover) {
            return 0;
        }
        return snowCover.texel(x, z, grid);
    }

    /** QA only: chunks scanned and their milliseconds since the last call. */
    double[] takeScanReadings() {
        double[] readings = {scansDone, scanNanos / 1.0e6};
        scansDone = 0;
        scanNanos = 0L;
        return readings;
    }

    /** The surface height of the fluid in a column, or NaN, for the jump splash. */
    double surfaceY(int x, int z) {
        if (!contains(x, z)) {
            return Double.NaN;
        }
        int column = grid.get(x, z);
        return FluidColumnGrid.hasFluid(column) ? FluidColumnGrid.surfaceY(column, minY) : Double.NaN;
    }

    /**
     * The surface of open water in a column, or NaN: no fluid, lava, falling water or a column not
     * read yet. For the wakes, which only cross still and flowing water at its top.
     */
    double openWaterSurfaceY(int x, int z) {
        if (!contains(x, z)) {
            return Double.NaN;
        }
        int column = grid.get(x, z);
        boolean open = FluidColumnGrid.hasFluid(column) && (column & (FluidColumnGrid.LAVA | FluidColumnGrid.FALLING)) == 0
            && (column & FluidColumnGrid.KNOWN) != 0;
        return open ? FluidColumnGrid.surfaceY(column, minY) : Double.NaN;
    }

    interface LandingConsumer {
        void accept(int x, int y, int z, int drop);
    }

    /** Waterfall landings in chunks within {@code chunkRadius} of the camera's chunk. */
    void forEachLanding(int chunkRadius, LandingConsumer consumer) {
        int centreX = originChunkX + CHUNKS / 2;
        int centreZ = originChunkZ + CHUNKS / 2;
        for (int chunkZ = centreZ - chunkRadius; chunkZ <= centreZ + chunkRadius; chunkZ++) {
            for (int chunkX = centreX - chunkRadius; chunkX <= centreX + chunkRadius; chunkX++) {
                int slot = slotOf(chunkX, chunkZ);
                if (slotChunk[slot] != chunkKey(chunkX, chunkZ)) {
                    continue;
                }
                LongArrayList positions = landingPositions[slot];
                IntArrayList drops = landingDrops[slot];
                for (int i = 0; i < positions.size(); i++) {
                    long packed = positions.getLong(i);
                    consumer.accept(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed), drops.getInt(i));
                }
            }
        }
    }

    private boolean contains(int x, int z) {
        int inMapX = x - originChunkX * 16;
        int inMapZ = z - originChunkZ * 16;
        return hasOrigin && inMapX >= 0 && inMapZ >= 0 && inMapX < FluidColumnGrid.SIZE && inMapZ < FluidColumnGrid.SIZE;
    }

    /** Points every slot at the chunk it holds in the current window; slots whose chunk changed start empty. */
    private void claimSlots() {
        for (int slotZ = 0; slotZ < CHUNKS; slotZ++) {
            for (int slotX = 0; slotX < CHUNKS; slotX++) {
                int chunkX = originChunkX + Math.floorMod(slotX - originChunkX, CHUNKS);
                int chunkZ = originChunkZ + Math.floorMod(slotZ - originChunkZ, CHUNKS);
                int slot = slotX + slotZ * CHUNKS;
                long key = chunkKey(chunkX, chunkZ);
                if (slotChunk[slot] != key) {
                    slotChunk[slot] = key;
                    grid.clearChunk(chunkX, chunkZ);
                    rainTops.clearChunk(chunkX, chunkZ);
                    flows.clearChunk(chunkX, chunkZ);
                    oceanColumns.clearChunk(chunkX, chunkZ);
                    groundLeaves.clearChunk(chunkX, chunkZ);
                    snowCover.clearChunk(chunkX, chunkZ);
                    landingPositions[slot].clear();
                    landingDrops[slot].clear();
                    reflectiveColumns[slot] = 0;
                    needsScan[slot] = true;
                    scansAtOnce[slot] = false;
                    reading[slot] = NOT_READING;
                    needsRainNote[slot] = true;
                    rainNotesWanted = true;
                    scanWanted = true;
                    // The texture still holds the texels of the chunk that left the slot, sixteen chunks from here.
                    needsUpload[slot] = true;
                    uploadsAtOnce[slot] = true;
                }
            }
        }
    }

    /**
     * Has up to a few chunks that need it read, nearest first, and takes over those that are. Returns how many chunks'
     * columns changed.
     */
    private int scanSome(ClientLevel currentLevel) {
        int changed = takeFinished(currentLevel);
        if (scanWanted || AbTiming.flipped(ALWAYS_WALK)) {
            changed += startScans(currentLevel);
        }
        if (changed > 0) {
            changes++;
        }
        return changed;
    }

    /** Walks over the window for chunks to read, which only has to be done while {@link #scanWanted} says that some are marked. */
    private int startScans(ClientLevel currentLevel) {
        scanWanted = false;
        int changed = 0;
        int centreX = originChunkX + CHUNKS / 2;
        int centreZ = originChunkZ + CHUNKS / 2;
        ColumnScan.Parts parts = new ColumnScan.Parts(recordFlow, recordWaves, recordGroundLeaves, recordSnowCover, visualPlants, fanTrees, fanOverhangs);
        for (int[] offset : OFFSETS_NEAREST_FIRST) {
            int chunkX = centreX + offset[0];
            int chunkZ = centreZ + offset[1];
            int slot = slotOf(chunkX, chunkZ);
            if (!needsScan[slot]) {
                continue;
            }
            LevelChunk chunk = currentLevel.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk == null) {
                // Not here yet: stays empty until its load event marks it again.
                needsScan[slot] = false;
                scansAtOnce[slot] = false;
                reading[slot] = NOT_READING;
                if (reflectiveColumns[slot] != 0 || !landingPositions[slot].isEmpty() || rainTops.get(chunkX * 16, chunkZ * 16) != 0) {
                    grid.clearChunk(chunkX, chunkZ);
                    rainTops.clearChunk(chunkX, chunkZ);
                    flows.clearChunk(chunkX, chunkZ);
                    oceanColumns.clearChunk(chunkX, chunkZ);
                    groundLeaves.clearChunk(chunkX, chunkZ);
                    snowCover.clearChunk(chunkX, chunkZ);
                    landingPositions[slot].clear();
                    landingDrops[slot].clear();
                    reflectiveColumns[slot] = 0;
                    markUploadAround(chunkX, chunkZ);
                    changed++;
                }
                continue;
            }
            // One that changes all the time is read again after it was taken over, or it never would be.
            if (!scansAtOnce[slot] && (scans.size() >= MOST_SCANS_AT_ONCE || reading[slot] != NOT_READING)) {
                scanWanted = true;
                continue;
            }
            needsScan[slot] = false;
            if (scansAtOnce[slot]) {
                scansAtOnce[slot] = false;
                reading[slot] = NOT_READING;
                long started = System.nanoTime();
                ownScan.read(currentLevel, chunk, parts);
                changed += takeOver(ownScan, chunk, slot) ? 1 : 0;
                scanNanos += System.nanoTime() - started;
            } else {
                startScan(currentLevel, chunk, slot, parts);
            }
        }
        return changed;
    }

    /** Has a chunk read by the scans' own thread. */
    private void startScan(ClientLevel currentLevel, LevelChunk chunk, int slot, ColumnScan.Parts parts) {
        // The game makes a heightmap the first time somebody asks for it, which only this thread may do.
        chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0);
        boolean hasNeighbours = loadedAllRound(currentLevel, chunk.getPos().x(), chunk.getPos().z());
        ColumnScan scan = spareScans.isEmpty() ? new ColumnScan() : spareScans.removeLast();
        int request = ++lastRequest;
        reading[slot] = request;
        scans.add(new Reading(scan, chunk, slot, request, ArrivalBudget.shared().frame(), CompletableFuture.runAsync(() -> {
            scan.read(currentLevel, chunk, parts);
            if (hasNeighbours) {
                scan.readTints(currentLevel, chunk);
            }
        }, SCANNER)));
    }

    /**
     * Takes over the chunks that have been read, in the order they were started, as far as this frame has time for it. One that
     * isn't done after many frames is read here instead. Returns how many chunks' columns changed.
     */
    private int takeFinished(ClientLevel currentLevel) {
        if (scans.isEmpty()) {
            return 0;
        }
        long started = System.nanoTime();
        int changed = 0;
        try (ArrivalBudget.Part part = ArrivalBudget.shared().begin(scans.size(), scans.getFirst().startedIn)) {
            for (Iterator<Reading> waiting = scans.iterator(); waiting.hasNext(); ) {
                Reading next = waiting.next();
                boolean isWanted = reading[next.slot] == next.request;
                if (!next.work.isDone()) {
                    if (isWanted && ArrivalBudget.shared().frame() - next.startedIn >= MOST_FRAMES_READING) {
                        readAgainAtOnce(next.slot);
                    }
                    continue;
                }
                if (isWanted && !part.hasRoom()) {
                    break;
                }
                waiting.remove();
                if (next.work.isCompletedExceptionally()) {
                    // Most likely a block changed while it was read, which can't happen on this thread.
                    if (isWanted) {
                        readAgainAtOnce(next.slot);
                    }
                    continue;
                }
                if (isWanted) {
                    reading[next.slot] = NOT_READING;
                    changed += takeOver(next.scan, next.chunk, next.slot) ? 1 : 0;
                }
                spareScans.add(next.scan);
            }
        }
        scanNanos += System.nanoTime() - started;
        return changed;
    }

    private void readAgainAtOnce(int slot) {
        reading[slot] = NOT_READING;
        needsScan[slot] = true;
        scansAtOnce[slot] = true;
        scanWanted = true;
    }

    /** Puts what a scan found into the grids, and has the texels written again that show it. Returns whether it was anything new. */
    private boolean takeOver(ColumnScan scan, LevelChunk chunk, int slot) {
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        boolean mayBeUnchanged = !countsAsChanged[slot];
        // If it was marked again meanwhile, the scan that is still to come counts as a change too.
        countsAsChanged[slot] &= needsScan[slot];
        if (mayBeUnchanged) {
            readColumns(chunkX * 16, chunkZ * 16, columnsBefore);
            groundLeaves.copyTints(chunkX, chunkZ, tintsBefore);
        }
        store(scan, chunk, slot);
        if (mayBeUnchanged && holdsSameColumns(chunkX, chunkZ)) {
            return false;
        }
        // Rain turns to snow with height, and a neighbour of this chunk may have waited for it.
        needsRainNote[slot] = true;
        rainNotesWanted = true;
        markUploadAround(chunkX, chunkZ);
        return true;
    }

    /** Whether the slot's chunk is still to be read, or is being read. */
    private boolean isToBeRead(int slot) {
        return needsScan[slot] || reading[slot] != NOT_READING;
    }

    /** Whether a scan found a chunk's columns just as they were, with their ground in the same colours. */
    private boolean holdsSameColumns(int chunkX, int chunkZ) {
        readColumns(chunkX * 16, chunkZ * 16, columnsAfter);
        return Arrays.equals(columnsBefore, columnsAfter)
            && (!recordGroundLeaves || groundLeaves.hasSameTints(chunkX, chunkZ, tintsBefore, minY, groundTints));
    }

    /** Everything a scan notes of a chunk's columns that the texture or the fields worked out from them show. */
    private void readColumns(int baseX, int baseZ, long[] out) {
        int index = 0;
        for (int z = baseZ; z < baseZ + 16; z++) {
            for (int x = baseX; x < baseX + 16; x++) {
                out[index++] = (long) grid.get(x, z) << 32 | (long) rainTops.get(x, z) << 16 | flows.get(x, z) & 0xFFFF;
                out[index++] = groundLeaves.get(x, z) | (long) oceanColumns.get(x, z) << 56;
                out[index++] = snowCover.get(x, z);
            }
        }
    }

    /**
     * Asks the game whether rain falls on the columns of a few chunks, nearest first. The game blends
     * biomes a few blocks across their borders, so a chunk waits for the eight around it: beside one
     * that isn't loaded the answer could be wrong. Until then its columns count as dry.
     */
    private void noteRain(ClientLevel currentLevel) {
        int centreX = originChunkX + CHUNKS / 2;
        int centreZ = originChunkZ + CHUNKS / 2;
        int noted = 0;
        for (int[] offset : OFFSETS_NEAREST_FIRST) {
            int chunkX = centreX + offset[0];
            int chunkZ = centreZ + offset[1];
            int slot = slotOf(chunkX, chunkZ);
            if (!needsRainNote[slot] || isToBeRead(slot) || !loadedAllRound(currentLevel, chunkX, chunkZ)) {
                continue;
            }
            if (noted == RAIN_NOTES_PER_FRAME) {
                return;
            }
            boolean changed = false;
            for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
                for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
                    // Over the block the rain stops on, where the game's own rain asks.
                    probeCursor.set(x, RainTopGrid.rainTopY(rainTops.get(x, z), minY) + 1, z);
                    changed |= rainTops.setRains(x, z, LocalClimate.fallAt(currentLevel, probeCursor) == Biome.Precipitation.RAIN);
                }
            }
            needsRainNote[slot] = false;
            // The chunk's own rain texels only; nothing in its neighbours is worked out from them.
            needsUpload[slot] |= changed;
            noted++;
        }
        rainNotesWanted = false;
    }

    private static boolean loadedAllRound(ClientLevel level, int chunkX, int chunkZ) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                // Not the level's own hasChunk: on the client that is true everywhere, and a chunk that isn't here is plains.
                if (!level.getChunkSource().hasChunk(chunkX + dx, chunkZ + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The window moved. The chunks along its edge that had a neighbour in the old window and have none
     * there now lost what their shore and canopy data read of it: they are worked out again, so nothing
     * stale from before the move remains. The rest of the edge reads what it read before.
     */
    private void markWhereNeighboursLeft(int oldOriginX, int oldOriginZ) {
        for (int i = 0; i < CHUNKS; i++) {
            markIfNeighbourLeft(originChunkX + i, originChunkZ, oldOriginX, oldOriginZ);
            markIfNeighbourLeft(originChunkX + i, originChunkZ + CHUNKS - 1, oldOriginX, oldOriginZ);
            markIfNeighbourLeft(originChunkX, originChunkZ + i, oldOriginX, oldOriginZ);
            markIfNeighbourLeft(originChunkX + CHUNKS - 1, originChunkZ + i, oldOriginX, oldOriginZ);
        }
    }

    private void markIfNeighbourLeft(int chunkX, int chunkZ, int oldOriginX, int oldOriginZ) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int x = chunkX + dx;
                int z = chunkZ + dz;
                if (isInWindow(x, z, oldOriginX, oldOriginZ) && !isInWindow(x, z, originChunkX, originChunkZ)) {
                    markUpload(chunkX, chunkZ);
                    return;
                }
            }
        }
    }

    private static boolean isInWindow(int chunkX, int chunkZ, int originX, int originZ) {
        return chunkX >= originX && chunkZ >= originZ && chunkX < originX + CHUNKS && chunkZ < originZ + CHUNKS;
    }

    private void markUpload(int chunkX, int chunkZ) {
        int slot = slotOf(chunkX, chunkZ);
        if (slotChunk[slot] == chunkKey(chunkX, chunkZ)) {
            needsUpload[slot] = true;
        }
    }

    /**
     * Whether a chunk or one beside it is still to be read, which marks the chunk's texels once more. New land arrives
     * in rows, and without this the same texels would be written again for each chunk of a row.
     */
    private boolean isReadingAround(int chunkX, int chunkZ) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int slot = slotOf(chunkX + dx, chunkZ + dz);
                if (isToBeRead(slot) && slotChunk[slot] == chunkKey(chunkX + dx, chunkZ + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A chunk's columns feed its neighbours' shore and canopy data, so their texels change too. */
    private void markUploadAround(int chunkX, int chunkZ) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int slot = slotOf(chunkX + dx, chunkZ + dz);
                if (slotChunk[slot] == chunkKey(chunkX + dx, chunkZ + dz)) {
                    needsUpload[slot] = true;
                }
            }
        }
    }

    /** Takes over what a scan found of a chunk. */
    private void store(ColumnScan scan, LevelChunk chunk, int slot) {
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        landingPositions[slot].clear();
        landingPositions[slot].addAll(scan.landingPositions);
        landingDrops[slot].clear();
        landingDrops[slot].addAll(scan.landingDrops);
        for (int index = 0; index < ColumnScan.COLUMNS; index++) {
            int x = baseX + (index & 15);
            int z = baseZ + (index >> 4);
            grid.set(x, z, scan.columns[index]);
            rainTops.set(x, z, scan.rainTops[index]);
            flows.set(x, z, scan.flows[index]);
            oceanColumns.set(x, z, scan.oceanKinds[index]);
            if (scan.parts().groundLeaves()) {
                groundLeaves.set(x, z, scan.canopyColours[index], scan.leafGround[index], minY);
                if (scan.leafTints[index] != ColumnScan.NO_TINT) {
                    groundLeaves.setTint(x, z, scan.leafTints[index]);
                }
            }
            if (scan.parts().snowCover()) {
                snowCover.set(x, z, scan.snowFlags[index], scan.snowCanopies[index], scan.snowGround[index]);
                snowCover.setFan(x, z, scan.fanKinds[index], scan.fanHeights[index]);
            }
        }
        scanning = chunk;
        // Across the chunk's border it goes by what the map has of the chunks around, so it can't be part of the scan.
        int covered = coveredWater.flood(grid, minY, baseX, baseZ, this::waterSurface, this::coveredWaterCarriesOn);
        scanning = null;
        reflectiveColumns[slot] = scan.reflective + covered;
        scansDone++;
    }

    /** For {@link GroundLeavesGrid}: the tint of the ground block at a column, read when its first texel with leaves is written. */
    private int groundTint(int x, int y, int z) {
        if (level == null) {
            return 0xFFFFFF;
        }
        tintCursor.set(x, y, z);
        return LeafColours.tint(level.getBlockState(tintCursor), level, tintCursor);
    }

    // --- The shore field ---

    /** One computation of the shore field: its inputs, copied on the render thread, and its result. */
    private static final class ShoreFieldJob {
        final int[] columns = new int[FluidColumnGrid.SIZE * FluidColumnGrid.SIZE];
        final byte[] kinds = new byte[FluidColumnGrid.SIZE * FluidColumnGrid.SIZE];
        final int[] texels = new int[FluidColumnGrid.SIZE * FluidColumnGrid.SIZE];
        final ShoreField field = new ShoreField();
        int minX;
        int minZ;
        long nanos;

        ShoreFieldJob run() {
            long started = System.nanoTime();
            field.compute(columns, kinds, texels);
            nanos = System.nanoTime() - started;
            return this;
        }
    }

    /**
     * Starts a computation when the columns changed and none is running (at most every 0.3 s), and
     * uploads a finished one. The job's arrays are reused: one is computed while the last result
     * stays in hand for uploading again if the texture is made again.
     */
    private void updateShoreField(FluidDataTexture target) {
        if (shoreFieldJob != null && shoreFieldJob.isDone()) {
            // Let go of first: a failed one throws here, and would again in every frame.
            CompletableFuture<ShoreFieldJob> done = shoreFieldJob;
            shoreFieldJob = null;
            ShoreFieldJob finished = done.join();
            if (finished.minX == originBlockX() && finished.minZ == originBlockZ()) {
                spareShoreFieldJob = shoreFieldReady;
                shoreFieldReady = finished;
                shoreFieldUploadWanted = true;
            } else {
                spareShoreFieldJob = finished;
                shoreFieldStale = true;
            }
        }
        long now = System.nanoTime();
        if (shoreFieldStale && shoreFieldJob == null && hasOrigin && now - shoreFieldStarted >= SHORE_FIELD_INTERVAL) {
            ShoreFieldJob job = spareShoreFieldJob != null ? spareShoreFieldJob : new ShoreFieldJob();
            spareShoreFieldJob = null;
            job.minX = originBlockX();
            job.minZ = originBlockZ();
            grid.copyWindow(job.columns);
            oceanColumns.copyWindow(job.minX, job.minZ, job.kinds);
            shoreFieldStale = false;
            shoreFieldStarted = now;
            shoreFieldJob = CompletableFuture.supplyAsync(job::run, Util.backgroundExecutor());
        }
        if (shoreFieldUploadWanted && shoreFieldReady != null) {
            shoreFieldUploadWanted = false;
            uploadShoreField(shoreFieldReady, target);
        }
    }

    /** The field's texels are in window order; the texture wraps world columns like the column map. */
    private void uploadShoreField(ShoreFieldJob job, FluidDataTexture target) {
        int size = FluidColumnGrid.SIZE;
        if (shoreFieldUpload == null) {
            shoreFieldUpload = MemoryUtil.memAlloc(size * size * 4).order(ByteOrder.LITTLE_ENDIAN);
        }
        ByteBuffer buffer = shoreFieldUpload;
        buffer.clear();
        for (int textureZ = 0; textureZ < size; textureZ++) {
            int windowZ = (textureZ - job.minZ) & (size - 1);
            for (int textureX = 0; textureX < size; textureX++) {
                int windowX = (textureX - job.minX) & (size - 1);
                buffer.putInt(job.texels[windowX + windowZ * size]);
            }
        }
        buffer.flip();
        target.writeShoreField(buffer);
    }

    /** For {@link CoveredWater}: the water surface in a block, read from the chunk being scanned or a loaded neighbour. */
    private double waterSurface(int x, int y, int z) {
        LevelChunk chunk = scanning;
        if (chunk == null || level == null) {
            return Double.NaN;
        }
        if (x >> 4 != chunk.getPos().x() || z >> 4 != chunk.getPos().z()) {
            chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
            if (chunk == null) {
                return Double.NaN;
            }
        }
        BlockState state = chunk.getBlockState(probeCursor.set(x, y, z));
        FluidState fluid = state.getFluidState();
        if (!fluid.is(FluidTags.WATER) || state.isFaceSturdy(chunk, probeCursor, Direction.UP)
            || chunk.getFluidState(probeCursor.set(x, y + 1, z)).is(FluidTags.WATER)) {
            return Double.NaN;
        }
        return y + fluid.getHeight(chunk, probeCursor.set(x, y, z));
    }

    /** Covered water carries on into a neighbouring chunk: scan that one again, seeded by this one's water. */
    private void coveredWaterCarriesOn(int x, int z) {
        markBlocksOf(x >> 4, z >> 4);
    }

    /**
     * Writes the texels of the chunks that are marked, nearest first. Those that can't wait all go in
     * this frame, the others a few per frame and none later than a few frames on.
     */
    private void uploadChanged(FluidDataTexture target) {
        int centreX = originChunkX + CHUNKS / 2;
        int centreZ = originChunkZ + CHUNKS / 2;
        int uploaded = 0;
        int left = 0;
        ArrivalBudget.Part part = ArrivalBudget.shared().begin(uploadsLeft, ArrivalBudget.shared().frame());
        for (int[] offset : OFFSETS_NEAREST_FIRST) {
            int slot = slotOf(centreX + offset[0], centreZ + offset[1]);
            if (!needsUpload[slot] || slotChunk[slot] == NO_CHUNK) {
                continue;
            }
            boolean canWait = !uploadsAtOnce[slot] && framesWaiting[slot] < MOST_FRAMES_WAITING;
            if (canWait && (uploaded >= UPLOADS_PER_FRAME || isReadingAround(centreX + offset[0], centreZ + offset[1]) || !part.hasRoom())) {
                framesWaiting[slot]++;
                left++;
                continue;
            }
            uploaded++;
            needsUpload[slot] = false;
            uploadsAtOnce[slot] = false;
            framesWaiting[slot] = 0;
            long key = slotChunk[slot];
            int baseX = chunkX(key) * 16;
            int baseZ = chunkZ(key) * 16;
            uploadBuffer.clear();
            int highest = 0;
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int texel = grid.texel(baseX + x, baseZ + z);
                    highest = Math.max(highest, texel & FluidColumnGrid.TEXEL_HEIGHT_BITS);
                    uploadBuffer.putInt(texel);
                }
            }
            slotHighestSurface[slot] = highest;
            uploadBuffer.flip();
            target.writeColumns((slot % CHUNKS) * 16, (slot / CHUNKS) * 16, uploadBuffer);
            uploadBuffer.clear();
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    uploadBuffer.putInt(rainTops.texel(baseX + x, baseZ + z) | flows.texelBits(baseX + x, baseZ + z));
                }
            }
            uploadBuffer.flip();
            target.writeRainTops((slot % CHUNKS) * 16, (slot / CHUNKS) * 16, uploadBuffer);
            if (recordGroundLeaves) {
                uploadBuffer.clear();
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        uploadBuffer.putInt(groundLeaves.texel(baseX + x, baseZ + z, minY, grid, groundTints));
                    }
                }
                uploadBuffer.flip();
                target.writeGroundLeaves((slot % CHUNKS) * 16, (slot / CHUNKS) * 16, uploadBuffer);
            }
            if (recordSnowCover) {
                uploadBuffer.clear();
                boolean plants = false;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int texel = snowCover.texel(baseX + x, baseZ + z, grid);
                        plants |= (texel & SnowCoverGrid.PLANT_IN_SNOW) != 0;
                        uploadBuffer.putInt(texel);
                    }
                }
                slotPlantsInSnow[slot] = plants;
                uploadBuffer.flip();
                target.writeSnowCover((slot % CHUNKS) * 16, (slot / CHUNKS) * 16, uploadBuffer);
            }
        }
        part.close();
        uploadsLeft = left;
    }

    static int slotOf(int chunkX, int chunkZ) {
        return Math.floorMod(chunkX, CHUNKS) + Math.floorMod(chunkZ, CHUNKS) * CHUNKS;
    }

    static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    private static int chunkX(long key) {
        return (int) (key >> 32);
    }

    private static int chunkZ(long key) {
        return (int) key;
    }

    static int[][] offsetsNearestFirst() {
        int[][] offsets = new int[SLOT_COUNT][];
        int index = 0;
        for (int dz = -CHUNKS / 2; dz < CHUNKS / 2; dz++) {
            for (int dx = -CHUNKS / 2; dx < CHUNKS / 2; dx++) {
                offsets[index++] = new int[] {dx, dz};
            }
        }
        Arrays.sort(offsets, (a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        return offsets;
    }

    @Override
    public void close() {
        MemoryUtil.memFree(uploadBuffer);
        if (shoreFieldUpload != null) {
            MemoryUtil.memFree(shoreFieldUpload);
        }
    }
}
