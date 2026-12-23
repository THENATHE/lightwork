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
}
