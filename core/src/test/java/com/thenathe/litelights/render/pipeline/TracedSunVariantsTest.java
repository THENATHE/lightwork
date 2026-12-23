package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class TracedSunVariantsTest {
    private static boolean asks(String shader, String... flags) {
        return TracedSunVariants.asksForTheSun(Identifier.parse(shader), Set.of(flags));
    }

    @Test
    void whatShadesTheWorldGetsRays() {
        assertTrue(asks("litelights:sodium/block_layer_opaque"));
        assertTrue(asks("litelights:sodium/block_layer_opaque", "LITE_AMBIENT_HOOK", "TRACED_LIGHT"));
        assertTrue(asks("litelights:core/entity"));
        assertTrue(asks("litelights:core/item"));
        assertTrue(asks("litelights:core/block"));
    }

    @Test
    void addedLightGetsThemWhereItSharesTheWorldsShadows() {
        assertTrue(asks("vibrancy:sky_light/render", "SHARED_SUN"));
        assertFalse(asks("vibrancy:sky_light/render"), "an End flash has maps of its own");
    }

    @Test
    void theRestIsLeftAlone() {
        assertFalse(TracedSunVariants.asksForTheSun(null, Set.of()));
        assertFalse(asks("minecraft:core/entity"), "the game's own shader, after a failed compile");
        assertFalse(asks("litelights:post/light_rays"));
        assertFalse(asks("litelights:core/entity", "LITELIGHTS_SHADOW_CASTER"));
        assertFalse(asks("litelights:core/entity", "OIT_ALPHA_ONLY"));
        assertFalse(asks("litelights:core/entity", TracedSunVariants.DEFINE), "it is one already");
    }
}
