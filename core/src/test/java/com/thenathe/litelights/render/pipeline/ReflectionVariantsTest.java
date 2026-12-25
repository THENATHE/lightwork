package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class ReflectionVariantsTest {
    private static boolean mirrors(String shader, String... flags) {
        return ReflectionVariants.mirrors(shader, Set.of(flags));
    }

    @Test
    void terrainMirrorsHoweverItIsDrawn() {
        assertTrue(mirrors("litelights:core/terrain"));
        assertTrue(mirrors("litelights:sodium/block_layer_opaque"));
        assertTrue(mirrors("litelights:sodium/block_layer_opaque", "OIT_ACCUMULATE"));
    }

    @Test
    void ofFarTerrainOnlyTheWaterDoes() {
        assertTrue(mirrors("litelights:farterrain/far_land", "LITE_FAR_WATER"));
        assertFalse(mirrors("litelights:farterrain/far_land"));
    }

    @Test
    void theRestIsLeftAlone() {
        assertFalse(mirrors("minecraft:core/terrain"), "the game's own shader, after a failed compile");
        assertFalse(mirrors("litelights:core/entity"));
        assertFalse(mirrors("litelights:core/terrain", "LITELIGHTS_SHADOW_CASTER"));
        assertFalse(mirrors("litelights:core/terrain", "OIT_ALPHA_ONLY"));
        assertFalse(mirrors("litelights:core/terrain", ReflectionVariants.DEFINE), "it is one already");
    }
}
