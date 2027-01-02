package com.thenathe.lightwork.engine.world.region;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** On files that the game's own class writes and reads. */
class RegionRepairTest {
    private static final int REGION_X = -2;
    private static final int REGION_Z = 3;

    @TempDir
    Path world;
    private Path file;

    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void write() throws IOException {
        Files.createDirectories(world.resolve("region"));
        file = world.resolve("region/r." + REGION_X + "." + REGION_Z + ".mca");
        try (RegionFile region = open()) {
            for (int i = 0; i < 40; i++) {
                write(region, i, 1000 + i);
            }
        }
    }

    private RegionFile open() throws IOException {
        return new RegionFile(new RegionStorageInfo("test", Level.OVERWORLD, "chunk"), file, file.getParent(), false);
    }

    private static ChunkPos pos(int i) {
        return new ChunkPos(REGION_X * 32 + i % 32, REGION_Z * 32 + i / 32);
    }

    private static void write(RegionFile region, int i, long time) throws IOException {
        CompoundTag chunk = new CompoundTag();
        chunk.putInt("xPos", pos(i).x());
        chunk.putInt("zPos", pos(i).z());
        chunk.putLong("LastUpdate", time);
        byte[] land = new byte[3000 * (i % 5 + 1)];
        new Random(i).nextBytes(land);
        chunk.putByteArray("land", land);
        try (DataOutputStream output = region.getChunkDataOutputStream(pos(i))) {
            NbtIo.write(chunk, output);
        }
    }

    /** The time of the chunk, or null if the game has none there. */
    private static Long read(RegionFile region, int i) throws IOException {
        try (DataInputStream input = region.getChunkDataInputStream(pos(i))) {
            return input == null ? null : NbtIo.read(input).getLongOr("LastUpdate", -1);
        }
    }

    private void setEntry(int i, int entry) throws IOException {
        try (RandomAccessFile bytes = new RandomAccessFile(file.toFile(), "rw")) {
            bytes.seek(i * 4L);
            bytes.writeInt(entry);
        }
    }

    private List<Path> copies() throws IOException {
        Path folder = world.resolve("region-before-repair");
        if (!Files.exists(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.toList();
        }
    }

    @Test
    @DisplayName("a good file isn't touched and not copied")
    void leavesGoodFiles() throws IOException {
        byte[] before = Files.readAllBytes(file);
        assertEquals(0, RegionRepair.repair(file));
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals(List.of(), copies());
    }

    @Test
    @DisplayName("chunks with a place in the header, of no size or behind the end come back, the others stay")
    void findsLostChunks() throws IOException {
        setEntry(3, 1 << 8 | 1);
        setEntry(17, 40 << 8);
        setEntry(33, 900_000 << 8 | 2);
        byte[] damaged = Files.readAllBytes(file);
        assertEquals(3, RegionRepair.repair(file));
        try (RegionFile region = open()) {
            for (int i = 0; i < 40; i++) {
                assertEquals(1000L + i, read(region, i), "chunk " + i);
            }
        }
        assertArrayEquals(damaged, Files.readAllBytes(copies().getFirst()));
        assertEquals(0, RegionRepair.repair(file));
        assertEquals(1, copies().size());
    }

    @Test
    @DisplayName("an empty place stays empty and a right one stays right, whatever else is in the file")
    void neverBringsBackDeleted() throws IOException {
        setEntry(5, 0);
        setEntry(6, 1 << 8 | 1);
        assertEquals(1, RegionRepair.repair(file));
        try (RegionFile region = open()) {
            assertNull(read(region, 5));
            assertEquals(1006, read(region, 6));
            assertEquals(1007, read(region, 7));
        }
    }

    @Test
    @DisplayName("of two versions of a chunk the later one comes back")
    void takesTheLatest() throws IOException {
        try (RegionFile region = open()) {
            write(region, 8, 5000);
        }
        setEntry(8, 1 << 8 | 1);
        assertEquals(1, RegionRepair.repair(file));
        try (RegionFile region = open()) {
            assertEquals(5000, read(region, 8));
        }
    }

    @Test
    @DisplayName("a chunk that is broken itself, or belongs elsewhere, isn't used")
    void ignoresBrokenChunks() throws IOException {
        int entry;
        try (RandomAccessFile bytes = new RandomAccessFile(file.toFile(), "rw")) {
            bytes.seek(9 * 4);
            entry = bytes.readInt();
            bytes.seek((entry >>> 8) * 4096L + 5);
            bytes.write(new byte[200]);
        }
        setEntry(9, 1 << 8 | 1);
        assertEquals(0, RegionRepair.repair(file));
        assertEquals(List.of(), copies());
        Path moved = file.resolveSibling("r.7.7.mca");
        Files.copy(file, moved);
        try (RandomAccessFile bytes = new RandomAccessFile(moved.toFile(), "rw")) {
            bytes.seek(10 * 4);
            bytes.writeInt(1 << 8 | 1);
        }
        assertEquals(0, RegionRepair.repair(moved));
    }

    @Test
    @DisplayName("a file that is cut off, empty or no region file is left to the game")
    void survivesAnything() throws IOException {
        setEntry(3, 1 << 8 | 1);
        byte[] all = Files.readAllBytes(file);
        for (int length : new int[] {0, 100, 4096, 8191, 8192, 8200, all.length / 2, all.length - 1}) {
            Files.write(file, Arrays.copyOf(all, length));
            RegionRepair.repair(file);
            assertFalse(Files.size(file) != length, "length " + length);
            open().close();
            Files.deleteIfExists(file);
        }
        assertEquals(0, RegionRepair.repair(world.resolve("region/other.txt")));
    }
}
