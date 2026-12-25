package com.thenathe.litelights.render.material;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The sprite-name rules for sprites no block model claims. */
class MaterialClassifierNamesTest {
    @Test
    void connectedGlassSpritesAreGlass() {
        // Continuity's connected glass: weather on glass and glint need them to stay glass.
        assertEquals(MaterialIds.GLASS, MaterialClassifier.forSpriteName("optifine/ctm/default/glass/white/12"));
        assertEquals(MaterialIds.GLASS, MaterialClassifier.forSpriteName("block/glass_pane_top"));
    }

    @Test
    void fluidAndMetalNamesStillWin() {
        assertEquals(MaterialIds.WATER, MaterialClassifier.forSpriteName("block/water_still"));
        assertEquals(MaterialIds.METAL, MaterialClassifier.forSpriteName("block/iron_block"));
        assertEquals(MaterialIds.DEFAULT, MaterialClassifier.forSpriteName("block/stone"));
    }

    @Test
    void polishedStoneIsToldByItsName() {
        assertTrue(MaterialClassifier.isPolished("block/polished_andesite"));
        assertTrue(MaterialClassifier.isPolished("block/quartz_block_top"));
        assertTrue(MaterialClassifier.isPolished("block/blue_glazed_terracotta"));
        assertFalse(MaterialClassifier.isPolished("block/nether_quartz_ore"));
        assertFalse(MaterialClassifier.isPolished("block/stone"));
        assertFalse(MaterialClassifier.isPolished("block/crying_obsidian"));
    }
}
