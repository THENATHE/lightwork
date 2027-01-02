package com.thenathe.lightwork.render.gridrays;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.engine.vulkan.Barriers;
import com.thenathe.lightwork.engine.vulkan.DeviceCopies;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.engine.vulkan.OptionalFeatures;
import com.thenathe.lightwork.render.RenderSettings;
import com.thenathe.lightwork.render.RenderSettingsAccess;
import com.thenathe.lightwork.render.feature.shapes.GrowthRules;
import com.thenathe.lightwork.render.feature.shapes.GrowthWorld;
import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The copy of the loaded world's blocks that grid rays are stepped through, in the graphics card's memory, and
 * what keeps it current: chunks that arrive and leave and blocks that change. The layout is {@link GridFormat}'s.
 *
 * <p>Sections are turned into records on worker threads, from copies of their blocks taken on the render thread.
 * The render thread only copies, hands out room and sends what is ready, each within a budget for a frame, so
 * that a flight over new land doesn't hitch.
 *
 * <p>The table of sections wraps around: a column's place in it is its position modulo the table's width, which
 * is more than twice the render distance. Rays only look at sections within half that width of the camera. The
 * sections of a column lie next to each other in it, so that a column is written in one piece.
 */
public final class BlockGrid implements AutoCloseable {
    /** For tests: {@code lightwork.gridrays.disable} and {@code lightwork.gridrays.simulateMissing}, see {@link OptionalFeatures}. */
    private static final OptionalFeatures FEATURES = new OptionalFeatures("grid rays", "lightwork.gridrays",
        () -> new FeatureSet("Lightwork grid rays", Set.of(), Set.of(new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "bufferDeviceAddress"))),
        () -> true);

    private static final int BUFFER_USAGE = DeviceMemory.STORAGE | DeviceCopies.TARGET;
    /** Chunks and sections whose blocks are copied for the workers in one frame, if the {@link ArrivalBudget} lets it. */
    private static final int MOST_COLUMNS_PER_FRAME = 32;
    private static final int MOST_STARTS_PER_FRAME = 384;
    /** The same while a loading screen is up, which waits for the blocks near the player ({@link #isReadyAround}). */
    private static final long LOADING_START_BUDGET_NANOS = 4_000_000L;
    private static final int MOST_IN_FLIGHT = 768;
    /** Words of finished records sent to the graphics card in one frame, a megabyte. */
    private static final int MOST_WORDS_PER_FRAME = 1 << 18;
    /** What a mob's box counts for past its sides where rays stop at the box itself: rounding, and no more. */
    private static final float MOVER_EDGE = 0.1f;
    /** {@code -Dlightwork.gridrays.moverDirections=false} has every lamp ray near a mob look at the boxes, for comparing. */
    private static final boolean MOVER_DIRECTIONS = !"false".equals(System.getProperty("lightwork.gridrays.moverDirections"));
    private static final int MOST_SECTIONS_IN_HEIGHT = 64;
    /** Room behind the kinds, the shapes and the holes for those of shared block spaces, once there are any. */
    private static final int SPARE_WORDS = 1 << 14;
    /** The kinds are worked out again at most this often for being too many. */
    private static final long FULL_KINDS_LAST_NANOS = 300_000_000_000L;
    private static final long NO_COLUMN = Long.MIN_VALUE;
    /** How many chunks around the camera's have to be in the grid for {@link #isReadyAround}. Few torches further off are told apart. */
    private static final int READY_CHUNKS = 3;

    /**
     * A worker's record, which sides of the section have blocks, whether it has block spaces that Joinery shares and what sticks
     * out of those, and the generation its build started in; only the render thread decides whether it is stale.
     */
    private record Built(long sectionKey, int[] record, int sides, boolean hasSharedSpaces, List<SpacesOfSection.Overhang> overhangs, long generation) {
    }

    /**
     * What a frame's uniform block says of the grid, so that a ray gets to its first section without reading the header.
     *
     * @param header           the address of the header, which is where {@code LightworkTracedSun.zw} points
     * @param table            the address of the table of sections
     * @param low              the first block the grid has, in the world
     * @param high             one past its last block
     * @param tableBits        how many bits of a column's x and z the table goes by
     * @param sectionsInHeight how many sections a column has
     * @param lowestSection    the y of a column's first section
     * @param moverGroups      how many groups of boxes of things that move there are
     * @param moverLights      which lights these are in the way of, {@link GridFormat#MOVERS_SHADE_SUN} and {@link GridFormat#MOVERS_SHADE_LAMPS}
     * @param across           where a place is in the picture of the boxes as the sun or moon sees them ({@link MoverBoxes.Packed})
     * @param along            the same for the picture's rows
     */
    public record Frame(long header, long table, int[] low, int[] high, int tableBits, int sectionsInHeight, int lowestSection,
                        int moverGroups, int moverLights, float[] across, float[] along) {
    }

    /** The sections of a loaded chunk, by their height counted from the lowest. */
    private static final class Column {
        /** The section's two table words without the flags, see {@link GridFormat#tableEntry}. */
        final long[] entries;
        /** Where the section's record is in the pool and how many words it has, for giving the room back. */
        final int[] places;
        final int[] recordWords;
        /** Which of the section's six outermost layers have blocks ({@link SectionEncoder#sides}). */
        final byte[] sides;
        /** One past the highest section that isn't all air. */
        int top;

        Column(int height) {
            entries = new long[height];
            places = new int[height];
            recordWords = new int[height];
            sides = new byte[height];
        }
    }

    /** Words on their way to a buffer. */
    private record Write(DeviceMemory.Buffer target, long wordOffset, int[] words) {
    }

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final ExecutorService workers;
    private final ThreadLocal<SectionEncoder> encoders = ThreadLocal.withInitial(SectionEncoder::new);
    private final Queue<Built> finished = new ConcurrentLinkedQueue<>();
    private final GridPool pool = new GridPool();
    private final LampClearance lampClearance = new LampClearance();
    private final List<DeviceMemory.Buffer> pages = new ArrayList<>();
    private final List<Write> writes = new ArrayList<>();
    private final DeviceMemory.Buffer header;
    private final DeviceMemory.Buffer movers;
    private final int[] headerWords = new int[GridFormat.HEADER_WORDS];
    private final int[] headerSent = new int[GridFormat.HEADER_WORDS];

    /** Every loaded chunk, by its column key. */
    private final Long2ObjectOpenHashMap<Column> columns = new Long2ObjectOpenHashMap<>();
    /** Columns whose words in the table are out of date. */
    private final LongOpenHashSet staleColumns = new LongOpenHashSet();
    private final TableWrites tableWrites = new TableWrites();
    private int sectionCount;
    private int recordCount;
    /** Columns with sections to build, oldest first, with a bit for each such section counted from the lowest. */
    private final Long2LongLinkedOpenHashMap dirtyColumns = new Long2LongLinkedOpenHashMap();
    /** Sections a block changed in. They go first. */
    private final LongArrayList urgent = new LongArrayList();
    private final LongOpenHashSet inFlight = new LongOpenHashSet();
    /** Sections that changed again while a worker had them. */
    private final LongOpenHashSet changedInFlight = new LongOpenHashSet();

    private @Nullable ClientLevel level;
    private long generation;
    private @Nullable BlockKinds kinds;
    private @Nullable CompletableFuture<BlockKinds> kindsInTheMaking;
    private boolean kindsOutdated = true;
    /** The most kinds there were at any time. No record names a higher one, however old it is. */
    private int mostKinds;
    private DeviceMemory.@Nullable Buffer kindBuffer;
    private DeviceMemory.@Nullable Buffer shapeBuffer;
    private DeviceMemory.@Nullable Buffer maskBuffer;
    private final SharedSpacesInGrid sharedSpaces = new SharedSpacesInGrid();
    private long kindsMadeAt;

    private List<MoverBoxes.Body> moverBoxes = List.of();
    private final MoversLately moversLately = new MoversLately();
    private final BodiesAtRest bodiesAtRest = new BodiesAtRest();
    private long movedGroups;
    private int moverLights;
    private float toLightX;
    private float toLightY = 1.0f;
    private float toLightZ;
    private boolean moversWereSent;

    private DeviceMemory.@Nullable Buffer table;
    private int tableBits;
    /** How many sections a column has in the table, which is as many as the level's columns have. */
    private int tableHeight;
    private int lowestSection;
    private int sectionsInHeight;
    /** Which column has each place of the table, as its chunk key, or {@link #NO_COLUMN}. */
    private long[] columnOwners = new long[0];
    /** How many sections that aren't all air there are at each height, to know how far up rays have to go. */
    private final int[] occupiedAtHeight = new int[MOST_SECTIONS_IN_HEIGHT];

    private BlockGrid(VulkanDevice device) {
        this.device = device;
        memory = new DeviceMemory(device, "grid rays");
        header = memory.deviceLocal((long) GridFormat.HEADER_WORDS * Integer.BYTES, BUFFER_USAGE);
        movers = memory.deviceLocal((long) MoverBoxes.MOST_WORDS * Integer.BYTES, BUFFER_USAGE);
        int threads = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 4));
        workers = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "Lightwork block grid");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
    }

    /** Before the game makes its graphics device. */
    public static void register() {
        FEATURES.register();
    }

    /** Whether this device can have a grid, which shaders are compiled by. Once the game has its device. */
    public static boolean isAvailable() {
        return FEATURES.isAvailable();
    }

    /** Null on a device that shaders can't follow addresses on; the log says why. */
    public static @Nullable BlockGrid create() {
        if (!FEATURES.isAvailable()) {
            LightworkClient.LOG.warn("Grid rays are not available, so nothing casts a shadow: {}", FEATURES.unavailableReason());
            return null;
        }
        return new BlockGrid(FEATURES.device());
    }

    /** Drops everything when the level changes. */
    public void setLevel(@Nullable ClientLevel newLevel) {
        if (newLevel == level) {
            return;
        }
        level = newLevel;
        generation++;
        columns.clear();
        staleColumns.clear();
        sectionCount = 0;
        recordCount = 0;
        if (newLevel != null) {
            lowestSection = newLevel.getMinSectionY();
            sectionsInHeight = Math.min(newLevel.getMaxSectionY() - lowestSection + 1, MOST_SECTIONS_IN_HEIGHT);
        }
        dirtyColumns.clear();
        urgent.clear();
        inFlight.clear();
        changedInFlight.clear();
        finished.clear();
        writes.removeIf(write -> pages.contains(write.target()) || write.target() == table);
        pool.clear();
        lampClearance.clear();
        sharedSpaces.clear();
        moversLately.clear();
        bodiesAtRest.clear();
        Arrays.fill(occupiedAtHeight, 0);
        releaseTable();
    }

    /**
     * Which ways from a lamp at a place in the world a mob is that can shade it ({@link MoverDirections}), once the
     * frame's {@link #update} has been. {@code drawnPastBoxes} is for a lamp whose rays go on to a mob's real shape
     * wherever they come near its box, which is drawn past it.
     */
    public MoverDirections.Seen moversSeenFrom(double x, double y, double z, boolean drawnPastBoxes) {
        if (!MOVER_DIRECTIONS) {
            return MoverDirections.EVERYWHERE;
        }
        if ((moverLights & GridFormat.MOVERS_SHADE_LAMPS) == 0) {
            return MoverDirections.NOTHING;
        }
        return moversLately.seenFrom(x, y, z, drawnPastBoxes ? MoverBoxes.AROUND : MOVER_EDGE);
    }

    /** A bit for each group of the mobs' boxes that has one in it that moved lately ({@link BodiesAtRest}). */
    public long movedGroups() {
        return movedGroups;
    }

    /** See {@link LampClearance#around}. 0 before the grid knows the blocks' shapes. */
    public int clearAroundLamp(int blockX, int blockY, int blockZ) {
        return kinds == null || level == null ? 0 : lampClearance.around(blockX, blockY, blockZ);
    }

    private void releaseTable() {
        if (table != null) {
            DeviceMemory.Buffer released = table;
            writes.removeIf(write -> write.target() == released);
            table.release();
            table = null;
        }
    }

    /** The models or textures changed: every block's kind is worked out again, and then every section. */
    public void invalidateKinds() {
        kindsOutdated = true;
    }

    public void chunkLoaded(ClientLevel chunkLevel, int chunkX, int chunkZ) {
        // after a change of dimension the first chunks arrive before the next frame has seen the new level
        setLevel(chunkLevel);
        long column = columnKey(chunkX, chunkZ);
        if (!columns.containsKey(column)) {
            columns.put(column, new Column(sectionsInHeight));
        }
        dirtyColumns.put(column, -1L);
        lampClearance.columnChanged(chunkX, chunkZ);
    }

    public void chunkUnloaded(ClientLevel chunkLevel, int chunkX, int chunkZ) {
        if (chunkLevel != level) {
            return;
        }
        long column = columnKey(chunkX, chunkZ);
        dirtyColumns.remove(column);
        dropColumn(column);
        columns.remove(column);
        for (int height = 0; height < sectionsInHeight && !sharedSpaces.isEmpty(); height++) {
            noteSharedSpaces(SectionPos.asLong(chunkX, lowestSection + height, chunkZ), false, List.of());
        }
    }

    public void markBlockDirty(int blockX, int blockY, int blockZ) {
        long key = SectionPos.asLong(SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockY), SectionPos.blockToSectionCoord(blockZ));
        markUrgent(key);
        if (!sharedSpaces.isEmpty()) {
            markSharedSpacesBeside(key, blockX, blockY, blockZ);
        }
        lampClearance.blockChanged(blockX, blockY, blockZ);
    }

    private void markUrgent(long sectionKey) {
        if (columns.containsKey(columnKey(SectionPos.x(sectionKey), SectionPos.z(sectionKey))) && !urgent.contains(sectionKey)) {
            urgent.add(sectionKey);
        }
    }

    /**
     * Joinery draws a shared space by what stands around it, such as a rail to a fence next to it. So a change at the edge of a
     * section has the one beyond that edge built again as well, if either has such spaces.
     */
    private void markSharedSpacesBeside(long sectionKey, int blockX, int blockY, int blockZ) {
        for (int stepY = -1; stepY <= 1; stepY++) {
            for (int stepZ = -1; stepZ <= 1; stepZ++) {
                for (int stepX = -1; stepX <= 1; stepX++) {
                    long beside = SectionPos.asLong(blockX + stepX >> 4, blockY + stepY >> 4, blockZ + stepZ >> 4);
                    if (beside != sectionKey && (sharedSpaces.has(sectionKey) || sharedSpaces.has(beside))) {
                        markUrgent(beside);
                    }
                }
            }
        }
    }

    /** Keeps what was built of a section's shared spaces, and has the sections built again that something reaches into. */
    private void noteSharedSpaces(long sectionKey, boolean hasSpaces, List<SpacesOfSection.Overhang> overhangs) {
        if (!hasSpaces && !sharedSpaces.has(sectionKey)) {
            return;
        }
        // before the blocks around a lamp are looked at again, which may have found the place empty
        lampClearance.sectionChanged(SectionPos.x(sectionKey), SectionPos.y(sectionKey), SectionPos.z(sectionKey));
        for (long changed : sharedSpaces.update(sectionKey, hasSpaces, overhangs)) {
            markUrgent(changed);
            lampClearance.sectionChanged(SectionPos.x(changed), SectionPos.y(changed), SectionPos.z(changed));
        }
    }

    public void markSectionDirty(int sectionX, int sectionY, int sectionZ) {
        long column = columnKey(sectionX, sectionZ);
        int height = sectionY - lowestSection;
        if (columns.containsKey(column) && height >= 0 && height < sectionsInHeight) {
            dirtyColumns.put(column, dirtyColumns.get(column) | 1L << height);
        }
        lampClearance.sectionChanged(sectionX, sectionY, sectionZ);
    }

    private static long columnKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    private static int columnX(long column) {
        return (int) (column >> 32);
    }

    private static int columnZ(long column) {
        return (int) column;
    }

    /**
     * The boxes of mobs and other things that move, for the next {@link #update}: relative to the corner of the block
     * the camera will be in then, nearest first. {@code toLight} is the unit vector towards the sun or moon.
     */
    public void setMovers(List<MoverBoxes.Body> boxes, boolean shadeSun, boolean shadeLamps, float toLightX, float toLightY, float toLightZ) {
        moverBoxes = boxes;
        moverLights = (shadeSun ? GridFormat.MOVERS_SHADE_SUN : 0) | (shadeLamps ? GridFormat.MOVERS_SHADE_LAMPS : 0);
        this.toLightX = toLightX;
        this.toLightY = toLightY;
        this.toLightZ = toLightZ;
    }

    /**
     * Once a frame, before the level is drawn, with no pass open. Returns what shaders find the grid by, or null
     * while there is none to go by.
     */
    public @Nullable Frame update(double cameraX, double cameraY, double cameraZ, int renderDistance) {
        pool.endFrame();
        ClientLevel current = level;
        if (current == null) {
            return null;
        }
        followKinds();
        if (kinds == null) {
            return null;
        }
        lampClearance.update(current, kinds, sharedSpaces::reachesInto);
        fitTable(renderDistance);
        WorkNames.run("finished sections", this::collectFinished);
        // before a section is started with these kinds: nothing of them may be on its way twice in one frame
        sendSharedKinds();
        WorkNames.run("changed sections", () -> startBuilds(current));
        writeStaleColumns();
        BlockPos corner = BlockPos.containing(cameraX, cameraY, cameraZ);
        bodiesAtRest.add(moverBoxes, corner.getX(), corner.getY(), corner.getZ());
        MoverBoxes.Packed packed = writeMovers();
        movedGroups = packed.moved();
        writeHeader();
        WorkNames.run("upload", this::send);
        rememberMovers(corner);
        return frame(corner, packed);
    }

    /** For the lamps to ask about ({@link #moversSeenFrom}), which nobody does where no lamp casts a shadow or no mob one from lamps. */
    private void rememberMovers(BlockPos corner) {
        if (GridRays.wantedByLamps() && (moverLights & GridFormat.MOVERS_SHADE_LAMPS) != 0) {
            moversLately.add(moverBoxes.stream().map(MoverBoxes.Body::around).toList(), corner.getX(), corner.getY(), corner.getZ());
        } else {
            moversLately.clear();
        }
    }

    /** Whether every chunk near the camera that has come is in the grid as it is now. Also if the blocks' shapes can't be read, as then none ever will be. */
    public boolean isReadyAround(double cameraX, double cameraZ) {
        if (kinds == null || kindsOutdated || kindsInTheMaking != null) {
            return kinds == null && !kindsOutdated && kindsInTheMaking == null;
        }
        int middleX = SectionPos.blockToSectionCoord(cameraX);
        int middleZ = SectionPos.blockToSectionCoord(cameraZ);
        for (int chunkX = middleX - READY_CHUNKS; chunkX <= middleX + READY_CHUNKS; chunkX++) {
            for (int chunkZ = middleZ - READY_CHUNKS; chunkZ <= middleZ + READY_CHUNKS; chunkZ++) {
                if (!isColumnReady(chunkX, chunkZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isColumnReady(int chunkX, int chunkZ) {
        long column = columnKey(chunkX, chunkZ);
        if (dirtyColumns.containsKey(column) || staleColumns.contains(column)) {
            return false;
        }
        if (columns.containsKey(column)) {
            for (int height = 0; height < sectionsInHeight; height++) {
                if (inFlight.contains(SectionPos.asLong(chunkX, lowestSection + height, chunkZ))) {
                    return false;
                }
            }
        }
        return true;
    }

    private void followKinds() {
        SharedKinds shared = kinds == null ? null : kinds.shared();
        if (shared != null && shared.isFull() && System.nanoTime() - kindsMadeAt > FULL_KINDS_LAST_NANOS) {
            invalidateKinds();
        }
        if (kindsOutdated && kindsInTheMaking == null) {
            kindsOutdated = false;
            kindsInTheMaking = CompletableFuture.supplyAsync(BlockKinds::build, workers);
        }
        if (kindsInTheMaking == null || !kindsInTheMaking.isDone()) {
            return;
        }
        CompletableFuture<BlockKinds> made = kindsInTheMaking;
        kindsInTheMaking = null;
        try {
            kinds = made.join();
        } catch (RuntimeException error) {
            LightworkClient.LOG.error("Grid rays: couldn't read the blocks' shapes", error);
            return;
        }
        release(kindBuffer);
        release(shapeBuffer);
        release(maskBuffer);
        kindsMadeAt = System.nanoTime();
        sharedSpaces.clear();
        mostKinds = Math.max(mostKinds, kinds.kindCount());
        kindBuffer = filled(KindTables.padded(kinds.kindWords(), mostKinds));
        shapeBuffer = filled(kinds.shapeWords());
        maskBuffer = filled(kinds.maskWords());
        LightworkClient.LOG.info("Grid rays: {} kinds of blocks that aren't plain cubes, {} KiB of shapes and holes",
            kinds.kindCount(), (kinds.shapeWords().length + kinds.maskWords().length) * Integer.BYTES >> 10);
        lampClearance.clear();
        // every record names kinds by their old numbers
        generation++;
        inFlight.clear();
        changedInFlight.clear();
        for (long column : columns.keySet()) {
            dirtyColumns.put(column, -1L);
        }
    }

    /** What the workers found of shared block spaces that has no kind on the graphics card yet. It goes behind the kinds of all blocks. */
    private void sendSharedKinds() {
        SharedKinds shared = kinds.shared();
        KindTables.Added added = shared == null ? null : shared.takeNew();
        if (added == null) {
            return;
        }
        mostKinds = Math.max(mostKinds, added.kindsEnd() / GridFormat.KIND_WORDS);
        if (fits(kindBuffer, added.kindsEnd()) && fits(shapeBuffer, added.shapesEnd()) && fits(maskBuffer, added.masksEnd())) {
            addWords(kindBuffer, added.kindsAt(), added.kinds());
            addWords(shapeBuffer, added.shapesAt(), added.shapes());
            addWords(maskBuffer, added.masksAt(), added.masks());
            return;
        }
        KindTables.Added all = shared.all();
        mostKinds = Math.max(mostKinds, all.kindsEnd() / GridFormat.KIND_WORDS);
        kindBuffer = refilled(kindBuffer, kinds.kindWords(), all.kinds(), mostKinds * GridFormat.KIND_WORDS);
        shapeBuffer = refilled(shapeBuffer, kinds.shapeWords(), all.shapes(), 0);
        maskBuffer = refilled(maskBuffer, kinds.maskWords(), all.masks(), 0);
    }

    private static boolean fits(DeviceMemory.Buffer buffer, int words) {
        return (long) words * Integer.BYTES <= buffer.size;
    }

    private void addWords(DeviceMemory.Buffer buffer, int at, int[] words) {
        if (words.length > 0) {
            writes.add(new Write(buffer, at, words));
        }
    }

    /** A new buffer in place of one that got too small, with room for as much again of what is added. */
    private DeviceMemory.Buffer refilled(DeviceMemory.Buffer before, int[] words, int[] added, int least) {
        writes.removeIf(write -> write.target() == before);
        before.release();
        int[] all = Arrays.copyOf(words, Math.max(words.length + added.length * 2 + SPARE_WORDS, least));
        System.arraycopy(added, 0, all, words.length, added.length);
        return filled(all);
    }

    private static void release(DeviceMemory.@Nullable Buffer buffer) {
        if (buffer != null) {
            buffer.release();
        }
    }

    private DeviceMemory.Buffer filled(int[] words) {
        // there are no buffers of no size, and without any shapes that would be the list of them
        int[] content = words.length > 0 ? words : new int[1];
        DeviceMemory.Buffer buffer = memory.deviceLocal((long) content.length * Integer.BYTES, BUFFER_USAGE);
        writes.add(new Write(buffer, 0L, content));
        return buffer;
    }

    /** Makes the table again when the render distance or the world's height asks for another size, from the records there are. */
    private void fitTable(int renderDistance) {
        int bits = 32 - Integer.numberOfLeadingZeros(2 * (renderDistance + 2));
        if (table != null && bits == tableBits && sectionsInHeight == tableHeight) {
            return;
        }
        releaseTable();
        tableBits = bits;
        tableHeight = sectionsInHeight;
        columnOwners = new long[1 << 2 * bits];
        Arrays.fill(columnOwners, NO_COLUMN);
        LongArrayList homeless = new LongArrayList();
        for (long column : columns.keySet()) {
            int place = columnPlace(columnX(column), columnZ(column));
            if (columnOwners[place] == NO_COLUMN) {
                columnOwners[place] = column;
            } else {
                homeless.add(column);
            }
        }
        int words = GridFormat.TABLE_WORDS * tableHeight << 2 * bits;
        table = memory.deviceLocal((long) words * Integer.BYTES, BUFFER_USAGE);
        tableWrites.start(columnOwners.length, GridFormat.TABLE_WORDS * tableHeight);
        staleColumns.addAll(columns.keySet());
        // a smaller table has no room for columns this far apart; they leave soon in any case
        for (long column : homeless) {
            dropColumn(column);
        }
    }

    private int columnPlace(int chunkX, int chunkZ) {
        int mask = (1 << tableBits) - 1;
        return chunkX & mask | (chunkZ & mask) << tableBits;
    }

    private boolean isInTable(long column) {
        return table != null && columnOwners[columnPlace(columnX(column), columnZ(column))] == column;
    }

    /** Lets go of everything a column has in the grid, and of its place in the table. The chunk may stay loaded. */
    private void dropColumn(long column) {
        Column dropped = columns.get(column);
        if (dropped == null) {
            return;
        }
        for (int height = 0; height < dropped.entries.length; height++) {
            store(column, dropped, height, SectionEncoder.ALL_EMPTY, 0);
        }
        if (isInTable(column)) {
            int place = columnPlace(columnX(column), columnZ(column));
            tableWrites.empty(place);
            columnOwners[place] = NO_COLUMN;
        }
        staleColumns.remove(column);
    }

    private void collectFinished() {
        int words = 0;
        Built built;
        while (words < MOST_WORDS_PER_FRAME && (built = finished.poll()) != null) {
            if (built.generation() != generation) {
                continue;
            }
            inFlight.remove(built.sectionKey());
            if (changedInFlight.remove(built.sectionKey())) {
                // built from blocks that have changed since
                urgent.add(built.sectionKey());
            }
            long column = columnKey(SectionPos.x(built.sectionKey()), SectionPos.z(built.sectionKey()));
            Column owner = columns.get(column);
            int height = SectionPos.y(built.sectionKey()) - lowestSection;
            if (owner != null && height >= 0 && height < owner.entries.length) {
                claimColumn(column);
                store(column, owner, height, built.record(), built.sides());
                noteSharedSpaces(built.sectionKey(), built.hasSharedSpaces(), built.overhangs());
                words += built.record().length;
            }
        }
    }

    /** Two columns a table's width apart can't both be in it. The one that arrives later is nearer to the camera. */
    private void claimColumn(long column) {
        int place = columnPlace(columnX(column), columnZ(column));
        long owner = columnOwners[place];
        if (owner == column) {
            return;
        }
        if (owner != NO_COLUMN) {
            dropColumn(owner);
        }
        columnOwners[place] = column;
        staleColumns.add(column);
    }

    /** Puts a section's new record in place of its old one. The table follows in {@link #writeStaleColumns}. */
    private void store(long column, Column owner, int height, int[] record, int sides) {
        long before = owner.entries[height];
        long entry;
        int place = -1;
        if (record == SectionEncoder.ALL_EMPTY) {
            entry = GridFormat.EMPTY;
        } else if (record == SectionEncoder.ALL_SOLID) {
            entry = GridFormat.SOLID;
        } else {
            place = pool.allocate(record.length);
            while (place >= 0 && pages.size() < pool.pages()) {
                pages.add(memory.deviceLocal((long) GridFormat.PAGE_WORDS * Integer.BYTES, BUFFER_USAGE));
            }
            DeviceMemory.Buffer page = place < 0 ? null : pages.get(GridPool.pageOf(place));
            if (page == null || !GridFormat.fitsInTable(page.address)) {
                // no room left, or an address the table has no bits for: the section casts nothing
                if (place >= 0) {
                    pool.free(place, record.length);
                }
                entry = GridFormat.EMPTY;
                sides = 0;
                place = -1;
            } else {
                entry = GridFormat.tableEntry(page.address + (long) GridPool.offsetOf(place) * Integer.BYTES, record.length > GridFormat.WORDS_WITHOUT_SPECIALS);
                writes.add(new Write(page, GridPool.offsetOf(place), record));
            }
        }
        if (entry == before && sides == owner.sides[height]) {
            return;
        }
        if (GridFormat.hasRecord(before)) {
            pool.free(owner.places[height], owner.recordWords[height]);
            recordCount--;
        }
        if (GridFormat.hasRecord(entry)) {
            owner.places[height] = place;
            owner.recordWords[height] = record.length;
            recordCount++;
        }
        boolean wasEmpty = before == GridFormat.EMPTY;
        boolean isEmpty = entry == GridFormat.EMPTY;
        boolean looksTheSameFromBeside = wasEmpty == isEmpty && sides == owner.sides[height];
        owner.entries[height] = entry;
        owner.sides[height] = (byte) sides;
        staleColumns.add(column);
        if (looksTheSameFromBeside) {
            return;
        }
        if (wasEmpty != isEmpty) {
            sectionCount += isEmpty ? -1 : 1;
            occupiedAtHeight[height] += isEmpty ? -1 : 1;
            owner.top = 0;
            for (int at = owner.entries.length; at > 0 && owner.top == 0; at--) {
                owner.top = owner.entries[at - 1] == GridFormat.EMPTY ? 0 : at;
            }
        }
        // the columns beside it say in their own words what it has at its edges and how high it goes
        for (long beside : besides(column)) {
            if (columns.containsKey(beside)) {
                staleColumns.add(beside);
            }
        }
    }

    private static long[] besides(long column) {
        int x = columnX(column);
        int z = columnZ(column);
        return new long[] {columnKey(x - 1, z), columnKey(x + 1, z), columnKey(x, z - 1), columnKey(x, z + 1)};
    }

    /** The words of every column that changed, or that a column beside it changed for, and nothing for those that left. */
    private void writeStaleColumns() {
        for (long column : staleColumns) {
            Column owner = columns.get(column);
            if (owner != null && isInTable(column)) {
                tableWrites.fill(columnPlace(columnX(column), columnZ(column)), tableWords(column, owner));
            }
        }
        staleColumns.clear();
        for (TableWrites.Piece piece : tableWrites.take()) {
            writes.add(new Write(table, piece.firstWord(), piece.words()));
        }
    }

    /**
     * A column's sections as the table has them: where each one's record is, which of the sections around it have
     * blocks at the edge they share ({@link GridFormat#FLAGS_SHIFT}), and from where up there is nothing but sky.
     */
    private int[] tableWords(long column, Column owner) {
        long[] keys = besides(column);
        // in the order of GridFormat.side: towards less x, more x, less z, more z
        Column[] beside = {columns.get(keys[0]), columns.get(keys[1]), columns.get(keys[2]), columns.get(keys[3])};
        int open = owner.top;
        for (Column other : beside) {
            open = Math.max(open, other == null ? 0 : other.top);
        }
        int height = Math.min(tableHeight, owner.entries.length);
        int[] words = new int[tableHeight * GridFormat.TABLE_WORDS];
        for (int at = 0; at < height; at++) {
            int flags = at >= open ? GridFormat.OPEN_ABOVE : 0;
            flags |= hasBlocksAt(beside[0], at, GridFormat.side(0, true)) ? 1 << GridFormat.side(0, false) : 0;
            flags |= hasBlocksAt(beside[1], at, GridFormat.side(0, false)) ? 1 << GridFormat.side(0, true) : 0;
            flags |= hasBlocksAt(owner, at - 1, GridFormat.side(1, true)) ? 1 << GridFormat.side(1, false) : 0;
            flags |= hasBlocksAt(owner, at + 1, GridFormat.side(1, false)) ? 1 << GridFormat.side(1, true) : 0;
            flags |= hasBlocksAt(beside[2], at, GridFormat.side(2, true)) ? 1 << GridFormat.side(2, false) : 0;
            flags |= hasBlocksAt(beside[3], at, GridFormat.side(2, false)) ? 1 << GridFormat.side(2, true) : 0;
            words[at * GridFormat.TABLE_WORDS] = (int) owner.entries[at];
            words[at * GridFormat.TABLE_WORDS + 1] = (int) (owner.entries[at] >>> 32) | flags << GridFormat.FLAGS_SHIFT;
        }
        return words;
    }

    private static boolean hasBlocksAt(@Nullable Column column, int height, int side) {
        return column != null && height >= 0 && height < column.sides.length && (column.sides[height] >> side & 1) != 0;
    }

    private void startBuilds(ClientLevel current) {
        BlockKinds builtWith = kinds;
        boolean isLoading = Minecraft.getInstance().gui.screen() instanceof LevelLoadingScreen;
        long deadline = System.nanoTime() + LOADING_START_BUDGET_NANOS;
        int started = 0;
        while (!urgent.isEmpty() && inFlight.size() < MOST_IN_FLIGHT) {
            start(current, urgent.removeLong(urgent.size() - 1), builtWith);
        }
        if (dirtyColumns.isEmpty()) {
            return;
        }
        try (ArrivalBudget.Part part = ArrivalBudget.shared().begin(Math.min(dirtyColumns.size(), MOST_COLUMNS_PER_FRAME), ArrivalBudget.shared().frame())) {
            while (!dirtyColumns.isEmpty() && inFlight.size() < MOST_IN_FLIGHT && started < MOST_STARTS_PER_FRAME
                && (isLoading ? System.nanoTime() < deadline : part.hasRoom())) {
                long column = dirtyColumns.firstLongKey();
                long sections = dirtyColumns.removeFirstLong();
                for (int height = 0; height < sectionsInHeight; height++) {
                    if ((sections >>> height & 1L) != 0L) {
                        start(current, SectionPos.asLong(columnX(column), lowestSection + height, columnZ(column)), builtWith);
                        started++;
                    }
                }
            }
        }
    }

    private void start(ClientLevel current, long sectionKey, BlockKinds builtWith) {
        if (inFlight.contains(sectionKey)) {
            changedInFlight.add(sectionKey);
            return;
        }
        PalettedContainer<BlockState> states = copySection(current, sectionKey);
        List<SpacesOfSection.Overhang> reachingIn = sharedSpaces.isEmpty() ? List.of() : sharedSpaces.into(sectionKey);
        if (states == null && reachingIn.isEmpty() && !canGrowInto(current, sectionKey)) {
            long column = columnKey(SectionPos.x(sectionKey), SectionPos.z(sectionKey));
            Column owner = columns.get(column);
            int height = SectionPos.y(sectionKey) - lowestSection;
            if (owner != null && height >= 0 && height < owner.entries.length) {
                store(column, owner, height, SectionEncoder.ALL_EMPTY, 0);
                noteSharedSpaces(sectionKey, false, List.of());
            }
            return;
        }
        inFlight.add(sectionKey);
        FrameWork.count(FrameWork.Kind.GRID_SECTIONS_COPIED, 1);
        long startedIn = generation;
        workers.execute(() -> finished.add(encode(states, current, sectionKey, builtWith, reachingIn, startedIn)));
    }

    private static @Nullable PalettedContainer<BlockState> copySection(ClientLevel level, long sectionKey) {
        int sectionY = SectionPos.y(sectionKey);
        if (sectionY < level.getMinSectionY() || sectionY > level.getMaxSectionY()) {
            return null;
        }
        LevelChunk chunk = level.getChunkSource().getChunk(SectionPos.x(sectionKey), SectionPos.z(sectionKey), ChunkStatus.FULL, false);
        if (chunk == null) {
            return null;
        }
        LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));
        return section.hasOnlyAir() ? null : section.getStates().copy();
    }

    /** Whether a section without a block can have something in it that lies on the ground of the one below. */
    private static boolean canGrowInto(ClientLevel level, long sectionKey) {
        if (!RenderSettingsAccess.current().shapes().extras().isAnyOn()) {
            return false;
        }
        LevelChunk chunk = level.getChunkSource().getChunk(SectionPos.x(sectionKey), SectionPos.z(sectionKey), ChunkStatus.FULL, false);
        int below = SectionPos.y(sectionKey) - 1;
        return chunk != null && below >= level.getMinSectionY() && below < level.getMaxSectionY()
            && !chunk.getSection(level.getSectionIndexFromSectionY(below)).hasOnlyAir();
    }

    /**
     * What is drawn in the air of the section but belongs to no block there (3D Details). It can grow out of a block of the
     * sections around, so those right outside are asked as well.
     */
    private static void putGrowths(ClientLevel level, BlockKinds kinds, SectionEncoder encoder, BlockPos origin) {
        RenderSettings.Extras extras = RenderSettingsAccess.current().shapes().extras();
        if (!extras.isAnyOn()) {
            return;
        }
        GrowthWorld world = new GrowthWorld(level);
        for (int y = -1; y <= 16; y++) {
            for (int z = -1; z <= 16; z++) {
                for (int x = -1; x <= 16; x++) {
                    for (GrowthRules.Placed placed : GrowthRules.growths(world, origin.getX() + x, origin.getY() + y, origin.getZ() + z, extras, true)) {
                        int placeX = x + placed.side().getStepX();
                        int placeY = y + placed.side().getStepY();
                        int placeZ = z + placed.side().getStepZ();
                        int code = kinds.codeOf(placed);
                        if (code >= GridFormat.FIRST_KIND_CODE && ((placeX | placeY | placeZ) & ~15) == 0) {
                            encoder.putSpecial(placeX, placeY, placeZ, GridFormat.specialEntry(code - GridFormat.FIRST_KIND_CODE, 0.0F, 0.0F, 0.0F));
                        }
                    }
                }
            }
        }
    }

    private Built encode(@Nullable PalettedContainer<BlockState> states, ClientLevel level, long sectionKey, BlockKinds builtWith,
                         List<SpacesOfSection.Overhang> reachingIn, long startedIn) {
        try {
            SectionEncoder encoder = encoders.get();
            encoder.start();
            BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
            int originX = SectionPos.sectionToBlockCoord(SectionPos.x(sectionKey));
            int originY = SectionPos.sectionToBlockCoord(SectionPos.y(sectionKey));
            int originZ = SectionPos.sectionToBlockCoord(SectionPos.z(sectionKey));
            SharedKinds shared = builtWith.shared();
            SpacesOfSection spaces = shared == null ? null : new SpacesOfSection(shared.around(originX, originY, originZ), sectionKey, reachingIn);
            // most blocks are the same as the one before them, so what its kind is need not be looked up again
            BlockState last = null;
            int lastCode = GridFormat.CODE_NOTHING;
            for (int y = 0; y < 16 && states != null; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = states.get(x, y, z);
                        if (state != last) {
                            last = state;
                            lastCode = state.isAir() ? GridFormat.CODE_NOTHING : builtWith.codeOf(state);
                        }
                        int code = lastCode;
                        if (code == GridFormat.CODE_SOLID) {
                            encoder.putSolid(x, y, z);
                            continue;
                        }
                        if (shared != null && !state.isAir()) {
                            SharedKinds.Space space = shared.at(level, position.set(originX + x, originY + y, originZ + z), state);
                            if (space != null) {
                                spaces.add(GridFormat.blockIndex(x, y, z), space);
                                continue;
                            }
                        }
                        if (code != GridFormat.CODE_NOTHING) {
                            // grass and flowers are drawn moved by an amount that goes by where they stand
                            Vec3 shift = state.hasOffsetFunction() ? state.getOffset(position.set(originX + x, originY + y, originZ + z)) : Vec3.ZERO;
                            int entry = GridFormat.specialEntry(code - GridFormat.FIRST_KIND_CODE, (float) shift.x, (float) shift.y, (float) shift.z);
                            encoder.putSpecial(x, y, z, entry, builtWith.sortOf(state));
                        }
                    }
                }
            }
            putGrowths(level, builtWith, encoder, new BlockPos(originX, originY, originZ));
            if (spaces == null) {
                return new Built(sectionKey, encoder.finish(), encoder.sides(), false, List.of(), startedIn);
            }
            spaces.put(block -> states == null ? Blocks.AIR.defaultBlockState() : states.get(block & 15, block >> 8, block >> 4 & 15),
                (block, code, sort) -> encoder.putSpecial(block & 15, block >> 8, block >> 4 & 15, GridFormat.specialEntry(code - GridFormat.FIRST_KIND_CODE, 0.0f, 0.0f, 0.0f), sort));
            return new Built(sectionKey, encoder.finish(), encoder.sides(), !spaces.isEmpty(), spaces.overhangs(), startedIn);
        } catch (RuntimeException error) {
            LightworkClient.LOG.warn("Grid rays: couldn't read section {}", SectionPos.of(sectionKey), error);
            return new Built(sectionKey, SectionEncoder.ALL_EMPTY, 0, false, List.of(), startedIn);
        }
    }

    /** They move with every frame, and so does the block they are relative to. */
    private MoverBoxes.Packed writeMovers() {
        MoverBoxes.Packed packed = MoverBoxes.packBodies(moverBoxes, bodiesAtRest::hasMoved, (moverLights & GridFormat.MOVERS_SHADE_SUN) != 0,
            (moverLights & GridFormat.MOVERS_SHADE_LAMPS) != 0, toLightX, toLightY, toLightZ);
        if (packed.groups() > 0) {
            writes.add(new Write(movers, 0L, packed.words()));
        }
        return packed;
    }

    private void writeHeader() {
        putAddress(GridFormat.HEADER_MOVERS, movers);
        putAddress(GridFormat.HEADER_KINDS, kindBuffer);
        putAddress(GridFormat.HEADER_SHAPES, shapeBuffer);
        putAddress(GridFormat.HEADER_MASKS, maskBuffer);
        if (!Arrays.equals(headerWords, headerSent)) {
            System.arraycopy(headerWords, 0, headerSent, 0, headerWords.length);
            writes.add(new Write(header, 0L, headerWords.clone()));
        }
    }

    private Frame frame(BlockPos camera, MoverBoxes.Packed packed) {
        int reach = (1 << tableBits - 1) - 1;
        int chunkX = SectionPos.blockToSectionCoord(camera.getX());
        int chunkZ = SectionPos.blockToSectionCoord(camera.getZ());
        int top = 0;
        for (int height = 0; height < sectionsInHeight; height++) {
            if (occupiedAtHeight[height] > 0) {
                top = height + 1;
            }
        }
        int[] low = {chunkX - reach << 4, lowestSection << 4, chunkZ - reach << 4};
        int[] high = {chunkX + reach + 1 << 4, lowestSection + top << 4, chunkZ + reach + 1 << 4};
        return new Frame(header.address, table.address, low, high, tableBits, tableHeight, lowestSection,
            packed.groups(), moverLights, packed.across(), packed.along());
    }

    private void putAddress(int at, DeviceMemory.Buffer buffer) {
        headerWords[at] = (int) buffer.address;
        headerWords[at + 1] = (int) (buffer.address >>> 32);
    }

    /**
     * Everything gathered in this frame goes over in one buffer and one set of copies. No two of them may have a word of
     * the grid in common: nothing but a barrier says which of two copies is done first.
     */
    private void send() {
        if (writes.isEmpty()) {
            return;
        }
        long words = 0L;
        for (Write write : writes) {
            words += write.words().length;
        }
        FrameWork.count(FrameWork.Kind.GRID_WORDS_SENT, words);
        DeviceMemory.Buffer staging = memory.upload(words * Integer.BYTES, VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT | DeviceMemory.ADDRESSABLE);
        IntBuffer mapped = MemoryUtil.memIntBuffer(staging.mapped, (int) words);
        var encoder = device.createCommandEncoder();
        VkCommandBuffer commands = encoder.allocateAndBeginTransientCommandBuffer();
        long shaders = Barriers.STAGE_VERTEX | Barriers.STAGE_FRAGMENT;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Barriers.barrier(commands, stack, shaders, VK10.VK_ACCESS_SHADER_READ_BIT, Barriers.STAGE_COPY, VK10.VK_ACCESS_TRANSFER_WRITE_BIT);
            VkBufferCopy.Buffer region = VkBufferCopy.calloc(1, stack);
            long sourceOffset = 0L;
            for (Write write : writes) {
                mapped.put(write.words());
                long bytes = (long) write.words().length * Integer.BYTES;
                region.srcOffset(sourceOffset).dstOffset(write.wordOffset() * Integer.BYTES).size(bytes);
                VK10.vkCmdCopyBuffer(commands, staging.handle, write.target().handle, region);
                sourceOffset += bytes;
            }
            Barriers.barrier(commands, stack, Barriers.STAGE_COPY, VK10.VK_ACCESS_TRANSFER_WRITE_BIT, shaders, VK10.VK_ACCESS_SHADER_READ_BIT);
        }
        DeviceMemory.check(VK12.vkEndCommandBuffer(commands), "end the commands for the block grid");
        GpuSections.push("block grid");
        encoder.execute(commands);
        GpuSections.pop();
        staging.release();
        writes.clear();
    }

    /** What the F3 screen and the tests show. */
    public record Stats(int sections, int records, long recordBytes, long reservedBytes, int waiting, int kinds, int reachInBlocks) {
    }

    public Stats stats() {
        int waiting = inFlight.size() + urgent.size();
        for (long sections : dirtyColumns.values()) {
            waiting += Long.bitCount(sections & (sectionsInHeight >= 64 ? -1L : (1L << sectionsInHeight) - 1L));
        }
        return new Stats(sectionCount, recordCount, pool.bytesInUse(), memory.liveBytes(), waiting, kinds == null ? 0 : kinds.kindCount(),
            tableBits == 0 ? 0 : (1 << tableBits - 1) - 1 << 4);
    }

    /** Only once the graphics card has finished every frame that read the grid. */
    @Override
    public void close() {
        workers.shutdownNow();
        memory.close();
    }
}
