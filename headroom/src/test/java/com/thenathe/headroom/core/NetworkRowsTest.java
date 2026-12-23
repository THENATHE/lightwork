package com.thenathe.headroom.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.headroom.network.NetworkRows;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkRowsTest {
    @TempDir
    static Path folder;

    private static HeadroomCore start(FakeMods mods) {
        HeadroomCore core = new HeadroomCore(mods, true, Set.of());
        NetworkRows.register(core);
        return core;
    }

    @AfterAll
    static void startWithoutMods() {
        start(new FakeMods(folder));
    }

    @Test
    @DisplayName("on by default are only those that change nothing a player or a server could notice")
    void defaults() {
        start(new FakeMods(folder));
        List.of(NetworkRows.ACCURATE_PING, NetworkRows.INPUT_AT_PRESS, NetworkRows.REGISTRY_CACHE, NetworkRows.COMPRESSION, NetworkRows.SHARED_CHUNKS,
                NetworkRows.SLOW_LINKS, NetworkRows.CHUNK_ORDER, NetworkRows.STILL_POSITIONS).forEach(row -> assertTrue(row.isActive(), row.id()));
        List.of(NetworkRows.PACKET_BUDGET, NetworkRows.LIGHT_SAME_SKIP, NetworkRows.SHARED_ENTITY_PACKETS).forEach(row -> {
            assertFalse(row.isActive(), row.id());
            assertTrue(row.isAwaitingNumber(), row.id());
        });
        List.of(NetworkRows.PACK_HASH, NetworkRows.CHUNK_LINK, NetworkRows.CHUNK_CACHE, NetworkRows.FAR_ENTITY_UPDATES, NetworkRows.MOTION_DROP,
                NetworkRows.SLOW_PARTICLES).forEach(row -> assertFalse(row.isActive(), row.id()));
        assertFalse(NetworkRows.FAST_COMPRESSION.get());
    }

    @Test
    @DisplayName("Krypton, Moonrise and C2ME keep what they do")
    void givesWay() {
        start(new FakeMods(folder).with("krypton", 1).with("c2me", 1));
        assertEquals(new RowStatus.HandledBy("Krypton"), NetworkRows.COMPRESSION.status());
        assertEquals(new RowStatus.HandledBy("Krypton"), NetworkRows.SHARED_CHUNKS.status());
        assertEquals(new RowStatus.HandledBy("C2ME"), NetworkRows.CHUNK_ORDER.status());
        assertTrue(NetworkRows.STILL_POSITIONS.isActive());
        start(new FakeMods(folder).with("moonrise", 1));
        assertEquals(new RowStatus.HandledBy("Moonrise"), NetworkRows.SHARED_CHUNKS.status());
        assertTrue(NetworkRows.COMPRESSION.isActive());
    }

    @Test
    @DisplayName("nothing is shared or remembered when a mod sends every player something else")
    void staysOutOfPolymersWay() {
        start(new FakeMods(folder).with("polymer-core", 1).with("antixray", 1));
        List.of(NetworkRows.REGISTRY_CACHE, NetworkRows.SHARED_CHUNKS).forEach(row -> assertInstanceOf(RowStatus.Unavailable.class, row.status(), row.id()));
        assertTrue(NetworkRows.COMPRESSION.isActive());
    }
}
