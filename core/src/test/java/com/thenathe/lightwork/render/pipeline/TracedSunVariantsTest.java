package com.thenathe.lightwork.render.pipeline;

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
        assertTrue(asks("lightwork:sodium/block_layer_opaque"));
        assertTrue(asks("lightwork:sodium/block_layer_opaque", "LIGHTWORK_AMBIENT_HOOK", "TRACED_LIGHT"));
        assertTrue(asks("lightwork:core/entity"));
        assertTrue(asks("lightwork:core/item"));
        assertTrue(asks("lightwork:core/block"));
    }

    @Test
    void reflectionsOfTheSunGetThem() {
        assertTrue(asks("lightwork:sky_light/render", "SHEEN_ONLY"));
        assertFalse(asks("lightwork:sky_light/render"), "an End flash has maps of its own");
    }

    @Test
    void theRestIsLeftAlone() {
        assertFalse(TracedSunVariants.asksForTheSun(null, Set.of()));
        assertFalse(asks("minecraft:core/entity"), "the game's own shader, after a failed compile");
        assertFalse(asks("lightwork:post/light_rays"));
        assertFalse(asks("lightwork:core/entity", "LIGHTWORK_SHADOW_CASTER"));
        assertFalse(asks("lightwork:core/entity", "OIT_ALPHA_ONLY"));
        assertFalse(asks("lightwork:core/entity", TracedSunVariants.DEFINE), "it is one already");
    }
}
