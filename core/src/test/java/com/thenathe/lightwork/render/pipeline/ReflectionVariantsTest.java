package com.thenathe.lightwork.render.pipeline;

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
        assertTrue(mirrors("lightwork:core/terrain"));
        assertTrue(mirrors("lightwork:sodium/block_layer_opaque"));
        assertTrue(mirrors("lightwork:sodium/block_layer_opaque", "OIT_ACCUMULATE"));
    }

    @Test
    void ofFarTerrainOnlyTheWaterDoes() {
        assertTrue(mirrors("lightwork:farterrain/far_land", "LIGHTWORK_FAR_WATER"));
        assertFalse(mirrors("lightwork:farterrain/far_land"));
    }

    @Test
    void theRestIsLeftAlone() {
        assertFalse(mirrors("minecraft:core/terrain"), "the game's own shader, after a failed compile");
        assertFalse(mirrors("lightwork:core/entity"));
        assertFalse(mirrors("lightwork:core/terrain", "LIGHTWORK_SHADOW_CASTER"));
        assertFalse(mirrors("lightwork:core/terrain", "OIT_ALPHA_ONLY"));
        assertFalse(mirrors("lightwork:core/terrain", ReflectionVariants.DEFINE), "it is one already");
    }
}
