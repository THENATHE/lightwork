package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.SubtleLightFalloff;
import org.joml.Vector3f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SubtleLightFalloffTest {
    private static final Vector3f CENTER = new Vector3f(0.5F);

    /** What is left of the light in the block at an offset from its own. */
    private static float strength(SubtleLightFalloff falloff, int x, int y, int z) {
        for (int index = 0; index < SubtleLightFalloff.BLOCKS; index++) {
            if (SubtleLightFalloff.offsetX(index) == x && SubtleLightFalloff.offsetY(index) == y && SubtleLightFalloff.offsetZ(index) == z) {
                return falloff.strengthAt(index);
            }
        }

        throw new AssertionError("not visited: " + x + " " + y + " " + z);
    }

    @Test
    @DisplayName("gets weaker with distance, the same to all sides")
    void getsWeakerWithDistance() {
        var falloff = SubtleLightFalloff.CENTERED;
        assertEquals(1.0F, strength(falloff, 0, 0, 0));
        assertEquals(0.5F, strength(falloff, 0, -1, 0));
        assertEquals(0.5F, strength(falloff, 1, 0, 0));
        assertTrue(strength(falloff, 1, 1, 1) >= 0.1F);
        assertTrue(strength(falloff, 1, 1, 1) <= strength(falloff, 1, 1, 0));
    }

    @Test
    @DisplayName("leans to where the light is and is not weaker for it")
    void leansToTheLight() {
        var falloff = SubtleLightFalloff.of(new Vector3f(0.25F, 0.8125F, 0.5F), false);
        assertEquals(1.0F, strength(falloff, 0, 0, 0));
        assertTrue(strength(falloff, -1, 0, 0) > strength(falloff, 1, 0, 0));
        assertTrue(strength(falloff, 0, 1, 0) > strength(falloff, 0, -1, 0));
        assertEquals(strength(falloff, 0, 0, 1), strength(falloff, 0, 0, -1));
    }

    @Test
    @DisplayName("a block that glows as a whole lights more of what is around it")
    void wholeBlocksReachFurther() {
        var falloff = SubtleLightFalloff.of(CENTER, true);
        assertEquals(1.0F, strength(falloff, 0, 0, 0));
        assertTrue(strength(falloff, 0, 1, 0) > strength(SubtleLightFalloff.CENTERED, 0, 1, 0));
        assertTrue(strength(falloff, 0, 1, 0) < 1.0F);
        assertTrue(strength(falloff, 1, 1, 1) < strength(falloff, 1, 1, 0));
    }

    @Test
    @DisplayName("the same light has the same falloff, so light files can be compared")
    void sameLightsAreEqual() {
        assertSame(SubtleLightFalloff.CENTERED, SubtleLightFalloff.of(CENTER, false));
        assertSame(SubtleLightFalloff.of(new Vector3f(0.1F, 0.2F, 0.3F), false), SubtleLightFalloff.of(new Vector3f(0.1F, 0.2F, 0.3F), false));
    }
}
