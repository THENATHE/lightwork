package com.thenathe.lightwork.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.farterrain.seed.CellRoads;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Asking for planned roads never holds a tile up: tiles are made without them until the answer
 * comes, those a road crosses are then made once more, and a cell whose tiles are all made with its
 * roads is remembered across sessions.
 */
class PredictedRoadsTest {
    @TempDir
    Path folder;

    /** Answers when the test says so. */
    private static final class Source implements RoadSource {
        final Map<Long, CompletableFuture<CellRoads>> asked = new LinkedHashMap<>();

        @Override
        public CompletableFuture<CellRoads> ask(int cellX, int cellZ) {
            CompletableFuture<CellRoads> answer = new CompletableFuture<>();
            asked.put(CellRoads.key(cellX, cellZ), answer);
            return answer;
        }
    }

    private static final class Stored implements PredictedRoads.Tiles {
        final Set<Long> stored = new HashSet<>();
        final Set<Long> stale = new HashSet<>();
        final List<Long> again = new ArrayList<>();

        @Override
        public boolean again(long key) {
            again.add(key);
            return stored.contains(key) && stale.add(key);
        }

        @Override
        public boolean waits(long key) {
            return stale.contains(key);
        }
    }

    /** A road along x through the middle of cell 0, 0. */
    private static CellRoads road() {
        int length = 200;
        int[] xs = new int[length];
        int[] zs = new int[length];
        for (int station = 0; station < length; station++) {
            xs[station] = (20 + station) * CellRoads.UNITS;
            zs[station] = 100 * CellRoads.UNITS;
        }
        return new CellRoads(List.of(new CellRoads.Run(3, 0, length, xs, zs, new int[length], new byte[length], "", "")), List.of());
    }

    /** A session in which everything the road crosses is made with it, closed again. */
    private Stored madeWithRoad() {
        Source source = new Source();
        Stored tiles = new Stored();
        PredictedRoads roads = open(source, tiles, new boolean[] {true});
        step(roads, 1000L);
        source.asked.get(CellRoads.key(0, 0)).complete(road());
        PredictedRoads.touched(road()).forEach(tiles.stored::add);
        tiles.stored.add(TileKey.of(0, 2, 6));
        roads.flush();
        return tiles;
    }

    private static Stored sameLand(Stored before) {
        Stored later = new Stored();
        later.stored.addAll(before.stored);
        return later;
    }

    private PredictedRoads open(Source source, Stored tiles, boolean[] on) {
        return new PredictedRoads(folder, source, () -> on[0], tiles);
    }

    private static void step(PredictedRoads roads, long now) {
        roads.step(128.0, 128.0, 300.0f, now, Runnable::run);
    }

    @Test
    void theNearestCellsAreAskedFirstAndOnlyAFewAtOnce() {
        Source source = new Source();
        PredictedRoads roads = open(source, new Stored(), new boolean[] {true});
        step(roads, 1000L);
        assertEquals(8, source.asked.size(), "a few at a time");
        assertEquals(CellRoads.key(0, 0), source.asked.keySet().iterator().next(), "the cell the player is in first");
        step(roads, 1100L);
        assertEquals(8, source.asked.size(), "not again within half a second");
        source.asked.get(CellRoads.key(0, 0)).complete(CellRoads.NOTHING);
        step(roads, 2000L);
        assertEquals(9, source.asked.size(), "one more as one is answered");
    }

    @Test
    void tilesMadeBeforeTheAnswerAreMadeOnceMore() {
        Source source = new Source();
        Stored tiles = new Stored();
        PredictedRoads roads = open(source, tiles, new boolean[] {true});
        step(roads, 1000L);
        long crossed = TileKey.of(0, 2, 3);
        long parent = TileKey.of(1, 2, 1);
        long child = TileKey.child(parent, 0);
        long apart = TileKey.of(0, 2, 6);
        assertNull(roads.roads(crossed), "not known yet: the tile is made without roads");
        assertNull(roads.roads(parent));
        assertNull(roads.roads(apart));
        tiles.stored.add(crossed);
        source.asked.get(CellRoads.key(0, 0)).complete(road());
        assertTrue(tiles.stale.contains(crossed), "the stored tile the road crosses is made again");
        assertFalse(tiles.again.contains(apart), "a tile it doesn't come near is left");
        assertTrue(roads.madeTooEarly(parent), "a tile still being made when the answer came is made again once written");
        assertTrue(roads.madeTooEarly(child), "and the children made with it");
        assertFalse(roads.madeTooEarly(parent), "once");
        assertNotNull(roads.roads(crossed), "made again with the roads");
        assertFalse(roads.madeTooEarly(crossed), "which is then final");
        assertNull(roads.roads(TileKey.of(4, 0, 0)), "no roads at the levels too coarse for them");
    }

