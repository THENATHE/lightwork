package com.thenathe.lightwork.farterrain.land;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.api.BackgroundPriority;
import com.thenathe.lightwork.api.CameraView;
import com.thenathe.lightwork.api.FramePacing;
import com.thenathe.lightwork.api.LightworkApi;
import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.api.NearTerrain;
import com.thenathe.lightwork.api.WorldIdentity;
import com.thenathe.lightwork.farterrain.seed.PredictionInputs;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntPredicate;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * Far terrain for one world and dimension while it is open: its store and the threads that fill it
 * (FarLandStorage) and mesh it, the meshes on the GPU, the seam with the near terrain and each
 * frame's draws. Made when far terrain is on and a level is open; closed (written to disk, threads
 * stopped, video memory freed) when either goes. Its methods run on the client thread.
 */
final class FarLandSession implements AutoCloseable {
    /** A chunk is copied this long after it arrived, so its light has come in too. */
    private static final long LOAD_SETTLE_MILLIS = 1500L;
    /** And this long after its last block change, so a building player's work is copied once. */
    private static final long CHANGE_SETTLE_MILLIS = 3000L;
    /**
     * A chunk loaded this long has surely had its beacons checked by the game (every 80 ticks, on
     * the client's clock), so one unlit there is unlit (FarBeacons). Generous: 6 s put out lit
     * beacons on a busy machine (far-ideas-130), and a beam left on a while is the smaller fault.
     */
    private static final long BEACON_SETTLE_MILLIS = 30_000L;
    private static final int COPIES_PER_TICK = 48;
    /**
     * No new copy of a loaded chunk is made while this many wait for the store (fast flight, a slow
     * disk): each holds a chunk's blocks and light, 50 to 150 KB. They stay due and are copied once
     * the store catches up; a chunk unloading is copied whatever the queue.
     */
    static final int MAX_WAITING_COPIES = 256;
    private static final int MESH_REQUESTS_PER_FRAME = 24;
    private static final long UPLOAD_BYTES_PER_FRAME = 8L << 20;
    /** With frame pacing: the graphics card copies these within the frame too, and no clock here sees that. */
    private static final long PACED_UPLOAD_BYTES = 2L << 20;
    /** Of a nearly empty page, moved to the others at most this much a second (giveMemoryBack). */
    private static final long MOVED_BYTES_AT_ONCE = 4L << 20;
    /** A mesh nobody wanted for this long gives its video memory back. */
    private static final long UNWANTED_MILLIS = 15_000L;
    /** A gap between frames this long is a pause in drawing, which doesn't age the meshes (holdMeshesOverPause). */
    private static final long PAUSE_HELD_MILLIS = 1000L;
    /**
     * A tile that is drawn waits this long after its last change before it is meshed again, so land
     * filling in chunk by chunk is meshed once rather than once per chunk.
     */
    static final long REMESH_SETTLE_MILLIS = 1500L;
    /**
     * A tile the near terrain covers whole waits this long after a change instead: chunks keep
     * arriving under it while the player stands there, and it is only drawn once they leave.
     */
    static final long COVERED_SETTLE_MILLIS = 5000L;
    /** Lights are drawn while daylight (FrameAccess.daylight) is under this. */
    private static final float LIGHTS_DAYLIGHT = 0.98f;
    /**
     * When a tile takes over its ground from its parent or its children (or from nothing), it
     * dithers in over this long while what it replaces dithers out, so a level swap doesn't pop.
     */
    private static final long SWAP_FADE_MILLIS = 250L;
    /** How many sections down under water the seam looks for the bed the near terrain must have drawn. */
    private static final int BED_SECTIONS = 4;
    /** The camera moving this far chooses the tiles again; a tile splits from 128 blocks off at the least, so a few blocks early or late never shows. */
    private static final double RECHOOSE_BLOCKS = 8.0;
    /**
     * With nothing wanted, settling or fading, the tiles are chosen again this often at the least (a
     * still camera): under the two seconds after which a full video memory may let a mesh go
     * (allocate), so a chosen tile's mesh is never one of those.
     */
    private static final long IDLE_RECHOOSE_MILLIS = 1000L;
    /** New meshes choose the tiles again at most this often, not every frame while land fills in... */
    private static final long DIRTY_RECHOOSE_MILLIS = 100L;
    /** ...nor more often than 40 times as long as a choice takes (about 2.5 % of the time on it)... */
    private static final double DIRTY_RECHOOSE_PER_MILLI = 40.0;
    /** ...but at least twice a second. */
    private static final long DIRTY_RECHOOSE_MAX_MILLIS = 500L;
    /** While nobody waits for land and there is no hole in it, tiles are chosen no more often than this, whatever arrives and however fast the camera is. */
    private static final long CALM_RECHOOSE_MILLIS = 500L;
    /** With more meshes than this still to be sent to the workers, the player waits for land: a place's own, not what refining or a walk adds. */
    private static final int MANY_MESHES = 128;
    /** Chunks past the render distance the seam mask clears each frame, as far as the camera may move in one. */
    private static final int SEAM_RING = 3;
    private static final int FADE_IN = 1;
    private static final int FADE_OUT = 2;

    /** {@code appearanceIds} are worked out with the mesh, as going through all its quads takes the render thread too long. */
    private record MeshResult(long key, long revision, int generation, @Nullable FarMesh mesh, int minY, int chunksKnown, @Nullable FacingCuts cuts,
                              int @Nullable [] appearanceIds) {
        static MeshResult none(long key, int generation) {
            return new MeshResult(key, 0, generation, null, 0, 0, null, null);
        }
    }

    /** A mesh wanted in the last walk, and how soon (lowest first). */
    private record Wanted(long key, double priority) {
    }

    /** A tile the walk wants meshed, as it found it: {@code next} for a stand-in's child, {@code lacksChunks} for one whose mesh leaves out a chunk seen since. */
    private record ToMesh(long key, double distance, int lowestY, int highestY, boolean next, boolean lacksChunks) {
    }

