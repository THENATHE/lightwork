package com.thenathe.litelights.render.feature.farterrain.land;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * 16 by 16 tiles of one level in one file. The header lists every tile's {@link TileMeta} and the
 * length of its data, so opening a store reads headers only; a tile's data is read when first
 * needed and kept. Written whole, through a temporary file, so a crash mid-write leaves the old
 * file whole. Thread-safe: every method holds the region's lock, but the file is written without
 * it ({@link Saving}), so tiles can be stored and read meanwhile.
 *
 * <pre>
 * int    magic 'LLFR'
 * short  format version (1)
 * byte   level
 * int    region x, region z
 * int    tile count
 * per tile: short index (x + z * 16), short lowest row, short highest row, long revision,
 *           4 x 32 shorts edge tops, int data length
 * then each tile's data ({@link TileCodec}), in header order
 * </pre>
 */
public final class RegionFile {
    public static final int SIZE = 16;
    public static final int MAGIC = 0x4C4C4652;
    public static final int VERSION = 1;

    private static final class Entry {
        TileMeta meta;
        byte[] data;
        long offset;
        int length;
    }

    private final Path file;
    private final int level;
    private final int regionX;
    private final int regionZ;
    private final Map<Integer, Entry> entries = new TreeMap<>();
    private boolean dirty;
    /** When the oldest change not on disk was made, and the newest (System.nanoTime), while dirty. */
    private long dirtySince;
    private long lastPut;
    /** Between {@link #startSaving} and its end: the data being written isn't on disk yet. */
    private boolean saving;
    private long lastUsed;

    public RegionFile(Path file, int level, int regionX, int regionZ) {
        this.file = file;
        this.level = level;
        this.regionX = regionX;
        this.regionZ = regionZ;
    }

    public static int regionOf(int tileCoordinate) {
        return Math.floorDiv(tileCoordinate, SIZE);
    }

    public static int indexOf(long key) {
        return Math.floorMod(TileKey.x(key), SIZE) + Math.floorMod(TileKey.z(key), SIZE) * SIZE;
    }

    public long keyOf(int index) {
        return TileKey.of(level, regionX * SIZE + index % SIZE, regionZ * SIZE + index / SIZE);
    }

