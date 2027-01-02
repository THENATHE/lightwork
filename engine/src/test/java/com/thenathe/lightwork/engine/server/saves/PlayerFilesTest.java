package com.thenathe.lightwork.engine.server.saves;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.core.Counter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class PlayerFilesTest {
    @TempDir
    Path folder;

    private final PlayerFiles files = new PlayerFiles();

    @BeforeAll
    static void count() {
        Counter.count(true);
    }

    @AfterAll
    static void stopCounting() {
        Counter.count(false);
    }

    private FileSave.Text text(String name, String contents) {
        return new FileSave.Text(PlayerFiles.key(folder.resolve(name)), contents.getBytes(StandardCharsets.UTF_8));
    }

    private FileSave.PlayerData player(int level) throws IOException {
        CompoundTag data = new CompoundTag();
        data.putInt("XpLevel", level);
        return FileSave.PlayerData.of(folder.resolve("player.dat"), data, Files.createTempFile(folder, "player-", ".dat"), folder.resolve("player.dat_old"));
    }

    private int level(String name) throws IOException {
        return NbtIo.readCompressed(folder.resolve(name), NbtAccounter.unlimitedHeap()).getIntOr("XpLevel", -1);
    }

    private List<String> names() throws IOException {
        try (var all = Files.list(folder)) {
            return all.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    @DisplayName("the last of many saves is what the file has, and the one before it is the backup")
    void writesInOrder() throws IOException {
        for (int i = 1; i <= 50; i++) {
            files.add(player(i));
            files.add(text("stats.json", "number " + i));
        }
        files.awaitAll();
        assertEquals(50, level("player.dat"));
        assertEquals(49, level("player.dat_old"));
        assertEquals("number 50", Files.readString(folder.resolve("stats.json")));
        assertEquals(List.of("player.dat", "player.dat_old", "stats.json"), names());
    }

    @Test
    @DisplayName("a player's file is only left alone when the backup is the same too")
    void skipsWhatChangesNothing() throws IOException {
        long before = Counter.of("server.player_saves.unchanged").get();
        files.add(player(1));
        files.add(player(2));
        files.add(player(2));
        files.awaitAll();
        assertEquals(before, Counter.of("server.player_saves.unchanged").get());
        assertEquals(2, level("player.dat_old"));
        files.add(player(2));
        files.awaitAll();
        assertEquals(before + 1, Counter.of("server.player_saves.unchanged").get());
        assertEquals(List.of("player.dat", "player.dat_old"), names());
    }

    @Test
    @DisplayName("a file that somebody else changed is written again")
    void writesWhatSomebodyElseChanged() throws IOException {
        files.add(text("stats.json", "mine"));
        files.awaitAll();
        Files.writeString(folder.resolve("stats.json"), "theirs, from a backup");
        files.add(text("stats.json", "mine"));
        files.awaitAll();
        assertEquals("mine", Files.readString(folder.resolve("stats.json")));
    }

    @Test
    @DisplayName("a save that fails is tried again, and before the next one of the same file")
    void retriesInOrder() throws IOException {
        Path missing = folder.resolve("missing");
        files.add(new FileSave.Text(PlayerFiles.key(missing.resolve("stats.json")), new byte[] {1}));
        files.add(text("other.json", "other"));
        files.awaitFile(PlayerFiles.key(folder.resolve("other.json")));
        assertEquals("other", Files.readString(folder.resolve("other.json")));
        Files.createDirectory(missing);
        files.retryFailed();
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(missing.resolve("stats.json")));
        files.add(new FileSave.Text(PlayerFiles.key(missing.resolve("stats.json")), new byte[] {2}));
        files.awaitAll();
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(missing.resolve("stats.json")));
    }

    @Test
    @DisplayName("waiting for a file means its last save is in it")
    void waitsForTheFile() throws IOException {
        byte[] large = new byte[2_000_000];
        for (int i = 0; i < 10; i++) {
            files.add(new FileSave.Text(PlayerFiles.key(folder.resolve("large" + i)), large));
        }
        files.add(player(7));
        files.awaitFile(PlayerFiles.key(folder.resolve("player.dat")));
        assertEquals(7, level("player.dat"));
    }

    @Test
    @DisplayName("text the game did not finish is not saved")
    void ignoresHalfAText() throws IOException {
        Path file = folder.resolve("advancements.json");
        try (SavedText text = new SavedText(file)) {
            text.write("{ half");
        }
        PlayerFiles.finish();
        assertFalse(Files.exists(file));
        try (SavedText text = new SavedText(file)) {
            text.write("{}");
            text.markWhole();
        }
        PlayerFiles.finish();
        assertEquals("{}", Files.readString(file));
    }

    @Test
    @DisplayName("a link to another place stays one, and permissions are kept")
    void keepsLinksAndPermissions() throws IOException {
        Path target = Files.writeString(folder.resolve("elsewhere.json"), "old");
        Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-rw-r--"));
        Files.createSymbolicLink(folder.resolve("stats.json"), target);
        files.add(text("stats.json", "new"));
        files.awaitAll();
        assertTrue(Files.isSymbolicLink(folder.resolve("stats.json")));
        assertEquals("new", Files.readString(target));
        assertEquals("rw-rw-r--", PosixFilePermissions.toString(Files.getPosixFilePermissions(target)));
    }

    @Test
    @DisplayName("After a crash between the backup and the new file, both names lead to the old file, and the next save works")
    void goesOnAfterACrashBetweenTheMoves() throws IOException {
        player(1).write();
        Files.createLink(folder.resolve("player.dat_old"), folder.resolve("player.dat"));

        player(2).write();
        assertEquals(2, level("player.dat"));
        assertEquals(1, level("player.dat_old"));
        assertEquals(List.of("player.dat", "player.dat_old"), names());
    }

    @Test
    @DisplayName("The player's file is never missing while it is saved")
    void leavesNoGap() throws Exception {
        player(0).write();
        AtomicBoolean isDone = new AtomicBoolean();
        AtomicInteger missing = new AtomicInteger();
        Thread reader = new Thread(() -> {
            while (!isDone.get()) {
                if (!Files.exists(folder.resolve("player.dat"))) {
                    missing.incrementAndGet();
                }
            }
        });
        reader.start();
        for (int i = 1; i <= 300; i++) {
            player(i).write();
        }
        isDone.set(true);
        reader.join();
        assertEquals(0, missing.get());
        assertEquals(299, level("player.dat_old"));
    }
}
