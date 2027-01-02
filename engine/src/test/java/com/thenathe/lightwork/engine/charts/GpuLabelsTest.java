package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class GpuLabelsTest {
    private static final GpuPart HAND = GpuPart.at("level/hand");

    @Test
    void knowsThePassesOfTheGameAndOfLightwork() {
        assertEquals("frame.level", GpuLabels.ofPass("Main", GpuLabels.LEVEL).path());
        assertEquals("frame.gui", GpuLabels.ofPass("GUI before blur", GpuLabels.GUI).path());
        assertEquals("frame.level.Lightwork.sun shadows.rays", GpuLabels.ofPass("Lightwork shadow rays", GpuLabels.LEVEL).path());
        assertEquals("frame.level.Lightwork.picture.bloom", GpuLabels.ofPass("Lightwork bloom down 3", GpuLabels.LEVEL).path());
        assertEquals("frame.level.Lightwork.what rays hit.block grid", GpuLabels.ofPass("block grid", GpuLabels.LEVEL).path());
    }

    @Test
    void sunbeamsAreOnePartWhicheverWayTheyAreDrawn() {
        String sunbeams = "frame.level.Lightwork.mist and sunbeams.sunbeams.";
        assertEquals(sunbeams + "through the air", GpuLabels.ofPass("Lightwork light rays", GpuLabels.LEVEL).path());
        assertEquals(sunbeams + "through the air", GpuLabels.ofPass("Lightwork light shafts smoothing", GpuLabels.LEVEL).path());
        assertEquals(sunbeams + "onto the picture", GpuLabels.ofPass("Lightwork light rays composite", GpuLabels.LEVEL).path());
        assertEquals(sunbeams + "onto the picture", GpuLabels.ofPass("Lightwork light shafts composite", GpuLabels.LEVEL).path());
    }

    @Test
    void groupsBelongToTheTerrainPassTheyAreIn() {
        GpuPart solid = GpuLabels.ofGroup("Terrain layer: solid", GpuLabels.LEVEL);
        assertEquals("frame.level.terrain.solid", solid.path());
        assertEquals("frame.level.terrain.cutout", GpuLabels.ofPass("terrain, cutout", solid).path());
        assertEquals("frame.level.terrain.cutout, depth first", GpuLabels.ofPass("terrain, cutout depth", solid).path());
        assertEquals("frame.level.mobs and features.mobs and block entities", GpuLabels.ofGroup("Entity Model", GpuLabels.LEVEL).path());
    }

    @Test
    void theSkyHasAPassOfItsOwn() {
        GpuPart sky = GpuLabels.ofPass("Sky", GpuLabels.LEVEL);
        assertEquals("frame.level.sky", GpuLabels.ofGroup("Sky", sky).path());
        assertEquals("frame.level.sky.Stars", GpuLabels.ofGroup("Stars", sky).path());
        assertEquals("frame.level.sky.Lightwork's sky", GpuLabels.ofGroup("Lightwork sky", sky).path());
    }

    @Test
    void anItemInTheHandIsTheHands() {
        assertEquals("frame.level.hand.Item", GpuLabels.ofGroup("Item", HAND).path());
    }

    @Test
    void passesOfOtherModsKeepTheirNames() {
        assertEquals("frame.level.other passes.Somebody's pass", GpuLabels.ofPass("Somebody's pass", GpuLabels.LEVEL).path());
        assertEquals("frame.gui.other passes.Somebody's map", GpuLabels.ofPass("Somebody's map", GpuLabels.GUI).path());
        assertEquals("frame.other passes.Somebody's start", GpuLabels.ofPass("Somebody's start", GpuPart.FRAME).path());
        assertEquals("frame.level.Lightwork.other passes.something new", GpuLabels.ofPass("Lightwork something new", GpuLabels.LEVEL).path());
    }

    @Test
    void labelsThatNeverEndDontFillTheMemory() {
        GpuPart part = GpuPart.at("level/other passes/numbered");
        GpuPart last = part;
        for (int number = 0; number < 1000; number++) {
            last = part.part("number " + number);
        }
        assertSame(part, last);
        assertNotEquals(part, part.part("number 0"));
    }
}
