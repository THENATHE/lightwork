package com.thenathe.lightwork.engine.world.region;

import com.thenathe.lightwork.engine.core.Counter;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A region file starts with a list of where each of its chunks is. An entry that can't be right makes the game treat the
 * chunk as one that was never made, and the land there is made anew. This looks for such a chunk in the rest of the file
 * and corrects its entry.
 *
 * <p>Only entries the game would throw away are touched. One that is right stays, also if the chunk behind it is broken,
 * and an empty one stays empty. The file is copied before anything is written to it, and only if there is something to
 * write.
 */
public final class RegionRepair {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter REPAIRED = Counter.of("world.region_repair.chunks_found");
    private static final Pattern NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss-SSS");
    private static final int SECTOR = 4096;
    private static final int ENTRIES = 1024;
    private static final int HEADER_SECTORS = 2;
    private static final int LENGTH_AND_VERSION = 5;
    private static final int MOST_SECTORS = 255;
    private static final long MOST_NBT = 1L << 28;

    private record Found(int sector, int sectors, long lastUpdate) {
    }

    private RegionRepair() {
    }

    /** Before the game opens the file. Never throws, as the game can still do what it always does. Returns how many chunks were found. */
    public static int repair(Path file) {
        Matcher name = NAME.matcher(file.getFileName().toString());
        if (!name.matches() || !Files.isRegularFile(file)) {
            return 0;
        }
        try {
            Map<Integer, Found> lost = findLost(file, Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2)));
            if (lost.isEmpty()) {
                return 0;
            }
            Path copy = copy(file);
            writeEntries(file, lost);
            REPAIRED.add(lost.size());
            LOGGER.warn("{} had {} chunks whose place in the file was lost. They are back. The file as it was is {}", file, lost.size(), copy);
            return lost.size();
        } catch (IOException | RuntimeException problem) {
            LOGGER.error("{} could not be repaired", file, problem);
            return 0;
        }
    }

    private static Map<Integer, Found> findLost(Path file, int regionX, int regionZ) throws IOException {
        Map<Integer, Found> found = new HashMap<>();
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = channel.size();
            ByteBuffer entries = ByteBuffer.allocate(SECTOR);
            if (size < HEADER_SECTORS * SECTOR || !readFully(channel, entries, 0)) {
                return found;
            }
            BitSet wrong = new BitSet();
            BitSet taken = new BitSet();
            taken.set(0, HEADER_SECTORS);
            for (int i = 0; i < ENTRIES; i++) {
                int entry = entries.getInt(i * Integer.BYTES);
                int sector = entry >>> 8;
                int sectors = entry & MOST_SECTORS;
                if (entry != 0 && (sector < HEADER_SECTORS || sectors == 0 || (long) sector * SECTOR > size)) {
                    wrong.set(i);
                } else if (entry != 0) {
                    taken.set(sector, sector + sectors);
                }
            }
            if (wrong.isEmpty()) {
                return found;
            }
            for (int sector = taken.nextClearBit(0); (long) sector * SECTOR + LENGTH_AND_VERSION <= size; sector = taken.nextClearBit(sector + 1)) {
                look(channel, size, sector, taken, wrong, regionX, regionZ, found);
            }
        }
        return found;
    }

    /** What was a chunk once can still be in the file next to a later one of the same place, so the latest counts. */
    private static void look(FileChannel channel, long size, int sector, BitSet taken, BitSet wrong, int regionX, int regionZ, Map<Integer, Found> found) throws IOException {
        long start = (long) sector * SECTOR;
        ByteBuffer head = ByteBuffer.allocate(LENGTH_AND_VERSION);
        readFully(channel, head, start);
        int length = head.getInt(0);
        int version = head.get(Integer.BYTES);
        long end = start + Integer.BYTES + length;
        int sectors = (int) Math.min(MOST_SECTORS + 1, (length + (long) Integer.BYTES + SECTOR - 1) / SECTOR);
        if (length <= 1 || end > size || sectors > MOST_SECTORS || !isReadable(version) || taken.get(sector, sector + sectors).cardinality() > 0) {
            return;
        }
        ByteBuffer packed = ByteBuffer.allocate(length - 1);
        readFully(channel, packed, start + LENGTH_AND_VERSION);
        CompoundTag chunk = read(packed.array(), version);
        ChunkPos pos = chunk == null ? null : positionOf(chunk);
        if (pos == null || pos.getRegionX() != regionX || pos.getRegionZ() != regionZ) {
            return;
        }
        int entry = pos.getRegionLocalX() + pos.getRegionLocalZ() * 32;
        long lastUpdate = chunk.getLongOr("LastUpdate", 0);
        if (wrong.get(entry) && (!found.containsKey(entry) || found.get(entry).lastUpdate() <= lastUpdate)) {
            found.put(entry, new Found(sector, sectors, lastUpdate));
        }
    }

    private static boolean isReadable(int version) {
        return version >= 1 && version <= 4;
    }

    private static @Nullable CompoundTag read(byte[] packed, int version) {
        try (InputStream unpacked = RegionFileVersion.fromId(version).wrap(new ByteArrayInputStream(packed))) {
            return NbtIo.read(new DataInputStream(unpacked), NbtAccounter.create(MOST_NBT));
        } catch (IOException | RuntimeException notAChunk) {
            return null;
        }
    }

    /** Blocks and mobs are in files of the same kind, but say where they belong in different ways. */
    private static @Nullable ChunkPos positionOf(CompoundTag chunk) {
        if (chunk.contains("xPos") && chunk.contains("zPos")) {
            return new ChunkPos(chunk.getIntOr("xPos", 0), chunk.getIntOr("zPos", 0));
        }
        int[] position = chunk.getIntArray("Position").orElse(null);
        return position != null && position.length == 2 ? new ChunkPos(position[0], position[1]) : null;
    }

    private static Path copy(Path file) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Path copies = folder.resolveSibling(folder.getFileName() + "-before-repair");
        Files.createDirectories(copies);
        Path copy = copies.resolve(file.getFileName() + "." + TIME.format(LocalDateTime.now()));
        Files.copy(file, copy);
        if (Files.mismatch(file, copy) != -1) {
            throw new IOException("The copy " + copy + " is not the same as the file");
        }
        return copy;
    }

    private static void writeEntries(Path file, Map<Integer, Found> found) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            for (var entry : found.entrySet()) {
                ByteBuffer place = ByteBuffer.allocate(Integer.BYTES).putInt(0, entry.getValue().sector() << 8 | entry.getValue().sectors());
                channel.write(place, (long) entry.getKey() * Integer.BYTES);
            }
            channel.force(true);
        }
    }

    private static boolean readFully(FileChannel channel, ByteBuffer buffer, long from) throws IOException {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, from + buffer.position()) < 0) {
                return false;
            }
        }
        return true;
    }
}
