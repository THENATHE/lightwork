package com.thenathe.lightwork.render.feature.particles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Mist field and its helpers (fog097): how the noise drifts, how thick the field is for what
 * the old puffs added, and where the mist banks lift.
 */
class HazeTest {
    @Test
    void theDriftFollowsTheWindWrapsWithoutAJumpAndStopsWithTheTicks() {
        HazeDrift drift = new HazeDrift();
        Vector4f out = new Vector4f(0.0f, 0.0f, 0.0f, 7.0f);
        drift.tick(0.5f, -0.25f);
        drift.write(out, 1.0f);
        assertEquals(0.5f, out.x, 1.0e-6f);
        assertEquals(-0.25f, out.z, 1.0e-6f);
        assertEquals(7.0f, out.w, "w is someone else's");
        // Through a wrap, a frame halfway into the next tick is half a tick's travel on, as the
        // shaders see it (positions repeat every 2048 blocks), and the two ticks never straddle it.
        for (int i = 0; i < 5000; i++) {
            drift.write(out, 1.0f);
            float before = out.x;
            drift.tick(0.5f, -0.25f);
            drift.write(out, 0.5f);
            double moved = Math.floorMod(Math.round((out.x - before) * 1000.0), Math.round(HazeDrift.WRAP * 1000.0)) / 1000.0;
            assertEquals(0.25, moved, 1.0e-3);
            drift.write(out, 0.0f);
            float start = out.x;
            drift.write(out, 1.0f);
            assertEquals(0.5f, out.x - start, 1.0e-3f, "the two ticks are wrapped together");
        }
        assertTrue(Math.abs(drift.x()) < HazeDrift.WRAP);
        // No ticks (the game paused): the frame value doesn't change, whatever the partial tick.
        drift.write(out, 0.3f);
        float paused = out.x;
        drift.write(out, 0.3f);
        assertEquals(paused, out.x);
    }

    @Test
    void theFieldIsAsThickAsThePuffsItReplaced() {
        // Twice the puffs, or twice as opaque: twice the extinction; twice the volume: half.
        float base = HazeField.extinction(1.6f, 220, 0.13f, 7.5f, HazeField.ring(7.0f, 31.0f), 6.0f);
        assertTrue(base > 0.005f && base < 0.2f, "rain mist extinction " + base);
        assertEquals(2.0f * base, HazeField.extinction(3.2f, 220, 0.13f, 7.5f, HazeField.ring(7.0f, 31.0f), 6.0f), 1.0e-6f);
        assertEquals(2.0f * base, HazeField.extinction(1.6f, 220, 0.26f, 7.5f, HazeField.ring(7.0f, 31.0f), 6.0f), 1.0e-6f);
        assertEquals(0.5f * base, HazeField.extinction(1.6f, 220, 0.13f, 7.5f, HazeField.ring(7.0f, 31.0f), 12.0f), 1.0e-6f);
        assertEquals(0.0f, HazeField.extinction(1.6f, 220, 0.13f, 7.5f, 0.0f, 6.0f));
        assertEquals((float) (Math.PI * (31.0 * 31.0 - 7.0 * 7.0)), HazeField.ring(7.0f, 31.0f), 1.0e-2f);
    }

    @Test
    void thickHazeStopsAddingUpInTheField() {
        // Light haze passes nearly unchanged; a blizzard's pile of puffs much less than its sum.
        assertEquals(0.01f, HazeField.saturated(0.01f), 0.001f);
        float previous = 0.0f;
        for (float extinction = 0.01f; extinction < 3.0f; extinction += 0.01f) {
            float saturated = HazeField.saturated(extinction);
            assertTrue(saturated > previous && saturated <= extinction, "rises, never above what was offered");
            previous = saturated;
        }
        assertTrue(HazeField.saturated(1.65f) < 0.4f, "a blizzard no longer closes the view in within a block");
    }

    @Test
    void mistBanksLiftByAFewBlocksAndRepeatWithTheDrift() {
        float highest = 0.0f;
        int lifted = 0;
        int cells = 0;
        for (int x = -300; x < 300; x += 3) {
            for (int z = -300; z < 300; z += 3) {
                float lift = FieldGround.bankLift(x, z, 0.0, 0.0);
                assertTrue(lift >= 0.0f && lift <= 3.0f);
                highest = Math.max(highest, lift);
                lifted += lift > 0.5f ? 1 : 0;
                cells++;
            }
        }
        assertTrue(highest > 2.5f, "some banks rise nearly the whole way");
        float share = lifted / (float) cells;
        assertTrue(share > 0.15f && share < 0.6f, "banks over part of the land, not all of it: " + share);
        // The drift wraps every 2048 blocks; the banks wrap with it, so they never jump.
        assertEquals(FieldGround.bankLift(10, 20, 100.0, 50.0), FieldGround.bankLift(10, 20, 100.0 + 2048.0, 50.0), 1.0e-5f);
        // Drifting moves the pattern with the drift.
        assertEquals(FieldGround.bankLift(10, 20, 0.0, 0.0), FieldGround.bankLift(10 + 16, 20, 64.0, 0.0), 1.0e-5f);
    }

    /**
     * Over the border between rain and a desert the mist turns into dust within a few seconds. Its
     * pattern may change shape then but not travel, wherever in the world it is.
     */
    @Test
    void theMistKeepsItsPlaceWhileItTurnsToDust() throws IOException {
        String shader = Files.readString(Path.of("src/main/resources/assets/lightwork/shaders/post/mist_field.fsh"));
        double streak = constant(shader, "DUST_STREAK");
        double contrast = constant(shader, "DUST_STREAK_CONTRAST");
        double most = 0.0;
        for (double x = 3.0; x < HazeDrift.WRAP; x += 41.0) {
            for (double dust = 0.0; dust < 1.0; dust += 0.05) {
                most = Math.max(most, Math.abs(streaks(x, dust + 0.05, streak, contrast) - streaks(x, dust, streak, contrast)));
            }
        }
        assertTrue(most < 0.08, "changes by up to " + most + " of the noise's range a tick");
        for (double x = 0.0; x < 64.0; x += 1.7) {
            assertEquals(streaks(x, 1.0, streak, contrast), streaks(x + HazeDrift.WRAP, 1.0, streak, contrast), 1.0e-9, "no seam where positions wrap");
        }
    }

    /** lightwork_field_streaks in mist_field.fsh along the wind, on a line of noise. */
    private static double streaks(double x, double dust, double streak, double contrast) {
        double mean = 0.5 * (noise(x - streak * dust) + noise(x + streak * dust));
        return 0.5 + (mean - 0.5) * (1.0 + contrast * dust);
    }

    /** Smooth noise on cells of 16 blocks, repeating every 2048 as the shaders' does. */
    private static double noise(double x) {
        double cell = Math.floor(x / 16.0);
        double f = x / 16.0 - cell;
        double blend = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
        return hash((long) cell) * (1.0 - blend) + hash((long) cell + 1) * blend;
    }

    private static double hash(long cell) {
        return new Random(Math.floorMod(cell, 128) * 7919L).nextDouble();
    }

    private static double constant(String shader, String name) {
        Matcher matcher = Pattern.compile("const float " + name + " = ([0-9.]+);").matcher(shader);
        assertTrue(matcher.find(), name + " is in the shader");
        return Double.parseDouble(matcher.group(1));
    }
}
