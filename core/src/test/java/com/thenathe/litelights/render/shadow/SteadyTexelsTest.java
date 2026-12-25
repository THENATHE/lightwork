package com.thenathe.litelights.render.shadow;

import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteadyTexelsTest {
    private static final double RADIUS = 240.0;
    private static final int SIZE = 4096;
    private static final double TEXEL = RADIUS * 2.0 / SIZE;
    /** What the sun turns in a frame at normal speed and a hundred frames a second. */
    private static final double FRAME_DEGREES = 0.003;

    private static Vector3f light(double degrees) {
        double angle = Math.toRadians(degrees);
        return new Vector3f((float) -Math.sin(angle), (float) Math.cos(angle), 0.0f);
    }

    /** Where a place in the world lies on the map, in texels. */
    private static double texelAcross(LightSpace space, Vector3d place) {
        Vector3d anchor = space.anchor();
        Vector4f onMap = new Vector4f((float) (place.x - anchor.x), (float) (place.y - anchor.y), (float) (place.z - anchor.z), 1.0f)
            .mul(space.viewProjection());
        return (onMap.x * 0.5 + 0.5) * SIZE;
    }

    /** How far the grid has moved below a place, at most half a texel either way. */
    private static double shift(double before, double after) {
        double moved = after - before;
        return Math.abs(moved - Math.rint(moved));
    }

    private static double largestShift(SteadyTexels texels, Vector3d start, double blocksPerFrame) {
        LightSpace space = new LightSpace();
        double largest = 0.0;
        double before = 0.0;
        for (int frame = 0; frame < 600; frame++) {
            Vector3d camera = new Vector3d(start).add(frame * blocksPerFrame, 0.0, 0.0);
            Vector3d block = new Vector3d(Math.floor(camera.x), camera.y, camera.z);
            space.set(light(30.0 + frame * FRAME_DEGREES), camera, RADIUS, SIZE, 700.0f, true, texels);
            double now = texelAcross(space, block);
            if (frame > 0) {
                Vector3d sameBlock = new Vector3d(Math.floor(camera.x - blocksPerFrame), camera.y, camera.z);
                largest = Math.max(largest, shift(before, texelAcross(space, sameBlock)));
            }
            before = now;
        }
        return largest;
    }

    @Test
    void theGridStaysPutBesideTheCameraWhileTheLightTurns() {
        assertTrue(largestShift(new SteadyTexels(), new Vector3d(12_345.6, 70.0, -8_000.2), 0.0) < 0.02, "standing still");
    }

    @Test
    void walkingFarDoesntMakeItJump() {
        // 600 frames at a tenth of a block take the camera past the place the grid turns around, twice
        assertTrue(largestShift(new SteadyTexels(), new Vector3d(12_345.6, 70.0, -8_000.2), 0.12) < 0.05, "walking");
    }

    @Test
    void theWorldsGridWouldJump() {
        assertTrue(largestShift(null, new Vector3d(12_345.6, 70.0, -8_000.2), 0.0) > 0.25, "which is what this is for");
    }

    @Test
    void theMapStaysCentredOnTheCamera() {
        SteadyTexels texels = new SteadyTexels();
        LightSpace space = new LightSpace();
        for (int frame = 0; frame < 200; frame++) {
            Vector3d camera = new Vector3d(500.0 + frame * 1.7, 64.0, 30.0 - frame);
            space.set(light(-40.0 + frame), camera, RADIUS, SIZE, 700.0f, true, texels);
            assertTrue(space.anchor().distance(camera) <= TEXEL * 1.5, "frame " + frame);
        }
    }

    @Test
    void aLightThatStandsStillGetsTheSameTexels() {
        SteadyTexels texels = new SteadyTexels();
        LightSpace space = new LightSpace();
        Vector3d block = new Vector3d(100.0, 64.0, 100.0);
        space.set(light(20.0), new Vector3d(100.3, 64.0, 100.0), RADIUS, SIZE, 700.0f, true, texels);
        double before = texelAcross(space, block);
        space.set(light(20.0), new Vector3d(150.9, 64.0, 100.0), RADIUS, SIZE, 700.0f, true, texels);
        assertEquals(0.0, shift(before, texelAcross(space, block)), 0.01);
    }
}
