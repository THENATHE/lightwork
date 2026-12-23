package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.litelights.api.DerivedPipelines;
import com.thenathe.vibrancyvulkanized.render.EntityFaceShading;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EntityFaceShadingTest {
    private static RenderPipeline.Builder entity(String name) {
        return RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("vibrancy", "test/" + name))
                .withVertexShader("core/entity")
                .withFragmentShader("core/entity")
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    @AfterEach
    void reset() {
        VibrancySettings.removeFaceShading = true;
    }

    @Test
    @DisplayName("the version without face shading stands in for the game's pipeline")
    void standsInForTheGamesPipeline() {
        RenderPipeline shaded = entity("shaded").withShaderDefine("PER_FACE_LIGHTING").build();
        RenderPipeline even = EntityFaceShading.choose(shaded);

        assertNotSame(shaded, even);
        assertFalse(even.getShaderDefines().flags().contains("PER_FACE_LIGHTING"));
        assertTrue(even.getShaderDefines().flags().contains("NO_CARDINAL_LIGHTING"));
        assertSame(shaded, DerivedPipelines.original(even));
        assertSame(even, EntityFaceShading.choose(even));
    }

    @Test
    @DisplayName("others and all of them while it is off stay as they are")
    void leavesTheRestAlone() {
        RenderPipeline plain = entity("plain").build();
        assertSame(plain, EntityFaceShading.choose(plain));

        VibrancySettings.removeFaceShading = false;
        RenderPipeline shaded = entity("also_shaded").withShaderDefine("PER_FACE_LIGHTING").build();
        assertSame(shaded, EntityFaceShading.choose(shaded));
    }
}