    @Test
    void aCellIsRememberedOnceItsTilesAreMadeWithItsRoads() throws Exception {
        Source source = new Source();
        Stored tiles = new Stored();
        long crossed = TileKey.of(0, 2, 3);
        tiles.stored.add(crossed);
        PredictedRoads roads = open(source, tiles, new boolean[] {true});
        step(roads, 1000L);
        source.asked.get(CellRoads.key(0, 0)).complete(road());
        source.asked.get(CellRoads.key(1, 0)).complete(CellRoads.NOTHING);
        roads.flush();
        assertTrue(Files.exists(folder.resolve("roads-applied.bin")), "written down before the tiles with the road are");
        tiles.stale.clear();
        roads.flush();

        Source later = new Source();
        Stored laterTiles = new Stored();
        laterTiles.stored.add(crossed);
        PredictedRoads again = open(later, laterTiles, new boolean[] {true});
        step(again, 1000L);
        long madeEarly = TileKey.of(0, 3, 3);
        assertNull(again.roads(madeEarly));
        laterTiles.stored.add(madeEarly);
        later.asked.get(CellRoads.key(0, 0)).complete(road());
        assertFalse(laterTiles.stale.contains(crossed), "a later session makes nothing again that already has its roads");
        assertTrue(laterTiles.stale.contains(madeEarly), "but what it made itself before the answer");
    }

    @Test
    void withoutMilestonesTheTilesWithRoadsAndNoOthersAreMadeAgain() {
        Stored before = madeWithRoad();
        Stored tiles = sameLand(before);
        PredictedRoads gone = new PredictedRoads(folder, null, () -> true, tiles);
        gone.open();
        assertEquals(new HashSet<>(PredictedRoads.touched(road())), tiles.stale, "every tile that shows the road, and only those");
        assertFalse(tiles.again.contains(TileKey.of(0, 2, 6)), "a tile of the cell without a road is left");

        // Closed before all of them were made: the rest is still known the next time.
        tiles.stale.remove(tiles.stale.iterator().next());
        gone.flush();
        assertTrue(Files.exists(folder.resolve("roads-applied.bin")));
        Stored next = sameLand(before);
        PredictedRoads still = new PredictedRoads(folder, null, () -> true, next);
        still.open();
        assertFalse(next.stale.isEmpty());
        next.stale.clear();
        still.flush();
        assertFalse(Files.exists(folder.resolve("roads-applied.bin")), "then there is nothing left to know");

        Stored last = sameLand(before);
        new PredictedRoads(folder, null, () -> true, last).open();
        assertTrue(last.again.isEmpty(), "and nothing is made again any more");
    }

    @Test
    void whenMilestonesComesBackTheRoadsArePutOnAgain() {
        Stored before = madeWithRoad();
        Stored without = sameLand(before);
        PredictedRoads gone = new PredictedRoads(folder, null, () -> true, without);
        gone.open();
        without.stale.clear();
        gone.flush();

        Source back = new Source();
        Stored tiles = sameLand(before);
        PredictedRoads roads = open(back, tiles, new boolean[] {true});
        roads.open();
        step(roads, 1000L);
        back.asked.get(CellRoads.key(0, 0)).complete(road());
        assertEquals(new HashSet<>(PredictedRoads.touched(road())), tiles.stale);
    }

    @Test
    void anotherPlanMakesTheOldRoadsTilesAndTheNewOnesAgain() {
        Stored before = madeWithRoad();
        CellRoads.Run old = road().runs().getFirst();
        int[] moved = new int[old.length()];
        Arrays.fill(moved, 200 * CellRoads.UNITS);
        CellRoads other = new CellRoads(List.of(new CellRoads.Run(3, 0, old.length(), old.xs(), moved, old.feet(), old.kinds(), "", "")), List.of());
        assertNotEquals(road().shape(), other.shape());
        assertEquals(road().shape(), road().shape());

        Source source = new Source();
        Stored tiles = sameLand(before);
        PredictedRoads roads = open(source, tiles, new boolean[] {true});
        roads.open();
        step(roads, 1000L);
        source.asked.get(CellRoads.key(0, 0)).complete(other);
        Set<Long> either = new HashSet<>(PredictedRoads.touched(road()));
        either.addAll(PredictedRoads.touched(other));
        assertEquals(either, new HashSet<>(tiles.again));
        tiles.stale.clear();
        roads.flush();

        // No roads at all: the settings of Milestones say so now.
        Source none = new Source();
        Stored later = sameLand(before);
        PredictedRoads off = open(none, later, new boolean[] {true});
        off.open();
        step(off, 1000L);
        none.asked.get(CellRoads.key(0, 0)).complete(CellRoads.NOTHING);
        assertEquals(new HashSet<>(PredictedRoads.touched(other)), new HashSet<>(later.again), "those of the last road, not of the one before it");
        later.stale.clear();
        off.flush();
        assertFalse(Files.exists(folder.resolve("roads-applied.bin")));
    }