    private final WorldIdentity world;
    private final FarStore store;
    /** Visited land with seed generation's predictions where nothing was visited (LandView). */
    private final LandView land;
    private @Nullable PredictedLand predicted;
    /** Closes and deletes predictions one after another; a prediction opens once it is done with the last. */
    private final StoreCloser closer = new StoreCloser();
    /** How long closing the session waits for the workers and for {@link #closer}. */
    private static final long CLOSE_WAIT_SECONDS = 20L;
    private final BlockPalette palette;
    private final FarAppearances appearances = new FarAppearances();
    private final AnimatedFarSprites animatedSprites = new AnimatedFarSprites();
    private boolean spritesMarkedThisFrame;
    private final BlockLooks looks;
    private final FarLandStorage storage;
    /** The single-player world's saved chunks being read into far land, null when not. */
    private volatile @Nullable SavedLand savedLand;
    private boolean savedLandStarted;
    /** Holds the threads below while far terrain is switched off ({@link #pause}). */
    private final WorkPause workPause = new WorkPause();
    private long pausedAt;
    private final Thread storageThread;
    private final ThreadPoolExecutor meshPool;
    /** The most threads {@link #meshPool} may have; it has fewer while nobody waits for land (workersNow). */
    private final int meshThreads;
    private final boolean skyLight;
    /** No far light from below this height: the sea level where there is sky light (DECISIONS, seedgen-speed-115). */
    private final int lightFloorY;
    /** Grass on all sides, as the meshes being made now draw it; a change meshes everything again. */
    private volatile boolean grassSides;
    private final int minY;
    private final int worldHeight;
    private final ConcurrentLinkedQueue<MeshResult> results = new ConcurrentLinkedQueue<>();
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
    private final Map<Long, Long> copyDue = new HashMap<>();
    /** When each loaded chunk arrived, for its beacons (BEACON_SETTLE_MILLIS). */
    private final Map<Long, Long> loadedAt = new HashMap<>();
    /** Ticks no copy was made because the store's queue was full (MAX_WAITING_COPIES). */
    private long copiesHeldTicks;
    private final FramePace pace = new FramePace();
    /** What the levels of the land go by, and what is predicted: the camera, or a little off it. */
    private final BuildCentre centre = new BuildCentre();
    /** Hold back while moving fast, as of this frame. */
    private boolean holdsBack;
    /** What each part of this work takes of the render thread, for QA. */
    private final FrameWork frameWork = new FrameWork();
    private long uploadedBytes;
    /** For QA: the most chunks copied at once, and the time that copying and uploading took beyond FramePace.MOST_NANOS at once, in all. */
    private int mostCopiesAtOnce;
    private long heldUpNanos;
    private final Long2ObjectOpenHashMap<MeshEntry> meshes = new Long2ObjectOpenHashMap<>();
    /** Replaced meshes' room on the GPU, let go once the tiles are chosen again and nothing draws them. */
    private final List<FarGpu.Slot> releaseAfterChoosing = new ArrayList<>();
    /** The seam's facts per chunk column near the camera (columnFacts), by chunkKey. Render thread only. */
    private final Long2ObjectOpenHashMap<ColumnFacts> columnFacts = new Long2ObjectOpenHashMap<>();
    /** Columns far land stepped aside for from under the ground (coveredFromBelow), by chunkKey. Render thread only. */
    private final LongOpenHashSet fromBelow = new LongOpenHashSet();
    /** When each tile last changed (its own data or a neighbour's edge), for {@link #REMESH_SETTLE_MILLIS}. */
    private final Map<Long, Long> changedAt = new HashMap<>();
    private final FarGpu gpu = new FarGpu(frameWork);
    private final SeamCoverage seam = new SeamCoverage();
    private final FarSelection selection = new FarSelection();
    private final FrustumIntersection frustum = new FrustumIntersection();
    /**
     * The tiles chosen for their ground, nearest first. Choosing walks the tile tree and asks for
     * meshes, so it runs only when the camera has moved {@link #RECHOOSE_BLOCKS}, a mesh arrived or
     * went, or, while meshes are wanted or tiles are settling, a quarter of a second has passed
     * ({@link #IDLE_RECHOOSE_MILLIS} once all is done); each frame only tests the chosen against the view.
     */
    private ChosenTiles chosen = new ChosenTiles();
    /** What the next walk fills, in turn with {@link #chosen}. */
    private ChosenTiles nextChosen = new ChosenTiles();
    /** The meshes as the last walk went by them. The chooser's own while a walk runs. */
    private final Long2ObjectOpenHashMap<MeshEntry> walkedMeshes = new Long2ObjectOpenHashMap<>();
    /** The tiles the last walk wanted. The chooser's own. */
    private final LongOpenHashSet walkedWants = new LongOpenHashSet();
    /** The meshes that came ({@link #meshes}) or were let go since the last walk began, in order. */
    private List<MeshEntry> meshChanges = new ArrayList<>();
    /** Every tile is to fade in afresh with the next choice. */
    private boolean allAppear;
    /** Walks the tile tree off the render thread, one at a time (startChoice). */
    private final ExecutorService chooser = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Lightwork far terrain chooser");
        thread.setDaemon(true);
        return thread;
    });
    private @Nullable CompletableFuture<Choice> choosing;
    private boolean chosenDirty = true;
    private long chosenAt;
    private double chosenX;
    private double chosenY;
    private double chosenZ;
    /** The level distance the last walk chose by. */
    private float chosenLevelDistance;
    private int drawnTiles;
    /**
     * What the draw lists were built for: kept from frame to frame while the camera, its view, the
     * tiles chosen, the seam and the switches are as they were and until a tile has done fading, so a
     * still camera builds them once (far-perf-120).
     */
    private boolean listsValid;
    /** How long choosing the tiles takes, in milliseconds, smoothed. */
    private double chooseMillis;
    private boolean listsRechosen;
    private double listsX;
    private double listsY;
    private double listsZ;
    private final Matrix4f listsView = new Matrix4f();
    private long listsSeamVersion = -1L;
    private int listsSwitches;
    /** When the next of the tiles fading is done, which moves it to another list. */
    private long listsGoodUntil;
    /** Tiles no longer chosen, drawn dithering out until their replacement has faded in. */
    private final Long2LongOpenHashMap fadingOut = new Long2LongOpenHashMap();
    private final FarDrawList openDraws = new FarDrawList();
    private final FarDrawList seamDraws = new FarDrawList();
    /** Plants' cards, drawn only on full-detail tiles within the Detail distance. */
    private final FarDrawList cardDraws = new FarDrawList();
    /** The water, drawn after everything opaque. */
    private final FarDrawList waterDraws = new FarDrawList();
    /** The lights' points, drawn after the water while it is dark. */
    private final FarDrawList lightDraws = new FarDrawList();
    /** For QA: meshes built from now on keep their quads on the heap, and each frame's draws are listed ({@link #drawnForQa}). */
    static boolean keepQuadsForQa;
    private final List<FarLand.DrawnTile> drawnForQa = new ArrayList<>();
    private float cardDistance;
    private boolean cardsShown;
    private boolean waterShown;
    private boolean lightsShown;
    private final AtomicLong meshesBuilt = new AtomicLong();
    private final AtomicLong meshMillis = new AtomicLong();
    /** Building meshes, and the part of it that goes on reading a neighbour for its edge hollows. */
    private final WorkerCost meshCost = new WorkerCost();
    private final WorkerCost hollowsReadCost = new WorkerCost();
    private final AtomicInteger generation = new AtomicInteger();
    private final long openedAt = System.nanoTime();
    private final long openedMillis = System.currentTimeMillis();
    private long firstDrawnAt;
    private long settledAt;
    private int seamCursor;
    /** How many times {@link #updateSeam} has gone through all the columns. */
    private int seamRounds;
    private int seamCentreX = Integer.MIN_VALUE / 2;
    private int seamCentreZ = Integer.MIN_VALUE / 2;
    private int seamRadius = -1;
    private int meshRequests;
    /** The meshes the last walk wanted, sorted before they go to the workers: in view and nearest first. */
    private final List<Wanted> wanted = new ArrayList<>();
    /** How many of {@link #wanted} have gone to the workers (or were found done) since the walk. */
    private int wantedSent;
    /** Every tile meshed since the session opened, for how often a tile is meshed. */
    private final LongOpenHashSet meshedTiles = new LongOpenHashSet();
    private int standIns;
    private int standInsAwaitingData;
    /** Tiles of the last walk that leave a hole until they are meshed (or meshed again with a chunk seen since). */
    private int holes;
    /** Tiles near the camera not yet at their level, at the last walk (FarSelection.nearPending), less those the near terrain covers. */
    private int nearPending;
    /** The tiles {@link #nearPending} counts, for QA. */
    private final LongArrayList heldFor = new LongArrayList();
    /** How far from the camera a jump's hold waits for the land to be at its level, in blocks (JumpHold.REACH_PAST_NEAR past the render distance). */
    private double holdReach;
    /** Far land held back after a jump until the land round the camera is at its level. */
    private final JumpHold jumpHold = new JumpHold();
    private long completeAt;
    private boolean memoryFull;
    private final MemoryFit memoryFit = new MemoryFit();
    /** The video memory limit at the last frame, for the fit. */
    private long memoryBudget;
    private float pictureShare = 1.0f;
    private int atlasGeneration;
    private long lastEviction;
    /** When {@link #frame} last ran, to tell a pause in drawing (far terrain switched off for a while) from meshes going unwanted. */
    private long lastFrameMillis;
    private @Nullable String meshProblem;
    private long memoryFullAt;
    /** Meshes let go to make room for new ones (allocate), for QA. */
    private long meshesLetGo;
    private boolean deleteOnClose;

    FarLandSession(WorldIdentity world, ClientLevel level, int meshThreads) {
        this.world = world;
        this.store = new FarStore(world.dataFolder().resolve("far").resolve(folderName(world.dimension())));
        this.palette = new BlockPalette(store.blocks(), store.biomes(), level);
        this.looks = new BlockLooks(palette, appearances);
        this.land = new LandView(store, looks);
        this.skyLight = level.dimensionType().hasSkyLight();
        this.lightFloorY = skyLight ? level.getSeaLevel() : FarMesher.NO_LIGHT_FLOOR;
        this.minY = level.getMinY();
        this.worldHeight = level.getHeight();
        this.storage = new FarLandStorage(store, palette, looks, skyLight, minY, worldHeight, workPause);
        this.storageThread = new Thread(BackgroundPriority.behindTheGame(storage), "Lightwork far terrain store");
        storageThread.setDaemon(true);
        storageThread.setPriority(Thread.NORM_PRIORITY - 2);
        storageThread.start();
        AtomicInteger threadNumber = new AtomicInteger();
        this.meshThreads = meshThreads;
        this.meshPool = workPause.pool(meshThreads, runnable -> {
            Thread thread = new Thread(BackgroundPriority.behindTheGame(runnable), "Lightwork far terrain mesher " + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 2);
            return thread;
        });
    }

    /** "minecraft:overworld" becomes "minecraft_overworld". */
    static String folderName(String dimension) {
        return dimension.replace(':', '_').replace('/', '_');
    }

    WorldIdentity world() {
        return world;
    }

    String dimension() {
        return world.dimension();
    }

    // --- Ingest (client thread) ---

    void chunkLoaded(int chunkX, int chunkZ) {
        copyDue.put(chunkKey(chunkX, chunkZ), System.currentTimeMillis() + LOAD_SETTLE_MILLIS);
        loadedAt.put(chunkKey(chunkX, chunkZ), System.currentTimeMillis());
        columnFacts.remove(chunkKey(chunkX, chunkZ));
    }

    void blockChanged(int chunkX, int chunkZ) {
        copyDue.put(chunkKey(chunkX, chunkZ), System.currentTimeMillis() + CHANGE_SETTLE_MILLIS);
        columnFacts.remove(chunkKey(chunkX, chunkZ));
    }

    /** A chunk going away with a copy still due is copied now, while it is there. */
    void chunkUnloading(ClientLevel level, LevelChunk chunk) {
        columnFacts.remove(chunkKey(chunk.getPos().x(), chunk.getPos().z()));
        if (copyDue.remove(chunkKey(chunk.getPos().x(), chunk.getPos().z())) != null) {
            storage.submit(ChunkCopy.take(level, chunk));
        }
        noteBeacons(chunk, loadedAt.remove(chunkKey(chunk.getPos().x(), chunk.getPos().z())));
    }

    private void noteBeacons(LevelChunk chunk, @Nullable Long arrived) {
        boolean settled = arrived != null && System.currentTimeMillis() - arrived >= BEACON_SETTLE_MILLIS;
        storage.beacons().chunkSeen(chunk.getPos().x(), chunk.getPos().z(), FarBeacons.in(chunk), settled);
    }

    /** Every chunk the client holds now, for far terrain switched on in a world already open. */
    void noticeLoadedChunks(ClientLevel level, int centreX, int centreZ, int radius) {
        for (int z = centreZ - radius; z <= centreZ + radius; z++) {
            for (int x = centreX - radius; x <= centreX + radius; x++) {
                if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) {
                    chunkLoaded(x, z);
                }
            }
        }
    }

    /**
     * For far terrain switched off with its session kept: meshing, predicting, reading saved chunks
     * and building the coarse levels stop until {@link #resume}. Only the chunks that had arrived by
     * now are still copied and stored, so no land that was seen is lost.
     */
    void pause() {
        if (!workPause.paused()) {
            pausedAt = System.currentTimeMillis();
            workPause.pause();
        }
    }

    void resume() {
        if (workPause.paused()) {
            workPause.resume();
        }
    }

    /** Whether a chunk's copy waits for far terrain to be switched on again, as the chunk came or changed after the switch. */
    private boolean heldBack(long due) {
        return workPause.paused() && due > pausedAt + CHANGE_SETTLE_MILLIS;
    }

    /**
     * Copies the chunks whose wait is over, a few each tick, unless the frames do it (FramePacing). After a hitch or with no
     * frames at all a tick does it, but no more than a frame would, as ticks that catch up would make the hitch longer.
     */
    void tick(ClientLevel level) {
        if (!FramePacing.isOn()) {
            copyDueChunks(level, Long.MAX_VALUE);
        } else if (!pace.running(System.nanoTime())) {
            copyDueChunks(level, FramePace.MOST_NANOS);
        }
    }

    /** At least one if any is due, then as many as there is time for. */
    private void copyDueChunks(ClientLevel level, long budgetNanos) {
        if (copyDue.isEmpty()) {
            return;
        }
        long started = System.nanoTime();
        int allowed = copiesAllowed(storage.copiesWaiting());
        if (allowed == 0) {
            copiesHeldTicks++;
            return;
        }
        long now = System.currentTimeMillis();
        int copied = 0;
        Iterator<Map.Entry<Long, Long>> due = copyDue.entrySet().iterator();
        while (due.hasNext() && copied < allowed && (copied == 0 || System.nanoTime() - started < budgetNanos)) {
            Map.Entry<Long, Long> entry = due.next();
            if (entry.getValue() > now || heldBack(entry.getValue())) {
                continue;
            }
            due.remove();
            int chunkX = (int) (entry.getKey() >> 32);
            int chunkZ = (int) (long) entry.getKey();
            LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk != null) {
                storage.submit(ChunkCopy.take(level, chunk));
                noteBeacons(chunk, loadedAt.get(entry.getKey()));
                copied++;
            }
        }
        mostCopiesAtOnce = Math.max(mostCopiesAtOnce, copied);
        heldUpNanos += Math.max(0, System.nanoTime() - started - FramePace.MOST_NANOS);
    }

    /** How many loaded chunks a tick may copy with this many copies waiting for the store. */
    static int copiesAllowed(int waiting) {
        return Math.max(0, Math.min(COPIES_PER_TICK, MAX_WAITING_COPIES - waiting));
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | (chunkZ & 0xFFFFFFFFL);
    }

    // --- Each frame (render thread) ---

    /**
     * Takes in finished meshes, follows the near terrain's seam and picks this frame's draws.
     * Returns whether anything is drawn.
     */
    boolean frame(CameraView camera, NearTerrain near, FarLandSettings settings, ClientLevel level) {
        if (!storage.opened()) {
            return false;
        }
        long now = System.currentTimeMillis();
        long started = frameWork.begin();
        long part = started;
        holdMeshesOverPause(now);
        holdsBack = settings.holdsBackWhileFast();
        centre.step(camera.x(), camera.z(), settings.buildSlack(), holdsBack, now);
        Long changed;
        PredictedLand guessing = predicted;
        while ((changed = storage.pollChanged()) != null) {
            tileChanged(changed, now);
            if (guessing != null) {
                guessing.visitedChanged(changed);
            }
        }
        if (guessing != null) {
            while ((changed = guessing.pollChanged()) != null) {
                tileChanged(changed, now);
            }
        }
        if (settings.grassSides.on() != grassSides) {
            grassSides = settings.grassSides.on();
            generation.incrementAndGet();
            chosenDirty = true;
        }
        part = frameWork.note(FrameWork.Part.CHANGES, part);
        boolean paced = FramePacing.isOn();
        long pacedFrom = System.nanoTime();
        pace.frame(pacedFrom);
        if (paced) {
            copyDueChunks(level, pace.budgetNanos());
        }
        part = frameWork.note(FrameWork.Part.CHUNK_COPIES, part);
        memoryBudget = settings.videoMemoryBytes();
        takeResults(paced);
        WorkPause.resize(meshPool, workersNow(settings, now));
        topUpMeshes(now);
        if (paced) {
            // Land that is near and comes in with it has the less time in this frame.
            ArrivalBudget.shared().spend(System.nanoTime() - pacedFrom);
        }
        part = frameWork.note(FrameWork.Part.UPLOADS, part);
        updateSeam(camera, near, level, now);
        frameWork.note(FrameWork.Part.SEAM, part);
        select(camera, settings, near, now);
        part = frameWork.begin();
        if (now - lastEviction > 1000L) {
            lastEviction = now;
            giveMemoryBack();
            changedAt.values().removeIf(at -> now - at > COVERED_SETTLE_MILLIS);
        }
        gpu.endFrame();
        frameWork.note(FrameWork.Part.MEMORY, part);
        frameWork.note(FrameWork.Part.WHOLE_FRAME, started);
        boolean drawing = !openDraws.isEmpty() || !seamDraws.isEmpty() || !cardDraws.isEmpty() || !waterDraws.isEmpty() || !lightDraws.isEmpty();
        if (drawing && firstDrawnAt == 0) {
            firstDrawnAt = System.nanoTime();
        }
        if (settledAt == 0 && firstDrawnAt != 0 && inFlight.isEmpty() && meshRequests == 0 && storage.queued() == 0) {
            settledAt = System.nanoTime();
        }
        if (completeAt == 0 && firstDrawnAt != 0 && standIns == 0 && inFlight.isEmpty() && meshRequests == 0) {
            completeAt = System.nanoTime();
        }
        return drawing;
    }

    /**
     * Moves every mesh's last wanted time on by a pause in drawing, so meshes wanted when far
     * terrain was switched off still count as wanted when it comes back on within the minute, and
     * a full video memory budget doesn't let go of the land just being drawn again.
     */
    private void holdMeshesOverPause(long now) {
        long paused = lastFrameMillis == 0 ? 0 : now - lastFrameMillis;
        lastFrameMillis = now;
        if (paused < PAUSE_HELD_MILLIS) {
            return;
        }
        for (MeshEntry entry : meshes.values()) {
            entry.wantedAt += paused;
        }
    }

    private void tileChanged(long key, long now) {
        changedAt.put(key, now);
        chosenDirty = true;
        MeshEntry entry = meshes.get(key);
        if (entry != null) {
            entry.stale = true;
        }
    }

    // --- Seed generation (client thread) ---

    /**
     * Starts predicting land from the seed beside the visited land, kept under {@code identity}
     * (the seed and the generation's fingerprint, hashed), and shows it where nothing was visited.
     * Any other prediction for this dimension, made with another seed or other mods, is deleted.
     * {@code structures} is what its structures are made with (SeedGeneration.structures), and
     * {@code finished} runs once nothing predicts with the inputs any more.
     */
    void startPredictions(PredictionInputs inputs, String identity, String structures, ClientLevel level, Runnable finished) {
        stopPredictions();
        Path folder = predictionsFolder().resolve(identity);
        closer.then(() -> deleteOtherPredictions(identity));
        FarLandSettings settings = FarLand.get().settings();
        predicted = new PredictedLand(folder, store, palette, looks, hollows, level, inputs, structures, meshPool, meshThreads, minY, worldHeight,
            closer.done(), finished, RoadSource.forWorld(level), () -> settings != null && settings.seedRoads.on());
        land.predictions(predicted);
    }

    /** Stops predicting and stops showing predictions; what was predicted stays on disk. */
    void stopPredictions() {
        PredictedLand open = predicted;
        if (open == null) {
            return;
        }
        predicted = null;
        open.stop();
        land.predictions(null);
        hollows = new HollowsKept();
        // Every tile is meshed again from visited land alone.
        generation.incrementAndGet();
        chosenDirty = true;
        // Its tasks still queued return at once; those running finish and are written, then the
        // store is written to disk, before any prediction opens again.
        closer.then(open::close);
    }

    /**
     * Stops predicting and deletes every prediction kept for this dimension (Clear predicted land).
     * Seed generation starts again only once the deletion is done ({@link #clearingPredictions}):
     * a new prediction opened while it ran would lose its files to it.
     */
    void clearPredictions() {
        PredictedLand open = predicted;
        predicted = null;
        land.predictions(null);
        hollows = new HollowsKept();
        generation.incrementAndGet();
        chosenDirty = true;
        if (open != null) {
            open.stop();
        }
        closer.then(() -> {
            if (open != null) {
                open.delete();
            }
            deleteOtherPredictions("");
        });
    }

    /** Whether a prediction is still being closed or deleted (seed generation waits for it before starting again). */
    boolean clearingPredictions() {
        return closer.busy();
    }

    /**
     * Once a frame while predicting: the next work, paced by the integrated server's tick
     * ({@code serverTickMillis}, or -1); {@code nearDistance} is how far the near terrain reaches,
     * {@code slowFrames} whether the frame rate is under Keep refining's pause floor.
     */
    void planPredictions(CameraView camera, FarLandSettings settings, double nearDistance, double serverTickMillis, boolean slowFrames) {
        PredictedLand open = predicted;
        if (open != null) {
            long started = frameWork.begin();
            PredictedLand.Refining refining = refiningOn(settings)
                ? new PredictedLand.Refining(settings.refinePasses.get().passes, settings.refineImpact.get().workers(open.maxWorkers()), slowFrames,
                    settings.refineFeatures.on())
                : null;
            // Further by the slack, so that land is there to the Distance wherever the player is round the centre.
            float distance = settings.distance.get().blocks + settings.buildSlack();
            open.plan(centre.x(), centre.z(), holdsBack && centre.movingFast(), distance,
                Math.max(distance, settings.firstFill.get().blocks), settings.detail.get().levelDistance, nearDistance, serverTickMillis, storage.copiesWaiting(), System.currentTimeMillis(), refining);
            frameWork.note(FrameWork.Part.PLAN, started);
        }
    }

    private static boolean refiningOn(FarLandSettings settings) {
        return settings.seedGeneration.on() && settings.refining.on();
    }

    /**
     * The level distance tiles are chosen by: Detail's, or Keep refining's pass's once it is past
     * Detail; nearer where the picture is drawn smaller than the window (Detail follows upscaling),
     * and where the land wouldn't fit its video memory ({@link MemoryFit}).
     */
    private float drawnLevelDistance(FarLandSettings settings) {
        float detail = settings.detail.get().levelDistance;
        PredictedLand open = predicted;
        float distance = open == null ? detail : open.drawnLevelDistance(detail, refiningOn(settings));
        return distance * (settings.followsUpscaling.on() ? pictureShare : 1.0f) * memoryFit.share();
    }

    /** How far out the tiles now chosen are made of single blocks. */
    float chosenLevelDistance() {
        return chosenLevelDistance;
    }

    /**
     * How tall the world's picture is drawn this frame, of the window's height: under 1 with
     * upscaling. A voxel covers that much fewer pixels, so tiles can go coarser that much nearer.
     */
    void pictureShare(float share) {
        float now = Math.clamp(share, 0.25f, 1.0f);
        if (now != pictureShare) {
            pictureShare = now;
            chosenDirty = true;
        }
    }

    @Nullable PredictedLand predictions() {
        return predicted;
    }

    /** Whether far land is held back after a jump (JumpHold): nothing of it drawn, the fog the game's own. */
    boolean heldAfterJump() {
        return jumpHold.holds(System.currentTimeMillis());
    }

    /** Every tile drawn next fades in afresh, as far land does when it first appears (after being held back). */
    void fadeInAgain() {
        allAppear = true;
        fadingOut.clear();
        chosenDirty = true;
    }

    private Path predictionsFolder() {
        return world.dataFolder().resolve("far-predicted").resolve(folderName(world.dimension()));
    }

    private void deleteOtherPredictions(String keep) {
        Path folder = predictionsFolder();
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> identities = Files.list(folder)) {
            for (Path other : identities.filter(path -> !path.getFileName().toString().equals(keep)).toList()) {
                new FarStore(other).delete();
            }
        } catch (IOException failure) {
            LightworkMod.LOG.warn("Couldn't delete old predicted far terrain in {}: {}", folder, failure.toString());
        }
    }

    private void takeResults(boolean paced) {
        long started = System.nanoTime();
        long mostBytes = paced ? PACED_UPLOAD_BYTES : UPLOAD_BYTES_PER_FRAME;
        long budgetNanos = paced ? pace.budgetNanos() : Long.MAX_VALUE;
        long uploaded = 0;
        MeshResult result;
        while (uploaded < mostBytes && (uploaded == 0 || System.nanoTime() - started < budgetNanos) && (result = results.poll()) != null) {
            inFlight.remove(result.key());
            if (result.generation() != generation.get() || result.mesh() == null) {
                continue;
            }
            FarMesh mesh = result.mesh();
            long key = result.key();
            int size = 1 << TileKey.level(key);
            int lowestY = result.minY() + mesh.lowestRow() * size;
            int highestY = result.minY() + (mesh.highestRow() + 1) * size;
            FarGpu.Slot slot = null;
            if (!mesh.isEmpty()) {
                slot = allocate(mesh.totalQuads(), memoryBudget);
                if (slot == null) {
                    memoryFull = true;
                    memoryFullAt = System.currentTimeMillis();
                    continue;
                }
                long uploadStarted = frameWork.begin();
                gpu.upload(slot, mesh.quads(), TileKey.originX(key), result.minY(), TileKey.originZ(key), TileKey.level(key));
                frameWork.note(FrameWork.Part.ONE_UPLOAD, uploadStarted);
                uploaded += (long) mesh.totalQuads() * FarQuad.BYTES;
                uploadedBytes += (long) mesh.totalQuads() * FarQuad.BYTES;
            }
            meshedTiles.add(key);
            MeshEntry entry = new MeshEntry(key, result.revision(), result.generation(), mesh.totalQuads(), mesh.firstQuad(), mesh.quadCount(),
                lowestY, highestY, result.minY(), result.chunksKnown(), result.cuts(), result.appearanceIds());
            if (slot != null) {
                entry.putIn(slot);
            }
            entry.wantedAt = System.currentTimeMillis();
            if (keepQuadsForQa) {
                entry.quadsForQa = mesh.quads();
            }
            MeshEntry old = meshes.put(key, entry);
            meshChanges.add(entry);
            chosenDirty = true;
            if (old != null && old.slot() != null) {
                // Still drawn until the tiles are chosen again (at most DIRTY_RECHOOSE_MILLIS).
                releaseAfterChoosing.add(old.slot());
            }
        }
        heldUpNanos += Math.max(0, System.nanoTime() - started - FramePace.MOST_NANOS);
    }

    /**
     * Room on the GPU, making it by letting go of the meshes wanted longest ago if the budget is
     * reached, or, with all of them wanted, of the finest ones past where they belong: those only
     * stand in for a coarser tile that has no room to replace them.
     */
    private FarGpu.@Nullable Slot allocate(int quads, long budget) {
        FarGpu.Slot slot = gpu.allocate(quads, budget);
        if (slot != null) {
            return slot;
        }
        chosenDirty = true;
        long cutoff = System.currentTimeMillis() - 2000L;
        List<Long> oldest = MeshEviction.oldestBefore(meshes, entry -> entry.wantedAt, cutoff, 64);
        boolean drawn = oldest.isEmpty();
        if (drawn) {
            oldest = finerThanAsked(16);
        }
        for (long key : oldest) {
            MeshEntry entry = meshes.remove(key);
            if (entry != null) {
                letGo(entry, drawn);
            }
            meshesLetGo++;
        }
        return oldest.isEmpty() ? null : gpu.allocate(quads, budget);
    }

    /** For a mesh just taken out of {@link #meshes}. One that may be {@code drawn} keeps its room until the tiles are chosen again. */
    private void letGo(MeshEntry entry, boolean drawn) {
        entry.letGo = true;
        meshChanges.add(entry);
        if (entry.slot() == null) {
            return;
        }
        if (drawn) {
            releaseAfterChoosing.add(entry.slot());
        } else {
            gpu.release(entry.slot());
        }
    }

    /** Meshes finer than their distance asks for by the last walk, the furthest first: at most {@code most}. */
    private List<Long> finerThanAsked(int most) {
        List<Long> keys = new ArrayList<>();
        Long2LongOpenHashMap distances = new Long2LongOpenHashMap();
        for (var each : meshes.long2ObjectEntrySet()) {
            long key = each.getLongKey();
            int level = TileKey.level(key);
            if (each.getValue().quads == 0 || level == TileKey.MAX_LEVEL) {
                continue;
            }
            double distance = tileDistance(each.getValue(), chosenX, chosenY, chosenZ);
            if (distance > (double) chosenLevelDistance * (2 << level) * (1.0 + 2 * FarSelection.DEAD_BAND)) {
                keys.add(key);
                distances.put(key, (long) distance);
            }
        }
        keys.sort((a, b) -> Long.compare(distances.get((long) b), distances.get((long) a)));
        return keys.size() <= most ? keys : new ArrayList<>(keys.subList(0, most));
    }

    /** Empties a nearly empty page into the others, a little at a time, and closes those long empty. */
    private void giveMemoryBack() {
        FarGpu.Page page = gpu.pageToEmpty();
        if (page != null) {
            long moved = 0;
            for (MeshEntry entry : meshes.values()) {
                if (entry.slot() == null || entry.slot().page() != page) {
                    continue;
                }
                FarGpu.Slot elsewhere = gpu.move(entry.slot());
                if (elsewhere == null) {
                    break;
                }
                entry.putIn(elsewhere);
                listsValid = false;
                moved += (long) elsewhere.quads() * FarQuad.BYTES;
                if (moved > MOVED_BYTES_AT_ONCE) {
                    break;
                }
            }
        }
        gpu.closeEmptyPages(System.nanoTime());
    }

    /** Lets go of the meshes a walk found unwanted for {@link #UNWANTED_MILLIS}, those nothing has asked for since. */
    private void evictUnwanted(List<MeshEntry> unwanted, long now) {
        for (MeshEntry entry : unwanted) {
            if (entry.wantedAt < now - UNWANTED_MILLIS && meshes.get(entry.key) == entry) {
                meshes.remove(entry.key);
                letGo(entry, false);
                chosenDirty = true;
            }
        }
    }

    /**
     * Which chunk columns the near terrain draws: each chunk within the render distance whose top
     * section the near renderer has faded in. A quarter of them a frame, the uncovered every frame.
     */
    private void updateSeam(CameraView camera, NearTerrain near, ClientLevel level, long now) {
        int radius = near.renderDistanceChunks();
        int centreX = (int) Math.floor(camera.x()) >> 4;
        int centreZ = (int) Math.floor(camera.z()) >> 4;
        boolean jumped = Math.abs(centreX - seamCentreX) > SEAM_RING || Math.abs(centreZ - seamCentreZ) > SEAM_RING;
        boolean reset = jumped || radius != seamRadius;
        if (jumped) {
            // A teleport, or the session's first frame: far land waits for the land round the camera.
            jumpHold.jumped(now);
        }
        if (reset) {
            // A jump (a teleport, a new render distance): nothing the mask held is known to be right.
            seam.clear();
            columnFacts.clear();
            fromBelow.clear();
        } else {
            // Chunks the camera has moved away from: the near terrain no longer draws them. The mask
            // keeps a slot per chunk, so one left covered would hide far land when the camera comes
            // back near it from another side.
            for (int dz = -radius - SEAM_RING; dz <= radius + SEAM_RING; dz++) {
                for (int dx = -radius - SEAM_RING; dx <= radius + SEAM_RING; dx++) {
                    if (Math.abs(dx) > radius || Math.abs(dz) > radius) {
                        seam.update(centreX + dx, centreZ + dz, false, now);
                    }
                }
            }
        }
        seamCentreX = centreX;
        seamCentreZ = centreZ;
        seamRadius = radius;
        NearReach reach = nearReach(near, radius);
        boolean underground = underground(level, camera);
        int side = radius * 2 + 1;
        int total = side * side;
        int step = Math.max(1, total / 4);
        for (int i = 0; i < total; i++) {
            int dx = i % side - radius;
            int dz = i / side - radius;
            int chunkX = centreX + dx;
            int chunkZ = centreZ + dz;
            boolean inTurn = i >= seamCursor && i < seamCursor + step;
            if (!inTurn && seam.fullyCovered(chunkX, chunkZ)) {
                continue;
            }
            SeamCoverage.Cover cover = nearCover(near, reach, level, camera, chunkX, chunkZ, dx, dz, radius, underground, inTurn || reset);
            seam.update(chunkX, chunkZ, cover, now, reset);
        }
        seamCursor += step;
        if (seamCursor >= total) {
            seamCursor = 0;
            seamRounds++;
        }
    }

    /**
     * How far the near renderer draws this frame: Sodium's reach and shape follow its Use Fog
     * Occlusion and Use Spherical Render Fog (read from its options file through NearTerrain) and
     * the frame's fog as Sodium sees it (FarLand.frameFog), and its height limit only until Sodium
     * has culled with it lifted (SodiumHeightHook); vanilla always draws to the render distance.
     */
    private record NearReach(boolean sodium, double blocks, boolean spherical, boolean heightLifted) {
    }

    private static NearReach nearReach(NearTerrain near, int radius) {
        if (!near.sodium()) {
            return new NearReach(false, radius * 16.0, false, false);
        }
        FarLand.FogEnds fog = FarLand.get().frameFog();
        double blocks = SeamCoverage.sodiumReach(radius, near.fogOcclusion(), fog.renderDistanceEnd(), fog.environmentalEnd(), fog.alpha());
        return new NearReach(true, blocks, near.sphericalReach(), SodiumHeightHook.liftedInSodium());
    }

    private static boolean nearDrawsChunk(NearReach reach, CameraView camera, int chunkX, int chunkZ, int radius) {
        return reach.sodium() ? SeamCoverage.sodiumDrawsChunk(reach.blocks(), camera.x(), camera.z(), chunkX, chunkZ)
            : SeamCoverage.nearDrawsChunk(false, camera.x(), camera.z(), chunkX, chunkZ, radius);
    }

    private SeamCoverage.Cover nearCover(NearTerrain near, NearReach reach, ClientLevel level, CameraView camera, int chunkX, int chunkZ, int dx,
                                         int dz, int radius, boolean underground, boolean inTurn) {
        // The near renderer compiles a square of chunks but draws only those its render distance
        // rule takes in (SeamCoverage.nearDrawsChunk, sodiumDrawsSection). Far land steps aside only
        // inside one chunk less than the render distance's circle, where every renderer draws every
        // chunk it has, so it never leaves a hole; far water by the renderer's own rule, as near
        // water over far water shows as a brighter band all round the render distance. With Sodium,
        // only where its reach this frame takes the section in: its sphere (Use Spherical Render
        // Fog) stops short of the render distance below a high camera, and its fog occlusion short
        // of it in a short fog; far land fills what it leaves (1.3.2 left a ring of sky there).
        if (!nearDrawsChunk(reach, camera, chunkX, chunkZ, radius)) {
            return SeamCoverage.Cover.NONE;
        }
        boolean landInside = dx * dx + dz * dz <= (radius - 1) * (radius - 1);
        ColumnFacts facts = columnFacts(level, chunkX, chunkZ);
        if (facts == null) {
            return SeamCoverage.Cover.NONE;
        }
        // Sodium's sphere takes a chunk's high ground in before its low ground, so a hill at the
        // chunk's middle can be drawn while the shore or lake beside it is not; hiding far land for
        // the whole chunk then leaves a hole where the low ground should be.
        if (reach.sodium() && reach.spherical() && !SeamCoverage.sodiumDrawsSection(reach.blocks(), true, reach.heightLifted(),
                camera.x(), camera.y(), camera.z(), chunkX, facts.lowestTopSection(), chunkZ)) {
            return SeamCoverage.Cover.NONE;
        }
        SeamCoverage.Column column = new SeamCoverage.Column() {
            @Override
            public boolean drawn(int section) {
                return nearDrawsSection(reach, camera, chunkX, section, chunkZ, radius) && near.sectionDrawn(chunkX, section, chunkZ);
            }

            @Override
            public boolean onlyWater(int section) {
                return facts.onlyWater(section);
            }
        };
        SeamCoverage.Cover cover = SeamCoverage.cover(column, facts.topSection(), facts.overWater(), level.getMinSectionY(), BED_SECTIONS);
        // Once far land is gone from the column, looked at again less often: with the surface drawn it seldom changes.
        // At the circle's edge far land stays anyway.
        boolean lookAgain = landInside && (!seam.fullyCovered(chunkX, chunkZ) || (chunkX + chunkZ + seamRounds & 3) == 0);
        if (cover == SeamCoverage.Cover.ALL && lookAgain && surfaceMissing(column::drawn, facts.surface(), level, camera)) {
            cover = facts.overWater() ? SeamCoverage.Cover.WATER : SeamCoverage.Cover.NONE;
        }
        long key = chunkKey(chunkX, chunkZ);
        if (cover == SeamCoverage.Cover.ALL) {
            fromBelow.remove(key);
        } else if (inTurn) {
            // Kept after the camera is out of the ground again, or the walls would come back in the
            // cave behind it; but not where the near renderer stops short of the column's top.
            boolean mayCover = underground
                || fromBelow.contains(key) && nearDrawsSection(reach, camera, chunkX, facts.topSection(), chunkZ, radius);
            if (mayCover && SeamCoverage.drawnBelowTop(column, facts.topSection(), level.getMinSectionY())) {
                fromBelow.add(key);
            } else {
                fromBelow.remove(key);
            }
        }
        if (fromBelow.contains(key)) {
            cover = SeamCoverage.Cover.ALL;
        }
        return cover == SeamCoverage.Cover.ALL && !landInside ? SeamCoverage.Cover.WATER : cover;
    }

    /**
     * Whether a part of a chunk's surface that can be seen from here lies in a section the near renderer
     * hasn't drawn yet, whatever it draws at the chunk's middle. Sections out of sight don't count, as the
     * near renderer may never build those.
     */
    private static boolean surfaceMissing(IntPredicate drawn, long[] surface, ClientLevel level, CameraView camera) {
        for (long top : surface) {
            if (!drawn.test(BlockPos.getY(top) >> 4) && inSight(level, camera, top)) {
                return true;
            }
        }
        return false;
    }

    /** Whether nothing of the land's surface stands between the camera and this top block. */
    private static boolean inSight(ClientLevel level, CameraView camera, long top) {
        return SurfaceSections.inSight(camera.x(), camera.y(), camera.z(), top, (x, z) -> topBlock(level, x, z));
    }

    private static long[] surface(ClientLevel level, int chunkX, int chunkZ) {
        return SurfaceSections.of(level.getMinY(), chunkX << 4, chunkZ << 4, (x, z) -> topBlock(level, x, z));
    }

    private static int topBlock(ClientLevel level, int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        return chunk == null ? level.getMinY() - 1 : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
    }

    private static boolean nearDrawsSection(NearReach reach, CameraView camera, int chunkX, int section, int chunkZ, int radius) {
        return reach.sodium()
            ? SeamCoverage.sodiumDrawsSection(reach.blocks(), reach.spherical(), reach.heightLifted(), camera.x(), camera.y(), camera.z(),
                chunkX, section, chunkZ)
            : NearHeightLimit.vanillaDraws((int) Math.floor(camera.y()) >> 4, section, radius, NearHeightLimit.lifted());
    }

    /**
     * Whether the camera is under the ground where no daylight comes, or under the roof of a dimension that
     * has one: the Nether's top is its bedrock roof, which the near renderer never draws from below.
     */
    private static boolean underground(ClientLevel level, CameraView camera) {
        boolean roofed = level.dimensionType().hasCeiling();
        if (!roofed && !level.dimensionType().hasSkyLight()) {
            return false;
        }
        BlockPos at = BlockPos.containing(camera.x(), camera.y(), camera.z());
        LevelChunk chunk = level.getChunkSource().getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.FULL, false);
        return chunk != null && at.getY() < chunk.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX() & 15, at.getZ() & 15)
            && (roofed || level.getBrightness(LightLayer.SKY, at) == 0);
    }

    /**
     * What the seam reads of a chunk column's blocks, kept until the chunk changes, loads again or
     * goes (far-perf-120: read afresh, it was a fifth of far terrain's time on the render thread,
     * the columns over water every frame). The section holding the land's (or the water's) top, and
     * under water which sections below hold only water: a lake's surface section can be drawn before
     * the lake bed's, and far land hidden there would show through the water. Far water only waits
     * for the surface: the bed under open sea may never be compiled (SeamCoverage). Null where the
     * chunk isn't loaded.
     */
    private @Nullable ColumnFacts columnFacts(ClientLevel level, int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        ColumnFacts known = columnFacts.get(key);
        if (known != null) {
            return known;
        }
        LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        if (chunk == null) {
            return null;
        }
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8);
        int sectionY = Math.floorDiv(Math.max(top, level.getMinY()), 16);
        int onlyWaterBelow = 0;
        for (int below = 1; below <= BED_SECTIONS && sectionY - below >= level.getMinSectionY(); below++) {
            if (onlyWater(chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY - below)))) {
                onlyWaterBelow |= 1 << below;
            }
        }
        int lowestTop = top;
        for (int corner = 0; corner < 4; corner++) {
            lowestTop = Math.min(lowestTop, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, (corner & 1) * 15, (corner >> 1) * 15));
        }
        int lowestTopSection = Math.floorDiv(Math.max(lowestTop, level.getMinY()), 16);
        ColumnFacts facts = new ColumnFacts(sectionY, waterOverSection(chunk, chunkX, chunkZ, top), onlyWaterBelow, lowestTopSection,
            surface(level, chunkX, chunkZ));
        columnFacts.put(key, facts);
        return facts;
    }

    /**
     * A chunk column's top section, whether water lies over it, a bit for each section below it
     * holding only water, the section of the lowest top among its middle and corners, and a top block
     * in each section that the chunk's surface runs through ({@link SurfaceSections}).
     */
    private record ColumnFacts(int topSection, boolean overWater, int onlyWaterBelow, int lowestTopSection, long[] surface) {
        boolean onlyWater(int section) {
            int below = topSection - section;
            return below > 0 && below <= BED_SECTIONS && (onlyWaterBelow & 1 << below) != 0;
        }
    }

    /**
     * Whether the column's top block (at {@code topY}, the chunk's middle) is water with nothing
     * but water under it down to its section's bottom, so its bed lies in a section further down.
     * Ice, land and shallow water are drawn whole by their top section.
     */
    private static boolean waterOverSection(LevelChunk chunk, int chunkX, int chunkZ, int topY) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos((chunkX << 4) + 8, topY, (chunkZ << 4) + 8);
        if (!chunk.getBlockState(at).is(Blocks.WATER)) {
            return false;
        }
        int bottom = Math.floorDiv(topY, 16) * 16;
        for (int y = topY - 1; y >= bottom; y--) {
            BlockState state = chunk.getBlockState(at.setY(y));
            if (!state.isAir() && !state.is(Blocks.WATER)) {
                return false;
            }
        }
        return true;
    }

    /** Whether a section holds nothing but water and air. */
    private static boolean onlyWater(LevelChunkSection section) {
        return !section.getStates().maybeHas(state -> !state.isAir() && !state.is(Blocks.WATER));
    }

    /**
     * The highest land the far land knows of in a rectangle of columns (FarTerrainState.highestLand),
     * from the tiles' own highest rows (their highest voxel that isn't air, so water and trees
     * count) at the finest level from {@link #HIGHEST_LAND_LEVEL} up that knows any of it: coarse,
     * never lower than the land it knows. Integer.MIN_VALUE where none of it is known.
     */
    int highestLand(int minX, int minZ, int maxX, int maxZ) {
        int highest = Integer.MIN_VALUE;
        for (int level = HIGHEST_LAND_LEVEL; level <= TileKey.MAX_LEVEL; level++) {
            int span = TileKey.span(level);
            for (int x = Math.floorDiv(minX, span); x <= Math.floorDiv(maxX, span); x++) {
                for (int z = Math.floorDiv(minZ, span); z <= Math.floorDiv(maxZ, span); z++) {
                    TileMeta meta = land.meta(TileKey.of(level, x, z));
                    if (meta != null && !meta.empty()) {
                        highest = Math.max(highest, minY + ((meta.highestRow() + 1) << level));
                    }
                }
            }
            if (highest != Integer.MIN_VALUE) {
                return highest;
            }
        }
        return highest;
    }

    /** highestLand's finest level: tiles of 256 blocks, a handful over a show's place. */
    private static final int HIGHEST_LAND_LEVEL = 3;

    private void select(CameraView camera, FarLandSettings settings, NearTerrain near, long now) {
        spritesMarkedThisFrame = false;
        frustum.set(camera.viewProjection());
        double cameraX = camera.x();
        double cameraY = camera.y();
        double cameraZ = camera.z();
        double moved = (centre.x() - chosenX) * (centre.x() - chosenX) + (cameraY - chosenY) * (cameraY - chosenY)
            + (centre.z() - chosenZ) * (centre.z() - chosenZ);
        // A stand-in waiting for land still to be predicted (Keep refining's passes) isn't settling:
        // new tiles choose again when they arrive.
        boolean settling = meshRequests > 0 || standIns > standInsAwaitingData || !inFlight.isEmpty() || !changedAt.isEmpty()
            || !fadingOut.isEmpty();
        long rechooseAfter = settling ? 250L : IDLE_RECHOOSE_MILLIS;
        // Meshes arriving (every frame while land fills in) choose again at most this often, and
        // less often the longer a choice takes (tens of thousands of tiles at Ultra), so it stays a
        // small share of a processor's time.
        long dirtyAfter = Math.min(DIRTY_RECHOOSE_MAX_MILLIS, Math.max(DIRTY_RECHOOSE_MILLIS, (long) (chooseMillis * DIRTY_RECHOOSE_PER_MILLI)));
        boolean mayChoose = landAwaited(now) || holes > 0 || now - chosenAt >= CALM_RECHOOSE_MILLIS;
        boolean meshesArrived = chosenDirty && now - chosenAt >= dirtyAfter;
        // Taking a choice and starting the next never fall in one frame.
        Choice made = choosing != null && choosing.isDone() ? choosing.getNow(null) : null;
        if (made != null) {
            choosing = null;
            long started = frameWork.begin();
            applyChoice(made, now);
            frameWork.note(FrameWork.Part.CHOICE_TAKEN, started);
            chooseMillis = chooseMillis * 0.75 + made.millis() * 0.25;
            listsRechosen = true;
        } else if (choosing == null && mayChoose && (meshesArrived || moved > RECHOOSE_BLOCKS * RECHOOSE_BLOCKS || now - chosenAt > rechooseAfter)) {
            long started = frameWork.begin();
            startChoice(settings, near, centre.x(), cameraY, centre.z(), centre.from(cameraX, cameraZ), now);
            frameWork.note(FrameWork.Part.CHOICE_START, started);
        }
        cardDistance = settings.detail.get().levelDistance;
        cardsShown = !LightworkApi.passes().abFlipped("farland.cards");
        waterShown = !LightworkApi.passes().abFlipped("farland.water");
        // Lights show in the dark only: at night, and always where there is no sky.
        lightsShown = settings.lights.on() && (!skyLight || LightworkApi.frame().daylight() < LIGHTS_DAYLIGHT)
            && !LightworkApi.passes().abFlipped("farland.lights");
        int radius = near.renderDistanceChunks();
        int switches = (cardsShown ? 1 : 0) | (waterShown ? 2 : 0) | (lightsShown ? 4 : 0) | radius << 3 | (int) cardDistance << 10;
        if (listsValid && !listsRechosen && now < listsGoodUntil && cameraX == listsX && cameraY == listsY
            && cameraZ == listsZ && switches == listsSwitches && seam.version() == listsSeamVersion && listsView.equals(camera.viewProjection(), 0.0f)) {
            return;
        }
        long listsStarted = frameWork.begin();
        openDraws.clear();
        seamDraws.clear();
        cardDraws.clear();
        waterDraws.clear();
        lightDraws.clear();
        drawnForQa.clear();
        animatedSprites.listsCleared(atlasGeneration);
        drawnTiles = 0;
        long goodUntil = Long.MAX_VALUE;
        int cameraChunkX = (int) Math.floor(cameraX) >> 4;
        int cameraChunkZ = (int) Math.floor(cameraZ) >> 4;
        for (int i = 0, count = chosen.size(); i < count; i++) {
            if (!inView(chosen.minX(i), chosen.minZ(i), chosen.span(i), chosen.lowestY(i), chosen.highestY(i), cameraX, cameraY, cameraZ)) {
                continue;
            }
            MeshEntry entry = chosen.entry(i);
            if (entry == null) {
                continue;
            }
            boolean fading = now < chosen.fadingUntil(i);
            if (fading) {
                goodUntil = Math.min(goodUntil, chosen.fadingUntil(i));
            }
            draw(entry, fading, cameraX, cameraY, cameraZ, cameraChunkX, cameraChunkZ, radius);
        }
        var fading = fadingOut.long2LongEntrySet().fastIterator();
        while (fading.hasNext()) {
            var out = fading.next();
            long key = out.getLongKey();
            long until = out.getLongValue() + SWAP_FADE_MILLIS;
            MeshEntry entry = meshes.get(key);
            if (now >= until || entry == null || entry.slot() == null) {
                fading.remove();
                continue;
            }
            goodUntil = Math.min(goodUntil, until);
            if (inView(TileKey.originX(key), TileKey.originZ(key), TileKey.span(TileKey.level(key)), entry.lowestY, entry.highestY,
                cameraX, cameraY, cameraZ)) {
                draw(entry, true, cameraX, cameraY, cameraZ, cameraChunkX, cameraChunkZ, radius);
            }
        }
        listsValid = true;
        listsRechosen = false;
        listsX = cameraX;
        listsY = cameraY;
        listsZ = cameraZ;
        listsView.set(camera.viewProjection());
        listsSeamVersion = seam.version();
        listsSwitches = switches;
        listsGoodUntil = goodUntil;
        frameWork.note(FrameWork.Part.DRAW_LISTS, listsStarted);
    }

    /**
     * What a walk of the tile tree found (FarSelection, on the chooser's thread): the tiles chosen, the tiles whose mesh is
     * missing or out of date, the meshes long unwanted, and how many tiles of each level the land takes once all are meshed.
     */
    private record Choice(double cameraX, double cameraY, double cameraZ, ChosenTiles tiles, List<ToMesh> toMesh, List<MeshEntry> unwanted,
                          int meshGeneration, int standIns, int standInsAwaitingData, long[] nearPendingKeys, int[] tilesByLevel, long startedAt,
                          double millis) {
    }

    /**
     * Starts a walk of the tile tree on the chooser's thread (far-batch-121: it was a third of far
     * terrain's time on the render thread). It reads the store's metas, safe from any thread, and the
     * chooser's own map of the meshes, which takes in here what came and went since the last walk, so the
     * meshes map stays the render thread's own. Meshes arriving meanwhile mark the next walk due.
     *
     * <p>The levels go by the distance from the build centre, which is taken for the camera here; {@code offCamera} is how
     * far it is from the real one. The land reaches that much further, so it still ends at the Distance on every side.
     */
    private void startChoice(FarLandSettings settings, NearTerrain near, double cameraX, double cameraY, double cameraZ, double offCamera, long now) {
        float farDistance = (float) (settings.distance.get().blocks + offCamera);
        float levelDistance = drawnLevelDistance(settings);
        holdReach = near.renderDistanceChunks() * 16.0 + JumpHold.REACH_PAST_NEAR;
        selection.nearReach(holdReach);
        chosenDirty = false;
        chosenAt = now;
        chosenX = cameraX;
        chosenY = cameraY;
        chosenZ = cameraZ;
        chosenLevelDistance = levelDistance;
        List<MeshEntry> changes = meshChanges;
        meshChanges = new ArrayList<>();
        ChosenTiles before = chosen;
        ChosenTiles filled = nextChosen;
        if (LightworkApi.passes().abFlipped("farland.chooseinline")) {
            // A developer's A/B run: the walk on the render thread, as up to far-perf-120.
            choosing = CompletableFuture.completedFuture(walk(changes, before, filled, cameraX, cameraY, cameraZ, farDistance, levelDistance, now));
            return;
        }
        choosing = CompletableFuture.supplyAsync(() -> walk(changes, before, filled, cameraX, cameraY, cameraZ, farDistance, levelDistance, now), chooser);
    }

    /** The walk itself, on the chooser's thread: fills {@code filled}, which follows {@code before}. */
    private Choice walk(List<MeshEntry> changes, ChosenTiles before, ChosenTiles filled, double cameraX, double cameraY, double cameraZ,
                        float farDistance, float levelDistance, long startedAt) {
        long started = System.nanoTime();
        ChosenTiles.bringUpToDate(walkedMeshes, changes);
        memoryFit.forgetMeshes();
        List<MeshEntry> unwanted = new ArrayList<>();
        for (MeshEntry entry : walkedMeshes.values()) {
            memoryFit.mesh(TileKey.level(entry.key), (long) entry.quads * FarQuad.BYTES);
            if (entry.wantedAt < startedAt - UNWANTED_MILLIS) {
                unwanted.add(entry);
            }
        }
        int meshGeneration = generation.get();
        List<MeshEntry> chosenMeshes = new ArrayList<>(before.size() + 64);
        DoubleArrayList distances = new DoubleArrayList(before.size() + 64);
        walkedWants.clear();
        List<ToMesh> toMesh = new ArrayList<>();
        int[] tilesByLevel = new int[TileKey.MAX_LEVEL + 1];
        FarSelection.Tiles walked = new FarSelection.Tiles() {
            /** The selection asks several things of a tile in a row. */
            private long lastKey = -1L;
            private @Nullable TileMeta lastMeta;

            private @Nullable TileMeta meta(long key) {
                if (key != lastKey) {
                    lastMeta = land.meta(key);
                    lastKey = key;
                }
                return lastMeta;
            }

            @Override
            public boolean present(long key) {
                return land.present(key);
            }

            @Override
            public boolean stored(long key) {
                return meta(key) != null;
            }

            @Override
            public boolean ready(long key) {
                TileMeta meta = meta(key);
                return meta != null && (meta.empty() || walkedMeshes.containsKey(key));
            }

            @Override
            public int lowestY(long key) {
                MeshEntry entry = walkedMeshes.get(key);
                if (entry != null) {
                    return entry.lowestY;
                }
                TileMeta meta = meta(key);
                return meta == null || meta.empty() ? minY : minY + (meta.lowestRow() << TileKey.level(key));
            }

            @Override
            public int highestY(long key) {
                MeshEntry entry = walkedMeshes.get(key);
                if (entry != null) {
                    return entry.highestY;
                }
                TileMeta meta = meta(key);
                return meta == null || meta.empty() ? minY + worldHeight : minY + ((meta.highestRow() + 1) << TileKey.level(key));
            }

            @Override
            public boolean coversWhole(long key) {
                return land.coversWhole(key);
            }

            @Override
            public boolean knownWhole(long key) {
                return land.knownWhole(key);
            }
        };
        selection.select(walked, (minX, minY, minZ, maxX, maxY, maxZ) -> true, cameraX, cameraY, cameraZ, farDistance, levelDistance,
            (key, visible) -> {
                MeshEntry entry = walkedMeshes.get(key);
                if (entry != null && entry.quads != 0) {
                    chosenMeshes.add(entry);
                    distances.add(selection.distance(key));
                }
            },
            (FarSelection.Wanted) (key, next) -> {
                MeshEntry entry = walkedMeshes.get(key);
                if (entry != null) {
                    entry.wantedAt = System.currentTimeMillis();
                }
                TileMeta meta = land.meta(key);
                if (meta == null || meta.empty()) {
                    return;
                }
                double distance = selection.distance(key);
                int level = TileKey.level(key);
                // Tiles to be drawn once all is meshed, not those on the way there.
                if (level == 0 || distance >= (double) levelDistance * (1 << level)) {
                    tilesByLevel[level]++;
                }
                if (walkedWants.add(key) && (entry == null || !entry.current(meta, meshGeneration))) {
                    toMesh.add(new ToMesh(key, distance, walked.lowestY(key), walked.highestY(key), next, entry != null && entry.lacksChunks(meta)));
                }
            });
        filled.fill(chosenMeshes, distances, nearestFirst(distances), before, walkedMeshes);
        return new Choice(cameraX, cameraY, cameraZ, filled, toMesh, unwanted, meshGeneration, selection.standIns(), selection.standInsAwaitingData(),
            selection.nearPendingKeys(), tilesByLevel, startedAt, (System.nanoTime() - started) / 1.0e6);
    }

    /** Places in {@code distances} from the least to the greatest, in the order they came in where those are the same. */
    static int[] nearestFirst(DoubleArrayList distances) {
        int[] order = new int[distances.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        IntArrays.mergeSort(order, (a, b) -> Double.compare(distances.getDouble(a), distances.getDouble(b)));
        return order;
    }

    /**
     * Takes a walk's choice on the render thread: the tiles chosen, but for those whose mesh went
     * meanwhile, the meshes wanted, and the swap fades of tiles taking over or giving up their ground.
     */
    private void applyChoice(Choice made, long now) {
        ChosenTiles tiles = made.tiles();
        nextChosen = chosen;
        chosen = tiles;
        tiles.follow(meshChanges, walkedMeshes, meshes);
        if (allAppear) {
            allAppear = false;
            for (int i = 0; i < tiles.size(); i++) {
                fadeIn(i, now);
            }
        } else {
            for (int i = 0; i < tiles.appeared.size(); i++) {
                fadeIn(tiles.appeared.getInt(i), now);
            }
            for (int i = 0; i < tiles.left.size(); i++) {
                long key = tiles.left.getLong(i);
                MeshEntry entry = fadingOut.containsKey(key) ? null : meshes.get(key);
                if (entry != null && entry.slot() != null) {
                    fadingOut.put(key, now);
                    writeFade(entry, FADE_OUT, now);
                }
            }
        }
        wanted.clear();
        holes = 0;
        for (ToMesh tile : made.toMesh()) {
            want(tile, now, made.cameraX(), made.cameraY(), made.cameraZ());
        }
        if (memoryFit.fit(made.tilesByLevel(), memoryBudget) || made.meshGeneration() != generation.get()) {
            chosenDirty = true;
        }
        standIns = made.standIns();
        standInsAwaitingData = made.standInsAwaitingData();
        // A tile the near terrain covers whole isn't drawn, and is meshed last (MeshOrder): a jump's
        // hold waiting for it ran out its whole time on joining a world (farrejoin135).
        nearPending = 0;
        heldFor.clear();
        for (long key : made.nearPendingKeys()) {
            if (!coveredByNear(key)) {
                nearPending++;
                heldFor.add(key);
            }
        }
        jumpHold.choiceMade(made.startedAt(), nearPending, now);
        submitWanted();
        for (FarGpu.Slot slot : releaseAfterChoosing) {
            gpu.release(slot);
        }
        releaseAfterChoosing.clear();
        evictUnwanted(made.unwanted(), now);
    }

    /** A tile just chosen; it stops fading out, if it was. */
    private void fadeIn(int place, long now) {
        fadingOut.remove(chosen.key(place));
        MeshEntry entry = chosen.entry(place);
        if (entry != null) {
            chosen.fadeUntil(place, now + SWAP_FADE_MILLIS);
            writeFade(entry, FADE_IN, now);
        }
    }

    /**
     * From the camera to the nearest point of a meshed tile's box, as the selection measures it;
     * here on the render thread, as the selection's own walk runs on the chooser's.
     */
    private static double tileDistance(MeshEntry entry, double cameraX, double cameraY, double cameraZ) {
        long key = entry.key;
        int span = TileKey.span(TileKey.level(key));
        double dx = outside(cameraX, TileKey.originX(key), TileKey.originX(key) + span);
        double dy = outside(cameraY, entry.lowestY, entry.highestY);
        double dz = outside(cameraZ, TileKey.originZ(key), TileKey.originZ(key) + span);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double outside(double camera, double low, double high) {
        return camera < low ? low - camera : camera > high ? camera - high : 0.0;
    }

    /** Adds the draws of a tile in view: the face directions that can face the camera. */
    private void draw(MeshEntry entry, boolean fadingTile, double cameraX, double cameraY, double cameraZ,
                      int cameraChunkX, int cameraChunkZ, int radius) {
        long key = entry.key;
        int level = TileKey.level(key);
        int span = TileKey.span(level);
        int originX = TileKey.originX(key);
        int originZ = TileKey.originZ(key);
        int chunkMinX = originX >> 4;
        int chunkMinZ = originZ >> 4;
        int chunkMaxX = (originX + span - 1) >> 4;
        int chunkMaxZ = (originZ + span - 1) >> 4;
        boolean nearSeam = chunkMaxX >= cameraChunkX - radius - 1 && chunkMinX <= cameraChunkX + radius + 1
            && chunkMaxZ >= cameraChunkZ - radius - 1 && chunkMinZ <= cameraChunkZ + radius + 1;
        if (nearSeam && level <= 2 && wholeTileCovered(chunkMinX, chunkMinZ, chunkMaxX, chunkMaxZ)) {
            return;
        }
        int facing = FarSelection.facingDirections(cameraX, cameraY, cameraZ, originX, entry.lowestY, originZ,
            originX + span, entry.highestY, originZ + span);
        // Fading tiles go through the pipeline that can discard, as the seam's do.
        FarDrawList list = nearSeam || fadingTile ? seamDraws : openDraws;
        int page = entry.page();
        int first = entry.firstQuadInPage();
        int[] firstQuad = entry.firstQuad;
        int[] quadCount = entry.quadCount;
        // Outside the tile's rows the camera sees all of its tops or all of its bottoms; inside, only the tops under
        // the eye and the bottoms over it.
        boolean insideRows = cameraY > entry.lowestY && cameraY < entry.highestY && entry.cuts != null;
        directionDraws.begin();
        for (int face = 0; face < 6; face++) {
            if ((facing & 1 << face) == 0 || quadCount[face] == 0) {
                continue;
            }
            if (insideRows && (face == FarQuad.DOWN || face == FarQuad.UP)) {
                entry.cuts.draw(face, cameraY - entry.originY, 1 << level, firstQuad[face], quadCount[face], directionDraws);
            } else {
                directionDraws.add(firstQuad[face], quadCount[face]);
            }
        }
        directionDraws.into(list, page, first);
        boolean cards = quadCount[FarMesh.CARDS] != 0 && cardsShown && tileDistance(entry, cameraX, cameraY, cameraZ) < cardDistance;
        if (cards) {
            cardDraws.add(page, first + firstQuad[FarMesh.CARDS], quadCount[FarMesh.CARDS]);
        }
        if (quadCount[FarMesh.WATER] != 0 && waterShown) {
            waterDraws.add(page, first + firstQuad[FarMesh.WATER], quadCount[FarMesh.WATER]);
        }
        if (quadCount[FarMesh.LIGHTS] != 0 && lightsShown) {
            lightDraws.add(page, first + firstQuad[FarMesh.LIGHTS], quadCount[FarMesh.LIGHTS]);
        }
        animatedSprites.meshDrawn(entry);
        drawnTiles++;
        if (keepQuadsForQa && entry.quadsForQa != null) {
            drawnForQa.add(new FarLand.DrawnTile(key, entry.originY, list == seamDraws, directionDraws.ranges(), cards,
                entry.quadsForQa, entry.firstQuad, entry.quadCount));
        }
    }

    /**
     * The parts of a mesh's direction buckets that are drawn, within its quads. The buckets follow one another, so parts
     * that touch are drawn as one.
     */
    private static final class DirectionDraws implements FacingCuts.Draws {
        private final int[] first = new int[8];
        private final int[] end = new int[8];
        private int parts;

        void begin() {
            parts = 0;
        }

        @Override
        public void add(int firstQuad, int quads) {
            if (parts != 0 && end[parts - 1] == firstQuad) {
                end[parts - 1] += quads;
                return;
            }
            first[parts] = firstQuad;
            end[parts++] = firstQuad + quads;
        }

        void into(FarDrawList list, int page, int meshFirst) {
            for (int part = 0; part < parts; part++) {
                list.add(page, meshFirst + first[part], end[part] - first[part]);
            }
        }

        /** As pairs of first quad and count. */
        int[] ranges() {
            int[] ranges = new int[parts * 2];
            for (int part = 0; part < parts; part++) {
                ranges[part * 2] = first[part];
                ranges[part * 2 + 1] = end[part] - first[part];
            }
            return ranges;
        }
    }

    private final DirectionDraws directionDraws = new DirectionDraws();

    /** For QA: the tiles in this frame's draw lists, nearest first, with their quads (only meshes built while {@link #keepQuadsForQa} was on). */
    List<FarLand.DrawnTile> drawnForQa() {
        return List.copyOf(drawnForQa);
    }

    /** For QA: whether the seam mask has far land wholly gone from this chunk. */
    boolean seamCovered(int chunkX, int chunkZ) {
        return seam.fullyCovered(chunkX, chunkZ);
    }

    private boolean wholeTileCovered(int chunkMinX, int chunkMinZ, int chunkMaxX, int chunkMaxZ) {
        for (int z = chunkMinZ; z <= chunkMaxZ; z++) {
            for (int x = chunkMinX; x <= chunkMaxX; x++) {
                if (!seam.fullyCovered(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Marks a tile's node as fading in or out from now (FarGpu.writeNode). */
    private void writeFade(MeshEntry entry, int fade, long now) {
        long key = entry.key;
        int start = (int) ((now - openedMillis) / 10L) & 0x3FFFFFF;
        gpu.writeNode(entry.slot().node(), TileKey.originX(key), minY, TileKey.originZ(key), TileKey.level(key) | fade << 4 | start << 6);
    }

    /**
     * A tile to be meshed, once its changes have settled. Only noted here; {@link #submitWanted} sends the soonest to the
     * workers, if it still needs it by then.
     */
    private void want(ToMesh tile, long now, double cameraX, double cameraY, double cameraZ) {
        long key = tile.key();
        boolean covered = coveredByNear(key);
        boolean unmeshed = !meshes.containsKey(key);
        // No walk runs while its choice is taken, so the selection still has what that one found.
        boolean hole = !covered && !tile.next() && !jumpHold.holds(now) && (tile.lacksChunks() || unmeshed && selection.bare(key));
        boolean noRoom = now - memoryFullAt < 1000L && unmeshed;
        holes += hole && !noRoom ? 1 : 0;
        if (inFlight.contains(key)) {
            return;
        }
        if (now - changedAt.getOrDefault(key, 0L) < settleMillis(covered, hole, unmeshed && centre.movingFast())) {
            // Its land is still coming in: meshed once the changes settle (still drawn as it was, if it was).
            return;
        }
        if (noRoom) {
            // The video memory budget is full: no new tiles until something is let go.
            return;
        }
        boolean holdWaitsForIt = !covered && tile.distance() < holdReach && jumpHold.holds(now);
        boolean seen = inView(TileKey.originX(key), TileKey.originZ(key), TileKey.span(TileKey.level(key)), tile.lowestY(), tile.highestY(),
            cameraX, cameraY, cameraZ);
        wanted.add(new Wanted(key, MeshOrder.priority(tile.distance(), seen, covered, hole, tile.next(), holdWaitsForIt)));
    }

    /**
     * How long after its last change a tile is meshed. One that leaves a hole doesn't wait, as nothing is drawn there
     * meanwhile; each chunk that comes into it does this once. One under the near terrain waits longest, but not when the
     * player is flying over it and will soon have left it behind with no mesh ({@code passing}).
     */
    static long settleMillis(boolean covered, boolean hole, boolean passing) {
        if (hole) {
            return 0L;
        }
        return covered && !passing ? COVERED_SETTLE_MILLIS : REMESH_SETTLE_MILLIS;
    }

    /** Sorts the wanted meshes, soonest first, and sends the workers as many as they take. */
    private void submitWanted() {
        meshRequests = wanted.size();
        wantedSent = 0;
        wanted.sort((a, b) -> Double.compare(a.priority(), b.priority()));
        topUpMeshes(System.currentTimeMillis());
    }

    /**
     * Every frame, not only when the tiles are chosen again (up to half a second apart): the next
     * of the last walk's wanted meshes, as many as the workers have room for, so they are never
     * left idle while land waits. Up to 1.3.4 they were sent only with a new choice, and on joining
     * a world the workers sat idle much of the time with a thousand tiles waiting.
     */
    private void topUpMeshes(long now) {
        int room = Math.min(MESH_REQUESTS_PER_FRAME, meshesAtOnce(meshThreads, landAwaited(now)) - inFlight.size());
        int meshGeneration = generation.get();
        while (room > 0 && wantedSent < wanted.size()) {
            Wanted next = wanted.get(wantedSent++);
            long key = next.key();
            MeshEntry entry = meshes.get(key);
            TileMeta meta = land.meta(key);
            if (meta == null || meta.empty() || inFlight.contains(key) || entry != null && entry.current(meta, meshGeneration)) {
                continue;
            }
            if (entry == null && now - memoryFullAt < 1000L) {
                // The video memory budget filled since the walk: no new tiles until something is let go.
                continue;
            }
            if (entry != null) {
                entry.stale = false;
            }
            inFlight.add(key);
            meshPool.execute(new MeshTask(key, next.priority(), meshGeneration));
            room--;
        }
    }

    /**
     * Whether the player waits for land: it is held back or missing, or there are many meshes to build, as on opening a
     * world or arriving somewhere. Refining always has some to build, and in fast travel they are left behind before they are done.
     */
    private boolean landAwaited(long now) {
        PredictedLand open = predicted;
        boolean manyMeshes = wanted.size() - wantedSent > MANY_MESHES && !(centre.movingFast() && holdsBack);
        return jumpHold.holds(now) || manyMeshes || open != null && (open.firstFillPending() || open.landMissing());
    }

    /**
     * How many of the workers there are for meshes and predictions together: all while the player waits for land, and
     * otherwise half of them, or as many as refining may have where that is more.
     */
    private int workersNow(FarLandSettings settings, long now) {
        if (landAwaited(now)) {
            return meshThreads;
        }
        int half = Math.max(1, meshThreads / 2);
        return refiningOn(settings) ? Math.max(half, settings.refineImpact.get().workers(meshThreads)) : half;
    }

    /**
     * How many meshes may be with the workers: several each while the player waits for the land, so that none is idle for a
     * frame, and otherwise as many as half of them build, which leaves the rest of the processor to the game.
     */
    static int meshesAtOnce(int workers, boolean awaited) {
        return awaited ? workers * 3 : Math.max(1, workers / 2);
    }

    /** Whether a tile's box can be seen this frame. */
    private boolean inView(int originX, int originZ, int span, int lowestY, int highestY, double cameraX, double cameraY, double cameraZ) {
        float minX = (float) (originX - cameraX);
        float minZ = (float) (originZ - cameraZ);
        return frustum.testAab(minX, (float) (lowestY - cameraY), minZ, minX + span, (float) (highestY - cameraY), minZ + span);
    }

    /** Whether the near terrain draws all of the tile's ground (small tiles only: a large one never is). */
    private boolean coveredByNear(long key) {
        int level = TileKey.level(key);
        if (level > 2) {
            return false;
        }
        int span = TileKey.span(level);
        int originX = TileKey.originX(key);
        int originZ = TileKey.originZ(key);
        return wholeTileCovered(originX >> 4, originZ >> 4, (originX + span - 1) >> 4, (originZ + span - 1) >> 4);
    }

    /** A mesh to build, nearest first. */
    private final class MeshTask extends FarTask {
        private final long key;
        private final int meshGeneration;

        MeshTask(long key, double priority, int meshGeneration) {
            super(priority);
            this.key = key;
            this.meshGeneration = meshGeneration;
        }

        @Override
        public void run() {
            long started = System.nanoTime();
            long[] begun = WorkerCost.begin();
            TileVoxels tile = null;
            try {
                TileMeta meta = land.meta(key);
                tile = meta == null ? null : land.read(key);
                if (tile == null) {
                    results.add(MeshResult.none(key, meshGeneration));
                    return;
                }
                FarMesher mesher = MESHER.get();
                FarMesh mesh = mesher.mesh(tile, outside(key), across(key), looks, skyLight, lightFloorY, grassSides);
                hollows.keep(key, meta.revision(), mesher.edgeHollows(tile, looks, skyLight));
                results.add(new MeshResult(key, meta.revision(), meshGeneration, mesh, tile.minY, meta.chunksKnown(), FacingCuts.of(mesh),
                    AnimatedFarSprites.appearanceIds(mesh)));
                meshesBuilt.incrementAndGet();
            } catch (Throwable failure) {
                meshProblem = failure.toString();
                LightworkMod.LOG.error("Couldn't mesh far terrain tile {}", TileKey.describe(key), failure);
                results.add(MeshResult.none(key, meshGeneration));
            } finally {
                TilePool.giveBack(tile);
                meshMillis.addAndGet((System.nanoTime() - started) / 1_000_000L);
                meshCost.note(begun, 1);
            }
        }
    }

    /** Each worker's own, for its meshes and for the hollows of what it predicts. */
    static final ThreadLocal<FarMesher> MESHER = ThreadLocal.withInitial(FarMesher::new);
    /** Another with each change of the predictions drawn, whose revisions count anew; what still writes the last ones keeps theirs in its own. */
    private volatile HollowsKept hollows = new HollowsKept();

    /** The tops of the columns across each edge, from the neighbours' metas. */
    private EdgeTops outside(long key) {
        int[][] tops = new int[4][];
        tops[EdgeTops.NORTH] = edge(TileKey.neighbour(key, 0, -1), EdgeTops.SOUTH);
        tops[EdgeTops.SOUTH] = edge(TileKey.neighbour(key, 0, 1), EdgeTops.NORTH);
        tops[EdgeTops.WEST] = edge(TileKey.neighbour(key, -1, 0), EdgeTops.EAST);
        tops[EdgeTops.EAST] = edge(TileKey.neighbour(key, 1, 0), EdgeTops.WEST);
        return new EdgeTops(tops);
    }

    private int[] edge(long neighbour, int side) {
        TileMeta meta = land.meta(neighbour);
        return meta == null ? EdgeTops.UNKNOWN.tops()[side] : meta.edges().tops()[side];
    }

    /** The hollows along each edge of the four neighbours, facing the tile (EdgeHollows). */
    private EdgeHollows across(long key) {
        return EdgeHollows.across(hollowsOf(TileKey.neighbour(key, 0, -1)), hollowsOf(TileKey.neighbour(key, 0, 1)),
            hollowsOf(TileKey.neighbour(key, -1, 0)), hollowsOf(TileKey.neighbour(key, 1, 0)));
    }

    /** A tile's edge hollows, null where nothing is stored or it can't be read. Only land from disk and land seen is read for them. */
    private @Nullable EdgeHollows hollowsOf(long key) {
        TileMeta meta = land.meta(key);
        if (meta == null) {
            return null;
        }
        EdgeHollows known = hollows.get(key, meta.revision());
        if (known != null) {
            return known;
        }
        long[] begun = WorkerCost.begin();
        TileVoxels tile = null;
        try {
            tile = land.read(key);
            if (tile == null) {
                return null;
            }
            EdgeHollows found = MESHER.get().edgeHollows(tile, looks, skyLight);
            hollows.keep(key, meta.revision(), found);
            return found;
        } catch (IOException unreadable) {
            return null;
        } finally {
            TilePool.giveBack(tile);
            hollowsReadCost.note(begun, 1);
        }
    }

    /** The block atlas was stitched again: sprites moved, models were made again. Everything is meshed again. */
    void atlasStitched() {
        atlasGeneration++;
        listsValid = false;
        looks.reset();
        generation.incrementAndGet();
    }

    /** Draws this frame's far terrain into the main target (before translucent terrain). */
    void draw(RenderTarget mainTarget, FarLandPass pass, CameraView camera, NearTerrain near) {
        if (openDraws.isEmpty() && seamDraws.isEmpty() && cardDraws.isEmpty()) {
            return;
        }
        long started = frameWork.begin();
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        GpuBuffer appearanceTable = gpu.appearances(appearances, atlas, atlasGeneration);
        markAnimatedSprites(atlas);
        pass.uploadSeam(seam);
        pass.draw(mainTarget, gpu, appearanceTable, openDraws, seamDraws, cardDraws, camera.drawViewProjection(),
            (System.currentTimeMillis() - openedMillis) / 10.0f,
            (int) Math.floor(camera.x()) >> 4, (int) Math.floor(camera.z()) >> 4, near.renderDistanceChunks());
        frameWork.note(FrameWork.Part.DRAWING, started);
    }

    /** With Sodium, the animated sprites of what far land draws this frame keep moving (AnimatedFarSprites); once a frame. */
    private void markAnimatedSprites(TextureAtlas atlas) {
        if (!spritesMarkedThisFrame && AnimatedFarSprites.wanted()) {
            spritesMarkedThisFrame = true;
            animatedSprites.markDrawn(appearances, atlas);
        }
    }

    /** Whether this frame has far water to draw, which reads the scene copy. */
    boolean drawsWater() {
        return !waterDraws.isEmpty();
    }

    /** Draws this frame's far water over the copied scene, just before translucent terrain. */
    void drawWater(RenderTarget mainTarget, FarLandPass pass, CameraView camera, NearTerrain near, boolean plainWater) {
        if (!waterDraws.isEmpty()) {
            drawOverScene(mainTarget, pass, camera, near, waterDraws, plainWater ? FarLandPass.WATER_PLAIN : FarLandPass.WATER);
        }
    }

    /** Then the lights, and the beacons' beams from where the game's own stop out to {@code farDistance}. */
    void drawLights(RenderTarget mainTarget, FarLandPass pass, FarBeams beams, CameraView camera, NearTerrain near, float farDistance) {
        if (!lightDraws.isEmpty()) {
            drawOverScene(mainTarget, pass, camera, near, lightDraws, FarLandPass.LIGHTS);
        }
        // The game draws a beam as far across from the camera as its effective render distance (BeaconRenderer).
        float nearBeams = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0f;
        beams.draw(mainTarget, storage.beacons(), camera.drawViewProjection(), nearBeams, farDistance);
    }

    private void drawOverScene(RenderTarget mainTarget, FarLandPass pass, CameraView camera, NearTerrain near, FarDrawList draws,
                               RenderPipeline pipeline) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        GpuBuffer appearanceTable = gpu.appearances(appearances, atlas, atlasGeneration);
        markAnimatedSprites(atlas);
        pass.uploadSeam(seam);
        pass.drawOverScene(mainTarget, gpu, appearanceTable, draws, pipeline, camera.drawViewProjection(),
            (System.currentTimeMillis() - openedMillis) / 10.0f,
            (int) Math.floor(camera.x()) >> 4, (int) Math.floor(camera.z()) >> 4, near.renderDistanceChunks());
    }

    // --- Status ---

    String problem() {
        String problem = storage.problem();
        return problem != null ? problem : meshProblem;
    }

    long diskBytes() {
        return store.diskBytes();
    }

    long videoMemoryBytes() {
        return gpu.reservedBytes();
    }

    int tiles() {
        return store.tileCount();
    }

    /**
     * For the progress display (FarProgress): meshes the last walk wanted that aren't built yet,
     * those being built included. None while the video memory budget has just been found full:
     * then the same tiles are tried again and again without far land growing, which isn't progress.
     */
    int meshesToGo() {
        if (System.currentTimeMillis() - memoryFullAt < 2000L) {
            return 0;
        }
        return inFlight.size() + Math.max(0, wanted.size() - wantedSent);
    }

    long meshesBuilt() {
        return meshesBuilt.get();
    }

    /** The world's saved chunks being read into far land, null when not (single player only). */
    @Nullable SavedLand savedLand() {
        return savedLand;
    }

    /** Readings for QA and the status line. */
    /**
     * Once a frame in single player: reads the world's own saved chunks into far land
     * (SavedLand), following the camera, while {@code on}; off, or without the integrated server's
     * level, it stops. It starts once a session.
     */
    void readSavedLand(@Nullable ServerLevel level, boolean on, double cameraX, double cameraZ, float farDistance) {
        if (!on || level == null) {
            SavedLand reading = savedLand;
            if (reading != null) {
                savedLand = null;
                reading.close();
                savedLandStarted = false;
            }
            return;
        }
        if (!savedLandStarted) {
            savedLandStarted = true;
            savedLand = SavedLand.start(level, store, storage, workPause);
        }
        SavedLand reading = savedLand;
        if (reading != null) {
            reading.follow(cameraX, cameraZ, farDistance);
        }
    }

    /** For QA: the readings of {@link FrameWork} start again. */
    void resetFrameWork() {
        frameWork.reset();
    }

    Map<String, Object> describe() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("world", world.key());
        state.put("dimension", world.dimension());
        state.put("folder", store.folder().toString());
        state.put("opened", storage.opened());
        state.put("tiles", store.tileCount());
        for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
            state.put("tilesL" + level, store.tileCount(level));
        }
        state.put("chunksStored", storage.chunksStored());
        state.put("chunksUnchanged", storage.chunksUnchanged());
        state.put("coarseBuilt", storage.coarseBuilt());
        state.put("storeMillis", storage.storeMillis());
        state.put("storeQueue", storage.queued());
        state.put("copiesHeldTicks", copiesHeldTicks);
        state.put("mostCopiesAtOnce", mostCopiesAtOnce);
        state.put("heldUpMillis", heldUpNanos / 1.0e6);
        state.put("uploadedBytes", uploadedBytes);
        state.put("frameWork", frameWork.describe());
        state.put("buildCentre", Math.round(centre.x()) + " " + Math.round(centre.z()));
        state.put("movingFast", centre.movingFast());
        state.put("workers", meshPool.getMaximumPoolSize());
        state.put("coarseDue", storage.coarseDue());
        state.put("copiesDue", copyDue.size());
        SavedLand reading = savedLand;
        if (reading != null) {
            state.put("savedLand", reading.describe());
        }
        state.put("meshes", meshes.size());
        state.put("meshesBuilt", meshesBuilt.get());
        state.put("tilesMeshed", meshedTiles.size());
        state.put("meshesPerTile", meshedTiles.isEmpty() ? 0.0 : meshesBuilt.get() / (double) meshedTiles.size());
        state.put("meshesWanted", meshRequests);
        state.put("holes", holes);
        state.put("standIns", standIns);
        state.put("standInsAwaitingData", standInsAwaitingData);
        state.put("standInTiles", describeStandIns());
        state.put("jumpHeld", jumpHold.holds(System.currentTimeMillis()));
        state.put("jumpHeldMillis", jumpHold.lastHeldMillis());
        state.put("jumpHoldTimedOut", jumpHold.lastTimedOut());
        state.put("nearPending", nearPending);
        state.put("nearPendingTiles", describeHeldFor());
        state.put("beams", storage.beacons().size());
        state.put("meshMillis", meshMillis.get());
        meshCost.describe(state, "mesh");
        hollowsReadCost.describe(state, "hollowsRead");
        state.put("meshesInFlight", inFlight.size());
        state.put("chosenTiles", chosen.size());
        state.put("drawnTiles", drawnTiles);
        state.put("drawCalls", openDraws.draws() + seamDraws.draws() + cardDraws.draws() + waterDraws.draws());
        state.put("drawnQuads", openDraws.quads() + seamDraws.quads() + cardDraws.quads() + waterDraws.quads());
        state.put("seamDraws", seamDraws.draws());
        state.put("cardQuads", cardDraws.quads());
        state.put("waterQuads", waterDraws.quads());
        state.put("lightPoints", lightDraws.quads());
        state.putAll(seamCounts());
        state.put("quadBytes", gpu.usedBytes());
        state.put("videoMemoryBytes", gpu.reservedBytes());
        state.put("pages", gpu.openPages());
        state.put("appearances", gpu.appearanceCount());
        state.put("animatedSprites", animatedSprites.describe());
        state.put("memoryFull", memoryFull);
        state.put("memoryBudget", memoryBudget);
        state.put("memoryShare", memoryFit.share());
        state.put("pictureShare", pictureShare);
        state.put("chosenLevelDistance", chosenLevelDistance);
        state.put("meshesLetGo", meshesLetGo);
        state.put("diskBytes", store.diskBytes());
        state.put("heldBytes", store.heldBytes());
        state.put("firstDrawnSeconds", firstDrawnAt == 0 ? -1.0 : (firstDrawnAt - openedAt) / 1.0e9);
        state.put("settledSeconds", settledAt == 0 ? -1.0 : (settledAt - openedAt) / 1.0e9);
        state.put("completeSeconds", completeAt == 0 ? -1.0 : (completeAt - openedAt) / 1.0e9);
        state.put("problem", problem());
        state.put("showsPredictions", land.showsPredictions());
        PredictedLand guessing = predicted;
        if (guessing != null) {
            state.put("predicted", guessing.describe());
        }
        return state;
    }

    /**
     * For QA: how far land reaches in eight directions from the camera (FillShape), in the land
     * stored (visited and predicted together, as drawn), the predicted land alone, and the tiles
     * chosen to draw this frame.
     */
    Map<String, Object> shape(double cameraX, double cameraZ, float farDistance, float reach, float levelDistance) {
        Map<String, Object> shape = new LinkedHashMap<>();
        shape.put("stored", describeShape(FillShape.measure(key -> land.meta(key) != null, cameraX, cameraZ, farDistance, levelDistance)));
        PredictedLand guessing = predicted;
        if (guessing != null) {
            shape.put("predicted", describeShape(FillShape.measure(guessing::storedOrSeen, cameraX, cameraZ, Math.max(reach, farDistance), levelDistance)));
        }
        it.unimi.dsi.fastutil.longs.LongOpenHashSet drawn = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(chosen.size());
        for (int i = 0; i < chosen.size(); i++) {
            drawn.add(chosen.key(i));
        }
        shape.put("drawn", describeShape(FillShape.measure(drawn::contains, cameraX, cameraZ, farDistance, levelDistance)));
        return shape;
    }

    private static Map<String, Object> describeShape(FillShape.Reading reading) {
        Map<String, Object> described = new LinkedHashMap<>();
        described.put("reach", java.util.Arrays.stream(reading.reach()).boxed().toList());
        described.put("reachSpread", reading.reachSpread());
        described.put("detail", java.util.Arrays.stream(reading.detail()).boxed().toList());
        described.put("detailSpread", reading.detailSpread());
        return described;
    }

    /** For QA: every stored tile's revision, visited and predicted, to tell land kept from land lost or written again. */
    Map<String, Map<Long, Long>> revisions() {
        Map<String, Map<Long, Long>> revisions = new LinkedHashMap<>();
        revisions.put("visited", store.revisions());
        PredictedLand guessing = predicted;
        if (guessing != null) {
            revisions.put("predicted", guessing.revisions());
        }
        return revisions;
    }

    /**
     * The seam over the square of chunks round the camera it follows: how many chunks that is, and
     * in how many far land and far water are wholly gone.
     */
    private Map<String, Object> seamCounts() {
        int land = 0;
        int water = 0;
        int radius = Math.max(seamRadius, 0);
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                land += seam.fullyCovered(seamCentreX + dx, seamCentreZ + dz) ? 1 : 0;
                water += seam.waterCovered(seamCentreX + dx, seamCentreZ + dz) ? 1 : 0;
            }
        }
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("seamChunks", (radius * 2 + 1) * (radius * 2 + 1));
        counts.put("seamLandCovered", land);
        counts.put("seamWaterCovered", water);
        return counts;
    }

    /**
     * For QA: the seam over the square round the camera, a row of characters per chunk row from
     * north to south. '.' the chunk isn't loaded, ' ' the near renderer's rule leaves it out, 't'
     * its top section isn't drawn yet, 'w' far water is gone but far land stays, 'L' both are gone,
     * and in lower case the same while still fading.
     */
    List<String> seamPicture(NearTerrain near, ClientLevel level, CameraView camera) {
        List<String> rows = new ArrayList<>();
        int radius = near.renderDistanceChunks();
        int centreX = (int) Math.floor(camera.x()) >> 4;
        int centreZ = (int) Math.floor(camera.z()) >> 4;
        for (int dz = -radius; dz <= radius; dz++) {
            StringBuilder row = new StringBuilder();
            for (int dx = -radius; dx <= radius; dx++) {
                int chunkX = centreX + dx;
                int chunkZ = centreZ + dz;
                char mark;
                if (level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) == null) {
                    mark = '.';
                } else if (!nearDrawsChunk(nearReach(near, radius), camera, chunkX, chunkZ, radius)) {
                    mark = ' ';
                } else if (seam.fullyCovered(chunkX, chunkZ)) {
                    mark = 'L';
                } else if (seam.value(chunkX, chunkZ) > 0) {
                    mark = 'l';
                } else if (seam.waterCovered(chunkX, chunkZ)) {
                    mark = 'w';
                } else if (seam.waterValue(chunkX, chunkZ) > 0) {
                    mark = 'v';
                } else {
                    mark = 't';
                }
                row.append(dx == 0 && dz == 0 ? '@' : mark);
            }
            rows.add(row.toString());
        }
        return rows;
    }

    /**
     * For QA: the chunks within {@code reach} blocks that nothing is drawn for, neither by the near renderer nor by far land,
     * sorted by what is known of them: "unmeshed" has land of its own, "under coarse" only a coarser tile has it, "unknown"
     * nothing is stored. "hidden" are those far land stepped aside for while the near renderer doesn't draw them. Of the
     * chunks the near renderer does draw, "part hidden" have a part of their surface missing with far land gone as well, and
     * "over near land" have far land drawn too, as all those at the render distance's edge.
     */
    Map<String, List<Long>> undrawnForQa(NearTerrain near, ClientLevel level, CameraView camera, int reach) {
        LongOpenHashSet drawn = new LongOpenHashSet(chosen.size());
        for (int i = 0; i < chosen.size(); i++) {
            if (chosen.entry(i) != null) {
                drawn.add(chosen.key(i));
            }
        }
        Map<String, List<Long>> undrawn = new LinkedHashMap<>();
        for (String kind : List.of("hidden", "unmeshed", "under coarse", "unknown", "part hidden", "over near land")) {
            undrawn.put(kind, new ArrayList<>());
        }
        int radius = near.renderDistanceChunks();
        NearReach nearReach = nearReach(near, radius);
        int centreX = (int) Math.floor(camera.x()) >> 4;
        int centreZ = (int) Math.floor(camera.z()) >> 4;
        for (int dz = -reach >> 4; dz <= reach >> 4; dz++) {
            for (int dx = -reach >> 4; dx <= reach >> 4; dx++) {
                int chunkX = centreX + dx;
                int chunkZ = centreZ + dz;
                if (drawnByNear(near, nearReach, level, camera, chunkX, chunkZ, radius)) {
                    if (!seam.fullyCovered(chunkX, chunkZ)) {
                        undrawn.get("over near land").add(chunkKey(chunkX, chunkZ));
                    } else if (surfaceMissing(section -> nearDrawsSection(nearReach, camera, chunkX, section, chunkZ, radius)
                            && near.sectionDrawn(chunkX, section, chunkZ), surface(level, chunkX, chunkZ), level, camera)) {
                        undrawn.get("part hidden").add(chunkKey(chunkX, chunkZ));
                    }
                    continue;
                }
                boolean known = false;
                boolean coarse = false;
                boolean shown = false;
                for (int tileLevel = 0; tileLevel <= TileKey.MAX_LEVEL; tileLevel++) {
                    int chunks = 2 << tileLevel;
                    long key = TileKey.of(tileLevel, Math.floorDiv(chunkX, chunks), Math.floorDiv(chunkZ, chunks));
                    TileMeta meta = land.meta(key);
                    if (meta == null) {
                        continue;
                    }
                    boolean here = tileLevel > 0 ? land.coversWhole(key) : land.coversWhole(key) || knowsChunk(meta, chunkX, chunkZ);
                    known |= here && tileLevel == 0;
                    coarse |= here && tileLevel > 0;
                    shown |= drawn.contains(key) && (here || tileLevel > 0) || here && meta.empty();
                }
                if (seam.fullyCovered(chunkX, chunkZ)) {
                    undrawn.get("hidden").add(chunkKey(chunkX, chunkZ));
                } else if (!shown) {
                    undrawn.get(known ? "unmeshed" : coarse ? "under coarse" : "unknown").add(chunkKey(chunkX, chunkZ));
                }
            }
        }
        return undrawn;
    }

    private boolean drawnByNear(NearTerrain near, NearReach reach, ClientLevel level, CameraView camera, int chunkX, int chunkZ, int radius) {
        if (!nearDrawsChunk(reach, camera, chunkX, chunkZ, radius)) {
            return false;
        }
        ColumnFacts facts = columnFacts(level, chunkX, chunkZ);
        return facts != null && nearDrawsSection(reach, camera, chunkX, facts.topSection(), chunkZ, radius)
            && near.sectionDrawn(chunkX, facts.topSection(), chunkZ);
    }

    /** Whether a level-0 tile has this one of its four chunks, which has columns along two of its edges. */
    private static boolean knowsChunk(TileMeta meta, int chunkX, int chunkZ) {
        int edge = (chunkZ & 1) == 0 ? EdgeTops.NORTH : EdgeTops.SOUTH;
        return meta.edges().top(edge, (chunkX & 1) * 16 + 8) != TileVoxels.UNKNOWN_TOP;
    }

    /** For QA ({@link FarLand#columnForQa}): per level what is stored, the light over the top and in the mesh, and what is drawn. */
    List<String> columnForQa(int x, int z) {
        List<String> levels = new ArrayList<>();
        levels.add("seam " + seam.value(x >> 4, z >> 4));
        for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
            int span = TileKey.span(level);
            long key = TileKey.of(level, Math.floorDiv(x, span), Math.floorDiv(z, span));
            TileMeta meta = land.meta(key);
            if (meta == null) {
                levels.add(level + (land.present(key) ? " only finer" : " nothing"));
                continue;
            }
            StringBuilder line = new StringBuilder().append(level).append(store.meta(key) != null ? " seen" : "").append(land.coversWhole(key) ? " predicted" : "");
            MeshEntry entry = meshes.get(key);
            line.append(entry == null ? " unmeshed" : entry.revision == meta.revision() ? " meshed" : " meshed before");
            line.append(chosen.contains(key) ? " chosen" : "").append(fadingOut.containsKey(key) ? " fading out" : "").append(inFlight.contains(key) ? " in flight" : "");
            if (entry != null) {
                line.append(" y ").append(entry.lowestY).append(" to ").append(entry.highestY).append(" quads ").append(java.util.Arrays.toString(entry.quadCount));
            }
            try {
                TileVoxels tile = land.read(key);
                int column = TileVoxels.column(x - TileKey.originX(key) >> level, z - TileKey.originZ(key) >> level);
                int top = tile.height - 1;
                while (top > 0 && tile.states[column + top * TileVoxels.COLUMNS] == 0) {
                    top--;
                }
                int over = column + Math.min(tile.height - 1, top + 1) * TileVoxels.COLUMNS;
                line.append(" top ").append(minY + (top << level)).append(" light over it ").append(tile.light[over] & 0xFF);
            } catch (IOException unreadable) {
                line.append(" unreadable");
            }
            levels.add(line.toString());
        }
        return levels;
    }

    /** For QA: the first few tiles a jump's hold waits for, with what each of their children lacks. */
    private List<String> describeHeldFor() {
        return describeWaiting(heldFor);
    }

    /** For QA: the first few tiles drawn coarser than their distance asks for, in the same way. */
    private List<String> describeStandIns() {
        LongArrayList coarse = new LongArrayList();
        for (int i = 0; i < chosen.size(); i++) {
            long key = chosen.key(i);
            if (TileKey.level(key) > 0 && chosen.distance(i) < (double) chosenLevelDistance * (1 << TileKey.level(key))) {
                coarse.add(key);
            }
        }
        return describeWaiting(coarse);
    }

    private List<String> describeWaiting(LongArrayList keys) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < keys.size() && i < 8; i++) {
            long key = keys.getLong(i);
            StringBuilder line = new StringBuilder(TileKey.describe(key));
            line.append(meshes.containsKey(key) ? " meshed" : " unmeshed").append(land.coversWhole(key) ? " whole" : "");
            if (TileKey.level(key) > 0) {
                for (int quadrant = 0; quadrant < 4; quadrant++) {
                    long child = TileKey.child(key, quadrant);
                    TileMeta meta = land.meta(child);
                    line.append(" | ").append(!land.present(child) ? "absent" : meta == null ? "unstored" : meta.empty() ? "empty"
                        : meshes.containsKey(child) ? "meshed" : inFlight.contains(child) ? "inflight" : "waiting");
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /** Deletes what is stored for this dimension when the session closes (Clear far terrain). */
    void deleteOnClose() {
        deleteOnClose = true;
    }

    @Override
    public void close() {
        SavedLand reading = savedLand;
        if (reading != null) {
            savedLand = null;
            reading.close();
        }
        storage.stop();
        PredictedLand guessing = predicted;
        if (guessing != null) {
            guessing.stop();
        }
        // Tasks not started are dropped (meshes and predictions are made again next time; nothing
        // in them is stored yet). Those running are let finish, not interrupted: an interrupt
        // closes the file a task is reading and loses what it was about to write.
        meshPool.getQueue().clear();
        workPause.resume();
        meshPool.shutdown();
        chooser.shutdownNow();
        try {
            storageThread.join(10_000L);
            if (!meshPool.awaitTermination(CLOSE_WAIT_SECONDS, TimeUnit.SECONDS)) {
                LightworkMod.LOG.warn("Far terrain's workers were still busy as it closed");
            }
            if (!closer.finish(CLOSE_WAIT_SECONDS)) {
                LightworkMod.LOG.warn("Far terrain was still closing earlier predictions as it closed");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        if (guessing != null) {
            guessing.close();
        }
        if (deleteOnClose) {
            try {
                store.delete();
            } catch (IOException failure) {
                LightworkMod.LOG.error("Couldn't delete far terrain in {}", store.folder(), failure);
            }
        }
        TilePool.clear();
        gpu.close();
        openDraws.close();
        seamDraws.close();
        cardDraws.close();
        waterDraws.close();
        lightDraws.close();
        meshes.clear();
        results.clear();
    }
}
