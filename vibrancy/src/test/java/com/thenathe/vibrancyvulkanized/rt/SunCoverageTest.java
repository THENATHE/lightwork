package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SunCoverageTest {
    private static final SectionPos CENTER = SectionPos.of(10, 4, -7);

    @Test
    @DisplayName("it goes as far as the scene does when all of that is there")
    void itGoesAsFarAsTheSceneDoes() {
        SunCoverage box = SunCoverage.around(CENTER, (x, y, z) -> true);

        assertEquals(new SunCoverage(5, 0, -12, 15, 8, -2), box);
        assertTrue(box.isComplete(CENTER));
        assertFalse(box.isComplete(SectionPos.of(11, 4, -7)));
    }

    @Test
    @DisplayName("without terrain it is the same box as with all of it")
    void withoutTerrainItIsTheSameBox() {
        assertEquals(SunCoverage.around(CENTER, (x, y, z) -> true), SunCoverage.withoutTerrain(CENTER));
    }

    @Test
    @DisplayName("nothing is covered while the camera's own section is missing")
    void nothingIsCoveredWithoutTheCamerasSection() {
        assertNull(SunCoverage.around(CENTER, (x, y, z) -> x != 10 || y != 4 || z != -7));
    }

    @Test
    @DisplayName("a missing layer only holds back its own side")
    void aMissingLayerOnlyHoldsBackItsOwnSide() {
        assertEquals(new SunCoverage(5, 0, -12, 14, 8, -2), SunCoverage.around(CENTER, (x, y, z) -> x < 15));
        assertEquals(new SunCoverage(5, 0, -12, 15, 7, -2), SunCoverage.around(CENTER, (x, y, z) -> y < 8));
    }

    @Test
    @DisplayName("nothing in the box is missing")
    void nothingInTheBoxIsMissing() {
        SunCoverage box = SunCoverage.around(CENTER, (x, y, z) -> x != 12 || y != 5 || z != -9);

        boolean isInside = box.minX() <= 12 && box.maxX() >= 12 && box.minY() <= 5 && box.maxY() >= 5 && box.minZ() <= -9 && box.maxZ() >= -9;
        assertFalse(isInside);
        assertFalse(box.isComplete(CENTER));
    }

    @Test
    @DisplayName("the sides are far enough away for the reach, wherever in its section the camera is")
    void theSidesAreFarEnoughAway() {
        assertTrue(SunCoverage.RADIUS * 16 >= SunCoverage.REACH + 16);
        assertTrue(SunCoverage.RADIUS_Y * 16 >= SunCoverage.REACH);
    }

    @Test
    @DisplayName("without maps the scene goes past the reach of shadows on every side")
    void withoutMapsTheSceneGoesPastTheReach() {
        SunCoverage box = SunCoverage.everything(CENTER, 192, -4, 19);

        assertTrue((box.maxZ() - CENTER.z()) * 16 >= 192 + 16);
        assertTrue((CENTER.z() - box.minZ()) * 16 >= 192 + 16);
        assertTrue(box.maxX() - CENTER.x() > box.maxZ() - CENTER.z(), "the sun rises and sets to the east and west");
        assertTrue(box.minY() < -4 && box.maxY() > 19);

        SunCoverage fromAbove = SunCoverage.everything(SectionPos.of(10, 40, -7), 192, -4, 19);
        assertTrue(fromAbove.maxY() > 40, "a camera above the world is still inside");
    }

    @Test
    @DisplayName("without maps rays are certain of everything up to the reach, however high the camera is")
    void withoutMapsRaysAreCertainUpToTheReach() {
        SunCoverage box = SunCoverage.everything(CENTER, 192, -4, 19);

        for (double y : new double[] {-60, 70, 310}) {
            double farthest = Math.hypot(192, Math.max(y + 64, 320 - y));
            assertTrue(box.reachWithoutMaps(192, y) * 0.75 >= farthest);
        }
    }
}
