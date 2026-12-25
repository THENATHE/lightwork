package com.thenathe.litelights.render.feature.farterrain.land;

import it.unimi.dsi.fastutil.HashCommon;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * One dimension's far terrain on disk: the block and biome name tables and a folder of region
 * files per level ({@code L0} to {@code L7}). Opening reads the tables and every region's header,
 * so what is stored where is known at once and tiles are decoded only when drawn. Tile data read
 * from disk stays in memory up to a budget ({@link #trim}).
 *
 * <p>Tiles are written and read from any thread, also while a flush writes the files. The name
 * tables are written before each region, once what goes into it is settled, so a stored id always
 * has its name on disk.
 */
public final class FarStore {
    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.dat");

    private final Path folder;
    private final NameTable blocks = new NameTable("minecraft:air");
    private final NameTable biomes = new NameTable("minecraft:plains");
    private final Map<Long, RegionFile> regions = new ConcurrentHashMap<>();
    /**
     * Each tile's meta, by its key mixed ({@link #slot}). A key's own hash folds its x and z onto
     * each other, so tiles along a diagonal shared a bucket and the map's lookups, asked tens of
     * thousands of times a selection, walked trees of them (far-perf-120).
     */
    private final Map<Long, TileMeta> metas = new ConcurrentHashMap<>();
    /** Per level, the tiles that hold data themselves or somewhere under them, by mixed key as above. */
    private final List<Set<Long>> present = new ArrayList<>();
    private final AtomicLong revisions = new AtomicLong();
    /** One flush at a time, and none while the store is deleted. */
    private final Object flushLock = new Object();
    private volatile long diskBytes;

    public FarStore(Path folder) {
        this.folder = folder;
        for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
            present.add(ConcurrentHashMap.newKeySet());
        }
    }

    public Path folder() {
        return folder;
    }

    public NameTable blocks() {
        return blocks;
    }

    public NameTable biomes() {
        return biomes;
    }

    /** Reads the tables and every region header. A store that doesn't exist yet opens empty. */
    public void open() throws IOException {
        blocks.load(folder.resolve("blocks.txt"));
        biomes.load(folder.resolve("biomes.txt"));
        long highestRevision = 0;
        for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
            Path levelFolder = levelFolder(level);
            if (!Files.isDirectory(levelFolder)) {
                continue;
            }
            try (DirectoryStream<Path> files = Files.newDirectoryStream(levelFolder, "r.*.dat")) {
                for (Path file : files) {
                    Matcher name = REGION_NAME.matcher(file.getFileName().toString());
                    if (!name.matches()) {
                        continue;
                    }
                    int regionX = Integer.parseInt(name.group(1));
                    int regionZ = Integer.parseInt(name.group(2));
                    RegionFile region = new RegionFile(file, level, regionX, regionZ);
                    region.readHeader();
                    regions.put(TileKey.of(level, regionX, regionZ), region);
                    for (Map.Entry<Long, TileMeta> entry : region.metas().entrySet()) {
                        metas.put(slot(entry.getKey()), entry.getValue());
                        markPresent(entry.getKey());
                        highestRevision = Math.max(highestRevision, entry.getValue().revision());
                    }
                }
            }
        }
        revisions.set(highestRevision);
        diskBytes = measureDisk();
    }

    private Path levelFolder(int level) {
        return folder.resolve("L" + level);
    }

    private RegionFile region(long key, boolean create) {
        int level = TileKey.level(key);
        int regionX = RegionFile.regionOf(TileKey.x(key));
        int regionZ = RegionFile.regionOf(TileKey.z(key));
        long regionKey = TileKey.of(level, regionX, regionZ);
        RegionFile region = regions.get(regionKey);
        if (region == null && create) {
            region = regions.computeIfAbsent(regionKey, ignored ->
                new RegionFile(levelFolder(level).resolve("r." + regionX + "." + regionZ + ".dat"), level, regionX, regionZ));
        }
        return region;
    }

    /** A tile's key in the maps above: mixed, so the keys spread over the buckets; one to one, undone by {@link #tileOf}. */
    private static long slot(long key) {
        return HashCommon.mix(key);
    }

    private static long tileOf(long slot) {
        return HashCommon.invMix(slot);
    }

    private void markPresent(long key) {
        long tile = key;
        for (int level = TileKey.level(key); level <= TileKey.MAX_LEVEL; level++) {
            if (!present.get(level).add(slot(tile))) {
                return;
            }
            tile = TileKey.parent(tile);
        }
    }

    public TileMeta meta(long key) {
        return metas.get(slot(key));
    }

    /** Whether this tile, or any tile under it, holds data. */
    public boolean present(long key) {
        return present.get(TileKey.level(key)).contains(slot(key));
    }

    public int tileCount() {
        return metas.size();
    }

    /** Every stored tile's key with its revision, for checks that nothing was lost or written again. */
    public Map<Long, Long> revisions() {
        Map<Long, Long> revisions = new java.util.HashMap<>(metas.size() * 2);
        for (Map.Entry<Long, TileMeta> entry : metas.entrySet()) {
            revisions.put(tileOf(entry.getKey()), entry.getValue().revision());
        }
        return revisions;
    }

    public int tileCount(int level) {
        int count = 0;
        for (Long slot : metas.keySet()) {
            if (TileKey.level(tileOf(slot)) == level) {
                count++;
            }
        }
        return count;
    }

    /** The tile's voxels, or null if nothing is stored for it. */
    public TileVoxels read(long key) throws IOException {
        RegionFile region = region(key, false);
        byte[] data = region == null ? null : region.data(key);
        return data == null ? null : TileCodec.decode(data);
    }

    /** Which of the tile's columns were seen ({@link TileVoxels#known}), without the rest of it, or null if nothing is stored for it. */
    long[] readKnown(long key) throws IOException {
        RegionFile region = region(key, false);
        byte[] data = region == null ? null : region.data(key);
        return data == null ? null : TileCodec.decodeKnown(data);
    }

    /** A tile compressed and measured, ready to be stored. */
    record Prepared(long key, TileMeta meta, byte[] data) {
    }

    /** The slow part of {@link #write}, needing no lock: the tile isn't stored until it is {@link #put}. */
    Prepared prepare(long key, TileVoxels tile, BlockKinds kinds) {
        return new Prepared(key, TileMeta.of(tile, kinds, revisions.incrementAndGet()), TileCodec.encode(tile));
    }

    void put(Prepared tile) {
        region(tile.key, true).put(tile.key, tile.meta, tile.data);
        metas.put(slot(tile.key), tile.meta);
        markPresent(tile.key);
    }

    /** Stores a tile and returns its new meta. */
    public TileMeta write(long key, TileVoxels tile, BlockKinds kinds) {
        Prepared prepared = prepare(key, tile, kinds);
        put(prepared);
        return prepared.meta;
    }

    /** Whether a tile's region is on disk as it is in memory. */
    boolean onDisk(long key) {
        RegionFile region = region(key, false);
        return region == null || region.onDisk();
    }

    /** Writes the name tables, then every region that changed. */
    public void flush() throws IOException {
        flush(0L, 0L);
    }

    /**
     * As {@link #flush()}, but only the regions nothing was stored in for {@code quietMillis}, or
     * with a change older than {@code longestMillis}: a region is written whole, so one still
     * filling up is better written once at its end than every few seconds.
     */
    void flush(long quietMillis, long longestMillis) throws IOException {
        synchronized (flushLock) {
            flushDue(quietMillis * 1_000_000L, longestMillis * 1_000_000L);
        }
    }

    private void flushDue(long quietNanos, long longestNanos) throws IOException {
        long now = System.nanoTime();
        List<RegionFile> due = new ArrayList<>();
        for (RegionFile region : regions.values()) {
            if (quietNanos == 0L ? region.dirty() : region.due(now, quietNanos, longestNanos)) {
                due.add(region);
            }
        }
        for (RegionFile region : due) {
            region.save(this::saveNames);
        }
        if (!due.isEmpty()) {
            diskBytes = measureDisk();
        }
    }

    private void saveNames() throws IOException {
        if (blocks.changedSinceSave()) {
            blocks.save(folder.resolve("blocks.txt"));
        }
        if (biomes.changedSinceSave()) {
            biomes.save(folder.resolve("biomes.txt"));
        }
    }

    /** Lets go of the tile data read from disk, oldest first, until at most {@code budget} bytes are held. */
    public long trim(long budget) {
        List<RegionFile> held = new ArrayList<>(regions.values());
        long total = 0;
        for (RegionFile region : held) {
            total += region.heldBytes();
        }
        if (total <= budget) {
            return total;
        }
        held.sort(Comparator.comparingLong(RegionFile::lastUsed));
        for (RegionFile region : held) {
            if (total <= budget) {
                break;
            }
            total -= region.dropData();
        }
        return total;
    }

    public long heldBytes() {
        long total = 0;
        for (RegionFile region : regions.values()) {
            total += region.heldBytes();
        }
        return total;
    }

    /** Bytes on disk, as of the last open or flush. */
    public long diskBytes() {
        return diskBytes;
    }

    private long measureDisk() {
        if (!Files.isDirectory(folder)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).mapToLong(file -> {
                try {
                    return Files.size(file);
                } catch (IOException gone) {
                    return 0L;
                }
            }).sum();
        } catch (IOException unreadable) {
            return diskBytes;
        }
    }

    /** Deletes everything stored for this dimension. Nothing may use the store afterwards. */
    public void delete() throws IOException {
        synchronized (flushLock) {
            deleteFiles();
        }
    }

    private void deleteFiles() throws IOException {
        regions.clear();
        metas.clear();
        for (Set<Long> level : present) {
            level.clear();
        }
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        }
        diskBytes = 0;
    }
}
