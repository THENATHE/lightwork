package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.VibrancySettings;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TracedQualityTest {
    private static List<TracedQuality> all() {
        var found = new ArrayList<TracedQuality>();
        for (int rays = TracedQuality.MIN_RAYS; rays <= TracedQuality.MAX_RAYS; rays += 48) {
            for (int bounces = 1; bounces <= TracedQuality.MAX_BOUNCES; bounces++) {
                found.add(TracedQuality.of(rays, bounces));
            }
        }
        return found;
    }

    @Test
    @DisplayName("the defaults are what they were before they could be changed")
    void defaultsAreWhatTheyWere() {
        assertEquals(new TracedQuality(12, 2), TracedQuality.fromSettings());
        assertEquals(1, TracedQuality.fromSettings().reach());
        assertEquals(0, TracedQuality.fromSettings().reachOfBlocks());
    }

    @Test
    @DisplayName("every step of the settings is a whole number of rounds")
    void everyStepOfTheSettingsIsAWholeNumberOfRounds() {
        float rays = VibrancySettings.bounceRays;
        try {
            for (int step = 1; step <= 16; step++) {
                VibrancySettings.bounceRays = step * 0.25F;
                for (int bounces = 0; bounces <= TracedQuality.MAX_BOUNCES; bounces++) {
                    VibrancySettings.bounces = bounces;
                    assertEquals(new TracedQuality(3 * step, bounces == 0 ? 2 : bounces - 1), TracedQuality.fromSettings());
                }
            }
        } finally {
            VibrancySettings.bounceRays = rays;
            VibrancySettings.bounces = VibrancySettings.AUTOMATIC;
        }
    }

    @Test
    @DisplayName("numbers out of range are brought back into it")
    void numbersOutOfRangeAreLimited() {
        assertEquals(new TracedQuality(3, 0), TracedQuality.of(0, 0));
        assertEquals(new TracedQuality(48, 5), TracedQuality.of(1_000_000, 100));
        assertEquals(new TracedQuality(6, 1), TracedQuality.of(100, 2));
    }

    @Test
    @DisplayName("the number of a round fits into its byte")
    void theNumberOfARoundFitsIntoItsByte() {
        for (TracedQuality quality : all()) {
            assertTrue(quality.rounds() <= 255);
            assertTrue(quality.rounds() >= 1);
        }
    }

    @Test
    @DisplayName("no stage waits for one that comes later")
    void noStageWaitsForOneThatComesLater() {
        for (TracedQuality quality : all()) {
            for (int stage = TracedQuality.LIGHT; stage <= quality.filter(); stage++) {
                assertTrue(quality.requiredStage(stage) <= stage);
            }

            // rays need the last bounce everywhere, but not the pages of others
            assertEquals(quality.gather(), quality.requiredStage(quality.filter() - 1));
            assertEquals(quality.filter(), quality.requiredStage(quality.filter()));
        }
    }

    @Test
    @DisplayName("changing the quality keeps what both have in common and nothing else")
    void changingKeepsWhatBothHaveInCommon() {
        TracedQuality standard = TracedQuality.of(192, 3);
        // other rays: the light that surfaces send out is still right
        assertEquals(standard.gather(), standard.commonStages(TracedQuality.of(768, 3)));
        // one more pass takes the place of the first round
        assertEquals(standard.gather(), standard.commonStages(TracedQuality.of(192, 6)));
        assertEquals(TracedQuality.of(192, 1).gather(), standard.commonStages(TracedQuality.of(192, 1)));

        for (TracedQuality from : all()) {
            for (TracedQuality to : all()) {
                assertTrue(from.commonStages(to) <= Math.min(from.gather(), to.gather()));
                assertEquals(from.commonStages(to), to.commonStages(from));
            }
        }
    }

    @Test
    @DisplayName("light passed on from further away arrives later")
    void lightFromFurtherAwayArrivesLater() {
        for (TracedQuality quality : all()) {
            assertEquals(TracedQuality.BOUNCE, quality.stageReachedFrom(1));
            for (int distance = 2; distance <= quality.reach(); distance++) {
                assertTrue(quality.stageReachedFrom(distance) >= quality.stageReachedFrom(distance - 1));
                assertTrue(quality.stageReachedFrom(distance) <= quality.gather());
            }
            // a change is never followed further than sections are lit
            assertTrue(quality.reach() <= TracedSurfaces.RADIUS);
            assertTrue(quality.reachOfBlocks() <= quality.reach());
        }
    }

    @Test
    @DisplayName("bounces need little graphics memory and rays none")
    void memory() {
        long eachPass = 512L * 327 * 8;
        assertEquals(eachPass, TracedQuality.textureBytes(3) - TracedQuality.textureBytes(2));
        long standard = TracedQuality.textureBytes(2);
        assertTrue(standard > 70_000_000 && standard < 73_000_000, "" + standard);
        assertEquals(standard + 3 * eachPass, TracedQuality.textureBytes(TracedQuality.of(768, TracedQuality.MAX_BOUNCES).passes()));
        assertEquals(standard - 2 * eachPass, TracedQuality.textureBytes(TracedQuality.of(48, 1).passes()));
    }
}
