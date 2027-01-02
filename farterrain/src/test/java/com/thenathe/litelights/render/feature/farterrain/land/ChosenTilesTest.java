package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The chosen tiles as the session keeps them: one walk's after another, with meshes coming and going in between. */
class ChosenTilesTest {
    private static final long A = TileKey.of(0, 0, 0);
    private static final long B = TileKey.of(1, 3, -2);
    private static final long C = TileKey.of(2, -5, 7);

    private final Long2ObjectOpenHashMap<MeshEntry> meshes = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<MeshEntry> walked = new Long2ObjectOpenHashMap<>();
    private List<MeshEntry> changes = new ArrayList<>();
    private ChosenTiles chosen = new ChosenTiles();

    private MeshEntry mesh(long key, int quads) {
        MeshEntry entry = new MeshEntry(key, 1, 0, quads, new int[FarMesh.BUCKETS], new int[FarMesh.BUCKETS], 10, 20 + quads, -64, 0b1111, null, null);
        meshes.put(key, entry);
        changes.add(entry);
        return entry;
    }

    private void letGo(long key) {
        MeshEntry entry = meshes.remove(key);
        entry.letGo = true;
        changes.add(entry);
    }

    /** A walk that chooses these, nearest first; its choice isn't followed up yet. */
    private ChosenTiles walk(long... keys) {
        ChosenTiles.bringUpToDate(walked, changes);
        changes = new ArrayList<>();
        List<MeshEntry> tiles = new ArrayList<>();
        DoubleArrayList distances = new DoubleArrayList();
        int[] order = new int[keys.length];
        for (int i = 0; i < keys.length; i++) {
            // Found the other way round, as a walk finds them in any order.
            tiles.addFirst(walked.get(keys[i]));
            distances.addFirst((double) i);
            order[i] = keys.length - 1 - i;
        }
        ChosenTiles filled = new ChosenTiles();
        filled.fill(tiles, distances, order, chosen, walked);
        return filled;
    }

    private void choose(long... keys) {
        ChosenTiles filled = walk(keys);
        filled.follow(changes, walked, meshes);
        chosen = filled;
    }

    private LongList appeared() {
        LongList keys = new LongArrayList();
        chosen.appeared.forEach((int place) -> keys.add(chosen.key(place)));
        return keys;
    }

    @Test
    void tilesAreInOrderWithTheirBoxes() {
        mesh(A, 1);
        MeshEntry b = mesh(B, 2);
        choose(B, A);
        assertEquals(2, chosen.size());
        assertSame(b, chosen.entry(0));
        assertEquals(B, chosen.key(0));
        assertEquals(0.0, chosen.distance(0));
        assertEquals(1.0, chosen.distance(1));
        assertEquals(TileKey.originX(B), chosen.minX(0));
        assertEquals(TileKey.originZ(B), chosen.minZ(0));
        assertEquals(TileKey.span(1), chosen.span(0));
        assertEquals(10, chosen.lowestY(0));
        assertEquals(22, chosen.highestY(0));
        assertTrue(chosen.contains(A));
        assertFalse(chosen.contains(C));
    }

    @Test
    void onlyTilesThatCameOrWentAreToldAndFadesCarryOn() {
        mesh(A, 1);
        mesh(B, 1);
        mesh(C, 1);
        choose(A, B);
        assertEquals(LongList.of(A, B), appeared());
        chosen.fadeUntil(0, 500L);
        chosen.fadeUntil(1, 700L);

        choose(C, B);
        assertEquals(LongList.of(C), appeared());
        assertEquals(LongList.of(A), chosen.left);
        assertEquals(700L, chosen.fadingUntil(1));

        choose(A, C, B);
        assertEquals(LongList.of(A), appeared());
        assertTrue(chosen.left.isEmpty());
    }

    @Test
    void aReplacedMeshIsTheSameTile() {
        mesh(A, 1);
        mesh(B, 1);
        choose(A, B);
        chosen.fadeUntil(0, 500L);
        mesh(A, 2);
        MeshEntry newest = mesh(A, 3);
        choose(B, A);
        assertSame(newest, chosen.entry(1));
        assertTrue(chosen.appeared.isEmpty());
        assertTrue(chosen.left.isEmpty());
        assertEquals(500L, chosen.fadingUntil(1));
    }

    @Test
    void aMeshReplacedDuringTheWalkIsDrawnAsItIsNow() {
        mesh(A, 1);
        choose(A);
        ChosenTiles filled = walk(A);
        mesh(A, 5);
        MeshEntry newest = mesh(A, 6);
        filled.follow(changes, walked, meshes);
        chosen = filled;
        assertSame(newest, chosen.entry(0));
        assertEquals(26, chosen.highestY(0));
        choose(A);
        assertTrue(chosen.appeared.isEmpty());
        assertTrue(chosen.left.isEmpty());
    }

    @Test
    void aMeshLetGoDuringTheWalkIsNotDrawn() {
        mesh(A, 1);
        mesh(B, 1);
        choose(A, B);
        ChosenTiles filled = walk(A, B);
        letGo(A);
        filled.follow(changes, walked, meshes);
        chosen = filled;
        assertNull(chosen.entry(0));
        assertSame(meshes.get(B), chosen.entry(1));
        choose(B);
        assertEquals(LongList.of(A), chosen.left);
        assertNull(meshes.get(A));
    }

    @Test
    void aTileMeshedAgainAfterItWasLetGoAppears() {
        mesh(A, 1);
        choose(A);
        letGo(A);
        choose();
        assertEquals(LongList.of(A), chosen.left);
        mesh(A, 1);
        choose(A);
        assertEquals(LongList.of(A), appeared());
    }

    @Test
    void aMeshNowEmptyIsNotDrawn() {
        mesh(A, 1);
        ChosenTiles filled = walk(A);
        mesh(A, 0);
        filled.follow(changes, walked, meshes);
        assertNull(filled.entry(0));
    }
}
