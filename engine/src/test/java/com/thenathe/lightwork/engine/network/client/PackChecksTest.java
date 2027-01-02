package com.thenathe.lightwork.engine.network.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackChecksTest {
    @TempDir
    Path folder;
    private Path list;
    private Path pack;

    @BeforeEach
    void downloadPack() throws IOException {
        list = folder.resolve("lightwork/checked.txt");
        pack = Files.writeString(folder.resolve("a pack with spaces"), "contents");
    }

    private void check(PackChecks checks) throws IOException {
        checks.noteChecked(pack, "abc");
        Files.setLastModifiedTime(pack, FileTime.fromMillis(1_000_000));
        checks.noteTime(pack);
    }

    @Test
    @DisplayName("a pack that was checked is known in the next session")
    void remembers() throws IOException {
        PackChecks checks = new PackChecks(list);
        assertFalse(checks.isUnchanged(pack, "abc"));
        check(checks);
        assertTrue(checks.isUnchanged(pack, "abc"));
        assertTrue(new PackChecks(list).isUnchanged(pack, "abc"));
        assertFalse(new PackChecks(list).isUnchanged(pack, "another"));
    }

    @Test
    @DisplayName("a pack that was changed, by its size or its time, is read through again")
    void noticesChanges() throws IOException {
        PackChecks checks = new PackChecks(list);
        check(checks);
        Files.writeString(pack, "CONTENTS");
        assertFalse(checks.isUnchanged(pack, "abc"));
        Files.writeString(pack, "longer contents");
        Files.setLastModifiedTime(pack, FileTime.fromMillis(1_000_000));
        assertFalse(checks.isUnchanged(pack, "abc"));
        Files.delete(pack);
        assertFalse(checks.isUnchanged(pack, "abc"));
    }

    @Test
    @DisplayName("using a remembered pack again keeps it known, though the game sets its time")
    void followsTheTime() throws IOException {
        PackChecks checks = new PackChecks(list);
        check(checks);
        Files.setLastModifiedTime(pack, FileTime.fromMillis(2_000_000));
        checks.noteTime(pack);
        assertTrue(new PackChecks(list).isUnchanged(pack, "abc"));
    }

    @Test
    @DisplayName("a broken list only means that packs are read through again")
    void survivesBrokenList() throws IOException {
        Files.createDirectories(list.getParent());
        Files.writeString(list, "nonsense\n1 2");
        assertFalse(new PackChecks(list).isUnchanged(pack, "abc"));
    }
}