    /** Reads the header: every tile's meta, no tile data. A missing file is an empty region. */
    public synchronized void readHeader() throws IOException {
        entries.clear();
        if (!Files.exists(file)) {
            return;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 16384))) {
            if (in.readInt() != MAGIC) {
                throw new IOException("Not a far terrain region: " + file);
            }
            int version = in.readShort();
            if (version != VERSION) {
                throw new IOException("Far terrain region version " + version + " is newer than this build reads: " + file);
            }
            int storedLevel = in.readByte();
            int storedX = in.readInt();
            int storedZ = in.readInt();
            if (storedLevel != level || storedX != regionX || storedZ != regionZ) {
                throw new IOException("Far terrain region holds another region: " + file);
            }
            int count = in.readInt();
            if (count < 0 || count > SIZE * SIZE) {
                throw new IOException("Far terrain region header is damaged: " + file);
            }
            long offset = headerBytes(count);
            for (int i = 0; i < count; i++) {
                int index = in.readShort();
                int lowest = in.readShort();
                int highest = in.readShort();
                long revision = in.readLong();
                int[][] tops = new int[4][TileVoxels.SIZE];
                for (int[] edge : tops) {
                    for (int j = 0; j < edge.length; j++) {
                        edge[j] = in.readShort();
                    }
                }
                int length = in.readInt();
                if (index < 0 || index >= SIZE * SIZE || length < 0) {
                    throw new IOException("Far terrain region header is damaged: " + file);
                }
                Entry entry = new Entry();
                entry.meta = new TileMeta(lowest, highest, new EdgeTops(tops), revision);
                entry.offset = offset;
                entry.length = length;
                entries.put(index, entry);
                offset += length;
            }
        }
    }

    private static long headerBytes(int count) {
        return 4 + 2 + 1 + 4 + 4 + 4 + (long) count * (2 + 2 + 2 + 8 + 4 * TileVoxels.SIZE * 2 + 4);
    }

    public synchronized Map<Long, TileMeta> metas() {
        Map<Long, TileMeta> metas = new TreeMap<>();
        for (Map.Entry<Integer, Entry> entry : entries.entrySet()) {
            metas.put(keyOf(entry.getKey()), entry.getValue().meta);
        }
        return metas;
    }

    /** A tile's stored data, or null if the region doesn't hold it. Reads it from disk the first time. */
    public synchronized byte[] data(long key) throws IOException {
        lastUsed = System.nanoTime();
        Entry entry = entries.get(indexOf(key));
        if (entry == null) {
            return null;
        }
        if (entry.data == null) {
            entry.data = readData(entry.offset, entry.length);
        }
        return entry.data;
    }

    private byte[] readData(long offset, int length) throws IOException {
        byte[] data = new byte[length];
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            ByteBuffer buffer = ByteBuffer.wrap(data);
            long position = offset;
            while (buffer.hasRemaining()) {
                int read = channel.read(buffer, position);
                if (read < 0) {
                    throw new IOException("Far terrain region ends early: " + file);
                }
                position += read;
            }
        }
        return data;
    }

    public synchronized void put(long key, TileMeta meta, byte[] data) {
        lastUsed = System.nanoTime();
        lastPut = lastUsed;
        if (!dirty) {
            dirtySince = lastUsed;
        }
        Entry entry = entries.computeIfAbsent(indexOf(key), index -> new Entry());
        entry.meta = meta;
        entry.data = data;
        entry.length = data.length;
        dirty = true;
    }

    public synchronized boolean dirty() {
        return dirty;
    }

    /** Whether a change waits for the disk that was made {@code longest} ago, or nothing has changed for {@code quiet} since. */
    synchronized boolean due(long now, long quietNanos, long longestNanos) {
        return dirty && (now - lastPut >= quietNanos || now - dirtySince >= longestNanos);
    }

    /** Whether every tile stored here is on disk. */
    synchronized boolean onDisk() {
        return !dirty && !saving;
    }

    /** Writes the whole region if anything changed. One thread at a time. */
    public void save() throws IOException {
        save(() -> { });
    }

    /** As {@link #save()}, with {@code first} done once what goes into the file is settled and before it is written. */
    void save(DiskWork first) throws IOException {
        Saving started = startSaving();
        if (started != null) {
            started.write(first);
        }
    }

    /** Something written to disk. */
    @FunctionalInterface
    interface DiskWork {
        void run() throws IOException;
    }

    /**
     * What the region holds now, to be written with {@link Saving#write}; null when all of it is on
     * disk. What is stored after this waits for the next save.
     */
    private synchronized @Nullable Saving startSaving() {
        if (!dirty) {
            return null;
        }
        List<Saved> tiles = new ArrayList<>(entries.size());
        for (Map.Entry<Integer, Entry> each : entries.entrySet()) {
            Entry entry = each.getValue();
            tiles.add(new Saved(each.getKey(), entry, entry.meta, entry.data, entry.offset, entry.length));
        }
        dirty = false;
        saving = true;
        return new Saving(tiles);
    }

    /** A tile as it was when its region's save began; its data null when only the file has it. */
    private record Saved(int index, Entry entry, TileMeta meta, byte @Nullable [] data, long offset, int length) {
    }

    /** One save of the region's file, from what it held when the save began. */
    private final class Saving {
        private final List<Saved> tiles;

        private Saving(List<Saved> tiles) {
            this.tiles = tiles;
        }

        void write(DiskWork first) throws IOException {
            boolean written = false;
            try {
                first.run();
                Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
                Files.createDirectories(file.getParent());
                writeTo(temporary);
                putInPlace(temporary);
                written = true;
            } finally {
                synchronized (RegionFile.this) {
                    saving = false;
                    if (!written && !dirty) {
                        dirty = true;
                        dirtySince = System.nanoTime();
                    }
                }
            }
        }

        private void writeTo(Path temporary) throws IOException {
            try (OutputStream stream = Files.newOutputStream(temporary);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream, 65536))) {
                out.writeInt(MAGIC);
                out.writeShort(VERSION);
                out.writeByte(level);
                out.writeInt(regionX);
                out.writeInt(regionZ);
                out.writeInt(tiles.size());
                for (Saved tile : tiles) {
                    out.writeShort(tile.index);
                    out.writeShort(tile.meta.lowestRow());
                    out.writeShort(tile.meta.highestRow());
                    out.writeLong(tile.meta.revision());
                    for (int edge = 0; edge < 4; edge++) {
                        for (int i = 0; i < TileVoxels.SIZE; i++) {
                            out.writeShort(tile.meta.edges().top(edge, i));
                        }
                    }
                    out.writeInt(tile.length);
                }
                for (Saved tile : tiles) {
                    // Only a save replaces the file, so what it holds stays where it was until then.
                    out.write(tile.data != null ? tile.data : readData(tile.offset, tile.length));
                }
            }
        }

        /** The new file takes the old one's place, and the tiles not stored again meanwhile are found in it. */
        private void putInPlace(Path temporary) throws IOException {
            synchronized (RegionFile.this) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                long offset = headerBytes(tiles.size());
                for (Saved tile : tiles) {
                    if (tile.entry.meta == tile.meta) {
                        tile.entry.offset = offset;
                    }
                    offset += tile.length;
                }
            }
        }
    }

    /** Lets go of tile data that is safely on disk; it is read again when needed. Returns the bytes let go. */
    public synchronized long dropData() {
        if (dirty || saving) {
            return 0;
        }
        long freed = 0;
        for (Entry entry : entries.values()) {
            if (entry.data != null) {
                freed += entry.data.length;
                entry.data = null;
            }
        }
        return freed;
    }

    public synchronized long heldBytes() {
        long held = 0;
        for (Entry entry : entries.values()) {
            if (entry.data != null) {
                held += entry.data.length;
            }
        }
        return held;
    }

    public synchronized long lastUsed() {
        return lastUsed;
    }

    public synchronized int tileCount() {
        return entries.size();
    }
}