    @Test
    void switchedOffInALaterSessionTheStoredRoadsGoToo() {
        Stored tiles = sameLand(madeWithRoad());
        Source source = new Source();
        PredictedRoads roads = open(source, tiles, new boolean[] {false});
        roads.open();
        step(roads, 1000L);
        assertEquals(new HashSet<>(PredictedRoads.touched(road())), tiles.stale);
        assertTrue(source.asked.isEmpty());
    }

    @Test
    void aFailedAnswerIsAskedForAgainLaterAndTheOthersGoOn() {
        Source source = new Source();
        PredictedRoads roads = open(source, new Stored(), new boolean[] {true});
        step(roads, 1000L);
        long failing = CellRoads.key(0, 0);
        source.asked.remove(failing).completeExceptionally(new IllegalStateException("no plan"));
        step(roads, 2000L);
        assertFalse(source.asked.containsKey(failing), "not at once");
        assertEquals(8, source.asked.size(), "another cell is asked in its place");
        for (long now = 3000L; now < 31_000L; now += 1000L) {
            source.asked.values().forEach(answer -> answer.complete(CellRoads.NOTHING));
            step(roads, now);
        }
        assertFalse(source.asked.containsKey(failing));
        step(roads, 32_000L);
        assertTrue(source.asked.containsKey(failing), "after half a minute");
        source.asked.remove(failing).completeExceptionally(new IllegalStateException("no plan"));
        step(roads, 63_000L);
        assertFalse(source.asked.containsKey(failing), "twice as long the second time");
        step(roads, 93_000L);
        source.asked.get(failing).complete(road());
        assertNotNull(roads.roads(TileKey.of(0, 2, 3)), "and its roads are there then");
    }

    @Test
    void aMilestonesWithoutTheCallIsNotAskedAgain() {
        int[] asked = {0};
        PredictedRoads roads = new PredictedRoads(folder, (x, z) -> {
            asked[0]++;
            throw new NoSuchMethodError("within");
        }, () -> true, new Stored());
        step(roads, 1000L);
        step(roads, 100_000L);
        assertEquals(1, asked[0]);
    }

    @Test
    void switchedOffTheRoadsAreTakenOffAgainAndNothingIsAsked() {
        Source source = new Source();
        Stored tiles = new Stored();
        boolean[] on = {true};
        PredictedRoads roads = open(source, tiles, on);
        step(roads, 1000L);
        source.asked.get(CellRoads.key(0, 0)).complete(road());
        long crossed = TileKey.of(0, 2, 3);
        tiles.stored.add(crossed);
        assertNotNull(roads.roads(crossed));
        on[0] = false;
        int asked = source.asked.size();
        step(roads, 2000L);
        assertTrue(tiles.stale.contains(crossed), "tiles that show a road are made again without it");
        assertNull(roads.roads(crossed));
        step(roads, 3000L);
        assertEquals(asked, source.asked.size(), "nothing is asked while it is off");

        PredictedRoads none = new PredictedRoads(folder, null, () -> true, tiles);
        none.step(0.0, 0.0, 300.0f, 1000L, command -> {
            throw new AssertionError("nothing runs where nothing plans roads");
        });
        assertNull(none.roads(crossed));
    }

    @Test
    void roadsAreAskedOnlyAsFarAsTheyAreDrawn() {
        assertEquals(2048.0f, PredictedRoads.reach(4096.0f, 128.0f), "Detail Low: as far as the levels that show roads go");
        assertEquals(4096.0f, PredictedRoads.reach(16384.0f, 2048.0f), "never past 4 km");
        assertEquals(1024.0f, PredictedRoads.reach(1024.0f, 256.0f), "nor past the Distance");
    }
}
