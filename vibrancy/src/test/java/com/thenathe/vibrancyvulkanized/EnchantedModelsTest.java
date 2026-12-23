package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** By the names and textures that the game gives its render types. */
class EnchantedModelsTest {
    private static PreparedRenderType type(String name, String... textures) {
        List<PreparedRenderType.Texture> bound = Stream.of(textures).map(texture -> new PreparedRenderType.Texture(texture, null, null)).toList();
        return new PreparedRenderType(name, stage -> null, null, bound);
    }

    @Test
    @DisplayName("enchanted things have light and shadows, as their model is drawn together with the shimmer")
    void modelsAreKept() {
        for (String name : new String[] {"item_cutout_glint", "item_cutout_glint_special", "item_translucent_glint", "entity_solid_glint", "armor_cutout_no_cull_glint"}) {
            assertFalse(EntityGeometry.isOnlyShimmer(type(name, "Sampler0", "Sampler2", "GlintSampler")), name);
        }

        assertFalse(EntityGeometry.isOnlyShimmer(type("item_cutout", "Sampler0", "Sampler2")));
    }

    @Test
    @DisplayName("a shimmer that is laid over a model has neither")
    void overlaysAreLeftOut() {
        assertTrue(EntityGeometry.isOnlyShimmer(type("patterned_shield_glint", "Sampler0")));
        assertTrue(EntityGeometry.isOnlyShimmer(type("trimmed_armor_glint", "Sampler0")));
    }
}
