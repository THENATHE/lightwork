package com.thenathe.litelights.render.feature.clouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.layeredclouds.ChunkKey;
import com.thenathe.layeredclouds.LayeredBuild;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class LayeredViewTest {
    private static final double CHUNK = new ChunkKey(0, 0, 0, 0).widthBlocks();
    private static final double ORIGIN = 4 * CHUNK;
    private final LayeredView view = new LayeredView();

    /** Reversed depth, as the game draws the level. */
    private static Matrix4f lookingAlong(float x, float y, float z) {
        return new Matrix4f().perspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 20_000.0f, 0.05f, true)
            .lookAt(0.0f, 0.0f, 0.0f, x, y, z, 0.0f, 1.0f, 0.0f);
    }

    /** The camera over the origin, 100 blocks under the clouds' floor. */
    private IntList inView(LayeredBuild build, Matrix4f viewProjection) {
        return view.inView(build, viewProjection, 0.0, 100.0, 0.0);
    }

    private static LayeredBuild build(LayeredBuild.Chunk... chunks) {
        return new LayeredBuild((int) ORIGIN, (int) ORIGIN, new int[0], 0, List.of(chunks), Map.of(), true, 4, ORIGIN, ORIGIN, null, Map.of());
    }

    /** {@code east} and {@code south} in chunks from the camera's. */
    private static LayeredBuild.Chunk chunk(int east, int south, int firstFace, int faceCount) {
        return new LayeredBuild.Chunk(new ChunkKey(0, 0, 4 + east, 4 + south), firstFace, faceCount);
    }

    @Test
    void whatLiesBehindTheCameraIsLeftOut() {
        LayeredBuild build = build(chunk(0, 5, 0, 1000), chunk(0, -6, 1000, 2000));
        assertEquals(IntList.of(0, 1000), inView(build, lookingAlong(0.0f, 0.0f, 1.0f)));
        assertEquals(IntList.of(1000, 2000), inView(build, lookingAlong(0.0f, 0.0f, -1.0f)));
        assertTrue(inView(build, lookingAlong(0.0f, -1.0f, 0.01f)).isEmpty());
    }

    @Test
    void theCloudsOverheadAreInViewFromUnderThem() {
        assertEquals(IntList.of(0, 10), inView(build(chunk(0, 0, 0, 10)), lookingAlong(0.0f, 1.0f, 0.01f)));
    }

    @Test
    void neighboursInTheListAreOneDraw() {
        LayeredBuild build = build(chunk(0, 5, 0, 1000), chunk(0, 6, 1000, 10), chunk(0, -6, 1010, LayeredView.SMALLEST_GAP),
            chunk(0, 7, 1010 + LayeredView.SMALLEST_GAP, 20));
        assertEquals(IntList.of(0, 1030 + LayeredView.SMALLEST_GAP), inView(build, lookingAlong(0.0f, 0.0f, 1.0f)));
    }

    @Test
    void aWideGapSplitsTheDraw() {
        LayeredBuild build = build(chunk(0, 5, 0, 1000), chunk(0, -6, 1000, LayeredView.SMALLEST_GAP + 1), chunk(0, 7, 1001 + LayeredView.SMALLEST_GAP, 20));
        IntList runs = inView(build, lookingAlong(0.0f, 0.0f, 1.0f));
        assertEquals(IntList.of(0, 1000, 1001 + LayeredView.SMALLEST_GAP, 20), runs);
        assertEquals(1020, LayeredView.faces(runs));
    }

    @Test
    void chunksWithoutFacesAreNoDraw() {
        assertTrue(inView(build(chunk(0, 5, 0, 0)), lookingAlong(0.0f, 0.0f, 1.0f)).isEmpty());
    }
}
