package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.api.LightworkMod;
import com.thenathe.lightwork.farterrain.seed.CellRoads;
import com.thenathe.lightwork.farterrain.seed.RoadLookup;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The planned roads and village streets a prediction knows, and the asking for them
 * (docs/FAR-TERRAIN.md, "Roads and village paths").
 *
 * <p>Nothing here ever waits for an answer. The planner asks the {@link RoadSource} for the cells
 * round the point land is built round, nearest first and a few at a time; a worker that makes a
 * tile takes what is known of its cell ({@link #roads}) and makes the tile without roads where
 * nothing is known yet. When a cell's answer comes, the tiles it has a road or a street on are
 * made once more: those stored from before the roads were asked, and those made this session
 * while the answer was out.
 *
 * <p>{@code roads-applied.bin} beside the prediction says which stored tiles show a road or a
 * street, and a number for the roads they were made with ({@link CellRoads#shape}). A later session
 * asks again (the answers are needed for the tiles still to make, and cost Milestones little once
 * planned) but makes a cell's tiles again only where the answer is another one. Where nothing plans
 * roads any more, or the row is off, those tiles are made again without them. All other tiles, and
 * land that was visited, are left alone.
 *
 * <p>Kept in memory: the cells within reach, each with only its own stretch of each road, at most
 * {@link #MOST_CELLS}; the ones furthest from the player go first. What the file holds is kept whole,
 * some 40 bytes for each cell that has a road.
 */
final class PredictedRoads implements RoadLookup {
    /** The tiles of the prediction, as far as roads need them. */
    interface Tiles {
        /** A tile to make again if it is stored; true if it is and will be. */
        boolean again(long key);

        /** Whether a tile is still to be made again. */
        boolean waits(long key);
    }

    /**
     * What the stored tiles of a cell show.
     *
     * @param shape    of the roads they were made with
     * @param tiles    those with a road or a street on them, a bit each ({@link #bit})
     * @param finished whether all of them were made with just these roads; if not, some may still show others, or none
     */
    private record Drawn(long shape, BitSet tiles, boolean finished) {
        Drawn unfinished() {
            return finished ? new Drawn(shape, tiles, false) : this;
        }
    }

    /** Tiles being made again for a cell, and what it shows once they all are: null for nothing. */
    private record Settling(long[] keys, @Nullable Drawn then) {
    }

    /** How far out roads are asked for and drawn, whatever the Distance: further out they are under a pixel wide. */
    static final int REACH_BLOCKS = 4096;
    /** Cells asked for at once: Milestones plans a road in 0.3 to 1.2 s of one of its own threads. */
    private static final int ASKED_AT_ONCE = 8;
    private static final int MOST_CELLS = 4096;
    private static final long STEP_MILLIS = 500L;
    /** Blocks beside a road's middle line that a road changes: its banks. */
    private static final int BESIDE = 9;
    private static final int FILE_FORMAT = 2;
    /** The tiles of a cell at the levels that show roads: 64, 16, 4 and 1. */
    private static final int TILES_A_CELL = 85;
    /** After a failed answer a cell is asked again, this long after the first, twice as long after each further one. */
    private static final long FIRST_RETRY_MILLIS = 30_000L;
    private static final long LAST_RETRY_MILLIS = 600_000L;

    private final Path file;
    private final @Nullable RoadSource source;
    private final BooleanSupplier switchedOn;
    private final Tiles tiles;
    private final ConcurrentHashMap<Long, CellRoads> known = new ConcurrentHashMap<>();
    private final Set<Long> asked = ConcurrentHashMap.newKeySet();
    /** Cells with tiles that show a road or a street, or may: what the file holds. */
    private final ConcurrentHashMap<Long, Drawn> drawn = new ConcurrentHashMap<>();
    /** Cells whose answer failed: when to ask again, and how long was waited before that. */
    private final ConcurrentHashMap<Long, long[]> retries = new ConcurrentHashMap<>();
    /** Tiles made while their cell's roads weren't known, by cell. */
    private final ConcurrentHashMap<Long, Set<Long>> madeWithout = new ConcurrentHashMap<>();
    /** Tiles whose making began before their cell's answer and that a road crosses: made again once written. */
    private final Set<Long> late = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<Long, Settling> unsettled = new ConcurrentHashMap<>();
    private final AtomicBoolean stepping = new AtomicBoolean();
    private final AtomicLong cellsAnswered = new AtomicLong();
    private final AtomicLong cellsWithRoads = new AtomicLong();
    private final AtomicLong tilesAgain = new AtomicLong();
    private volatile boolean active;
    private volatile boolean refused;
    private volatile boolean failureSaid;
    private volatile boolean dirty;
    private boolean loaded;
    private boolean started;
    private volatile long clock;
    private volatile double centreX;
    private volatile double centreZ;
    private volatile float reach;
    private long lastStep;
    private long scannedCell = Long.MIN_VALUE;
    private float scannedReach;

    PredictedRoads(Path folder, @Nullable RoadSource source, BooleanSupplier switchedOn, Tiles tiles) {
        this.file = folder.resolve("roads-applied.bin");
        this.source = source;
        this.switchedOn = switchedOn;
        this.tiles = tiles;
    }

    /** How far out roads are asked for: as far as land is drawn at the levels that show them, and never past {@link #REACH_BLOCKS}. */
    static float reach(float farDistance, float levelDistance) {
        return Math.min(REACH_BLOCKS, Math.min(farDistance, levelDistance * (2 << CellRoads.MAX_LEVEL)));
    }

    /**
     * Once a frame, from the render thread: every half second has the planner's thread ask for the
     * cells round the build centre that aren't known yet. Does nothing, and costs a comparison,
     * where nothing plans roads.
     */
    void step(double centreX, double centreZ, float reach, long now, Executor planner) {
        if (source == null) {
            return;
        }
        this.centreX = centreX;
        this.centreZ = centreZ;
        this.reach = reach;
        this.clock = now;
        if (now - lastStep < STEP_MILLIS || !stepping.compareAndSet(false, true)) {
            return;
        }
        lastStep = now;
        boolean on = switchedOn.getAsBoolean();
        try {
            planner.execute(() -> {
                try {
                    load();
                    if (on != active || !started) {
                        started = true;
                        switchTo(on);
                    }
                    if (on && !refused) {
                        askRound(centreX, centreZ, reach);
                    }
                } catch (RuntimeException failure) {
                    LightworkMod.LOG.error("Far terrain: asking for planned roads failed", failure);
                } finally {
                    stepping.set(false);
                }
            });
        } catch (RejectedExecutionException closing) {
            stepping.set(false);
        }
    }

    @Override
    public @Nullable CellRoads roads(long tileKey) {
        int level = TileKey.level(tileKey);
        if (level > CellRoads.MAX_LEVEL) {
            return null;
        }
        int cellX = CellRoads.cellOf(TileKey.originX(tileKey));
        int cellZ = CellRoads.cellOf(TileKey.originZ(tileKey));
        long cell = CellRoads.key(cellX, cellZ);
        if (!active) {
            madeWithoutRoads(cell);
            return null;
        }
        CellRoads roads = known.get(cell);
        if (roads == null) {
            if (!withinReach(cellX, cellZ)) {
                // Not asked for out there.
                madeWithoutRoads(cell);
                return null;
            }
            madeWithout.computeIfAbsent(cell, ignored -> ConcurrentHashMap.newKeySet()).add(tileKey);
            // The answer may have come between the two.
            roads = known.get(cell);
            if (roads == null) {
                return null;
            }
        }
        late.remove(tileKey);
        return roads;
    }

    /** A tile is made without roads in a cell that may have some: they are put on its tiles again once it is answered. */
    private void madeWithoutRoads(long cell) {
        if (drawn.isEmpty()) {
            return;
        }
        Drawn before = drawn.get(cell);
        if (before != null && before.finished() && drawn.replace(cell, before, before.unfinished())) {
            dirty = true;
        }
    }

    /** Whether a tile just written was begun before its cell's roads were known and is crossed by one: it is then made again. */
    boolean madeTooEarly(long tileKey) {
        return !late.isEmpty() && late.remove(tileKey);
    }

    private boolean withinReach(int cellX, int cellZ) {
        double dx = (cellX + 0.5) * CellRoads.CELL - centreX;
        double dz = (cellZ + 0.5) * CellRoads.CELL - centreZ;
        double limit = reach + CellRoads.CELL;
        return dx * dx + dz * dz <= limit * limit;
    }

    private void askRound(double centreX, double centreZ, float reach) {
        int middleX = CellRoads.cellOf((int) Math.floor(centreX));
        int middleZ = CellRoads.cellOf((int) Math.floor(centreZ));
        long middle = CellRoads.key(middleX, middleZ);
        if (middle == scannedCell && reach == scannedReach && asked.isEmpty()) {
            // Everything round here was known at the last look, and nothing has been dropped since.
            return;
        }
        int cells = (int) Math.ceil(reach / CellRoads.CELL) + 1;
        List<long[]> wanted = new ArrayList<>();
        boolean anyFailed = false;
        for (int cellZ = middleZ - cells; cellZ <= middleZ + cells; cellZ++) {
            for (int cellX = middleX - cells; cellX <= middleX + cells; cellX++) {
                long cell = CellRoads.key(cellX, cellZ);
                if (known.containsKey(cell) || asked.contains(cell) || !withinReach(cellX, cellZ)) {
                    continue;
                }
                long[] retry = retries.get(cell);
                if (retry != null && clock < retry[0]) {
                    anyFailed = true;
                    continue;
                }
                double dx = (cellX + 0.5) * CellRoads.CELL - centreX;
                double dz = (cellZ + 0.5) * CellRoads.CELL - centreZ;
                wanted.add(new long[] {cell, (long) (dx * dx + dz * dz)});
            }
        }
        if (wanted.isEmpty() && asked.isEmpty() && !anyFailed) {
            scannedCell = middle;
            scannedReach = reach;
            forgetFarCells(centreX, centreZ, reach);
            return;
        }
        scannedCell = Long.MIN_VALUE;
        wanted.sort((a, b) -> Long.compare(a[1], b[1]));
        for (long[] next : wanted) {
            if (asked.size() >= ASKED_AT_ONCE || refused) {
                break;
            }
            ask(next[0]);
        }
    }

    private void ask(long cell) {
        asked.add(cell);
        CompletableFuture<CellRoads> answer;
        try {
            answer = source.ask(CellRoads.cellX(cell), CellRoads.cellZ(cell));
        } catch (RuntimeException | LinkageError failure) {
            failed(cell, failure);
            asked.remove(cell);
            return;
        }
        answer.whenComplete((roads, failure) -> {
            try {
                if (failure != null || roads == null) {
                    failed(cell, failure);
                } else {
                    retries.remove(cell);
                    answered(cell, roads);
                }
            } catch (RuntimeException unexpected) {
                known.remove(cell);
                failed(cell, unexpected);
            } finally {
                asked.remove(cell);
            }
        });
    }

    /**
     * A cell wasn't answered: it is asked again later, and its land has no roads until then. Only a
     * source whose classes aren't the expected ones (an older Milestones) isn't asked again at all.
     */
    private void failed(long cell, @Nullable Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
        if (cause instanceof LinkageError) {
            if (!refused) {
                refused = true;
                LightworkMod.LOG.warn("Far terrain: this Milestones can't be asked for its planned roads, so predicted land shows none that aren't there yet", cause);
            }
            return;
        }
        long[] before = retries.get(cell);
        long wait = before == null ? FIRST_RETRY_MILLIS : Math.min(LAST_RETRY_MILLIS, before[1] * 2);
        retries.put(cell, new long[] {clock + wait, wait});
        if (!failureSaid) {
            failureSaid = true;
            LightworkMod.LOG.warn("Far terrain: the planned roads of a piece of land couldn't be told; they are asked for again later", cause);
        }
    }

    /** A cell's answer, on whichever thread brings it. */
    void answered(long cell, CellRoads roads) {
        if (!active) {
            return;
        }
        cellsAnswered.incrementAndGet();
        known.put(cell, roads);
        Set<Long> without = madeWithout.remove(cell);
        Drawn before = drawn.get(cell);
        if (roads.isEmpty()) {
            if (before != null) {
                takeOff(cell, before);
            }
            return;
        }
        cellsWithRoads.incrementAndGet();
        long shape = roads.shape();
        boolean everyTile = before == null || !before.finished() || before.shape() != shape;
        LongSet touched = touched(roads);
        BitSet showing = new BitSet(TILES_A_CELL);
        LongOpenHashSet again = new LongOpenHashSet();
        for (long key : touched) {
            int bit = bit(cell, key);
            if (bit >= 0) {
                showing.set(bit);
            }
            boolean early = without != null && (without.contains(key)
                // A level-1 tile's children are made with it, from the one question.
                || TileKey.level(key) == 0 && without.contains(TileKey.parent(key)));
            if (early) {
                late.add(key);
            }
            if (everyTile || early) {
                again.add(key);
            }
        }
        BitSet mayShow = showing;
        if (everyTile && before != null) {
            mayShow = (BitSet) before.tiles().clone();
            mayShow.or(showing);
            // Where a road was and is no more.
            mayShow.stream().forEach(bit -> again.add(tile(cell, bit)));
        }
        Drawn then = new Drawn(shape, showing, true);
        if (again.isEmpty()) {
            return;
        }
        // Written down before any of them is made, so that no tile with a road is ever stored unknown to the file.
        drawn.put(cell, new Drawn(shape, mayShow, false));
        dirty = true;
        makeAgain(cell, again, then);
    }

    /** Nothing is planned on a cell any more, or roads are off: its tiles that show some are made again without. */
    private void takeOff(long cell, Drawn before) {
        LongOpenHashSet again = new LongOpenHashSet();
        before.tiles().stream().forEach(bit -> again.add(tile(cell, bit)));
        drawn.put(cell, before.unfinished());
        dirty = true;
        makeAgain(cell, again, null);
    }

    private void makeAgain(long cell, LongSet again, @Nullable Drawn then) {
        for (long key : again) {
            if (tiles.again(key)) {
                tilesAgain.incrementAndGet();
            }
        }
        unsettled.put(cell, new Settling(again.toLongArray(), then));
    }

    /** Which of its cell's tiles a tile is, finest level first, or -1 if it lies in another cell. */
    private static int bit(long cell, long key) {
        int level = TileKey.level(key);
        int across = CellRoads.CELL / TileKey.span(level);
        int x = (TileKey.originX(key) - CellRoads.cellX(cell) * CellRoads.CELL) / TileKey.span(level);
        int z = (TileKey.originZ(key) - CellRoads.cellZ(cell) * CellRoads.CELL) / TileKey.span(level);
        boolean inside = CellRoads.cellOf(TileKey.originX(key)) == CellRoads.cellX(cell) && CellRoads.cellOf(TileKey.originZ(key)) == CellRoads.cellZ(cell);
        return inside ? firstBit(level) + z * across + x : -1;
    }

    /** The tile of a cell that a bit stands for. */
    private static long tile(long cell, int bit) {
        int level = 0;
        while (level < CellRoads.MAX_LEVEL && bit >= firstBit(level + 1)) {
            level++;
        }
        int across = CellRoads.CELL / TileKey.span(level);
        int at = bit - firstBit(level);
        return TileKey.of(level, CellRoads.cellX(cell) * across + at % across, CellRoads.cellZ(cell) * across + at / across);
    }

    private static int firstBit(int level) {
        int first = 0;
        for (int finer = 0; finer < level; finer++) {
            int across = CellRoads.CELL / TileKey.span(finer);
            first += across * across;
        }
        return first;
    }

    /** Every tile, at the levels that show roads, that a cell's roads or streets change a column of. */
    static LongSet touched(CellRoads roads) {
        LongOpenHashSet keys = new LongOpenHashSet();
        for (CellRoads.Run run : roads.runs()) {
            for (int station = 0; station < run.length(); station++) {
                if (run.kinds()[station] == CellRoads.TUNNEL) {
                    continue;
                }
                int x = (int) Math.floor(run.x(station));
                int z = (int) Math.floor(run.z(station));
                addTiles(keys, x - BESIDE, z - BESIDE, x + BESIDE, z + BESIDE);
            }
        }
        for (CellRoads.Streets village : roads.streets()) {
            int[] boxes = village.boxes();
            for (int box = 0; box + 3 < boxes.length; box += 4) {
                addTiles(keys, boxes[box], boxes[box + 1], boxes[box + 2], boxes[box + 3]);
            }
        }
        return keys;
    }

    private static void addTiles(LongSet keys, int minX, int minZ, int maxX, int maxZ) {
        for (int level = 0; level <= CellRoads.MAX_LEVEL; level++) {
            int span = TileKey.span(level);
            for (int x = Math.floorDiv(minX, span); x <= Math.floorDiv(maxX, span); x++) {
                for (int z = Math.floorDiv(minZ, span); z <= Math.floorDiv(maxZ, span); z++) {
                    keys.add(TileKey.of(level, x, z));
                }
            }
        }
    }

    /**
     * Called once, when the prediction's store is open and before any tile is made: where nothing
     * plans roads any more (Milestones is gone), the tiles that show some are made again without them.
     */
    void open() {
        load();
        if (source == null) {
            takeAllOff();
        }
    }

    private void takeAllOff() {
        if (!drawn.isEmpty()) {
            LightworkMod.LOG.info("Far terrain: no roads are drawn ahead of the land now; {} pieces of predicted land that show some are made again", drawn.size());
            drawn.forEach(this::takeOff);
        }
    }

    /** Roads switched on or off, on the planner's thread. Off, the tiles that show a road are made again without it. */
    private void switchTo(boolean on) {
        active = on;
        if (on) {
            return;
        }
        known.clear();
        madeWithout.clear();
        late.clear();
        retries.clear();
        unsettled.clear();
        takeAllOff();
        scannedCell = Long.MIN_VALUE;
    }

    private void forgetFarCells(double centreX, double centreZ, float reach) {
        if (known.size() <= MOST_CELLS) {
            return;
        }
        double keep = reach + 2.0 * CellRoads.CELL;
        known.keySet().removeIf(cell -> {
            double dx = (CellRoads.cellX(cell) + 0.5) * CellRoads.CELL - centreX;
            double dz = (CellRoads.cellZ(cell) + 0.5) * CellRoads.CELL - centreZ;
            return dx * dx + dz * dz > keep * keep;
        });
    }

    private synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.exists(file)) {
            return;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != FILE_FORMAT) {
                return;
            }
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                long cell = in.readLong();
                long shape = in.readLong();
                boolean finished = in.readBoolean();
                BitSet showing = BitSet.valueOf(new long[] {in.readLong(), in.readLong()});
                showing.clear(TILES_A_CELL, Math.max(TILES_A_CELL, showing.length()));
                drawn.put(cell, new Drawn(shape, showing, finished));
            }
        } catch (IOException | RuntimeException unreadable) {
            // What was read still holds. The rest only costs making its road tiles once more.
            LightworkMod.LOG.warn("Far terrain: {} couldn't be read to its end; predicted land's roads are put on again", file.getFileName());
        }
    }

    /** With the prediction's own flush: cells whose tiles have all been made again are done, and the list is written. */
    void flush() {
        unsettled.forEach((cell, settling) -> {
            for (long key : settling.keys()) {
                if (tiles.waits(key) || late.contains(key)) {
                    return;
                }
            }
            if (unsettled.remove(cell, settling)) {
                if (settling.then() == null) {
                    drawn.remove(cell);
                } else {
                    drawn.put(cell, settling.then());
                }
                dirty = true;
            }
        });
        write();
    }

    /** Writes the list if it changed. Before the tiles are written too, so that none with a road is stored without its cell being in the list. */
    synchronized void write() {
        if (!dirty || !loaded) {
            return;
        }
        dirty = false;
        try {
            Map<Long, Drawn> cells = Map.copyOf(drawn);
            if (cells.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(FILE_FORMAT);
                out.writeInt(cells.size());
                for (Map.Entry<Long, Drawn> entry : cells.entrySet()) {
                    Drawn shown = entry.getValue();
                    out.writeLong(entry.getKey());
                    out.writeLong(shown.shape());
                    out.writeBoolean(shown.finished());
                    long[] bits = Arrays.copyOf(shown.tiles().toLongArray(), 2);
                    out.writeLong(bits[0]);
                    out.writeLong(bits[1]);
                }
            }
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            dirty = true;
            LightworkMod.LOG.warn("Far terrain: couldn't write {}", file, failure);
        }
    }

    /** For QA and the tests: what is known and what it has cost. */
    String describe() {
        if (source == null) {
            return "none planned here" + (drawn.isEmpty() ? "" : ", taken off " + drawn.size() + " cells, tiles made again " + tilesAgain.get());
        }
        int stations = 0;
        for (CellRoads roads : known.values()) {
            stations += roads.stations();
        }
        return (refused ? "refused" : active ? "on" : "off") + ", cells known " + known.size() + " (with roads " + cellsWithRoads.get() + ", stations kept "
            + stations + "), asked " + asked.size() + ", failed " + retries.size() + ", drawn on " + drawn.size() + " cells (still to make " + unsettled.size() + ")"
             + ", tiles made again " + tilesAgain.get();
    }
}
