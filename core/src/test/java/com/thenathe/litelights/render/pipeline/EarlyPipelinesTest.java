package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.litelights.LiteLightsClient;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.junit.jupiter.api.Test;

class EarlyPipelinesTest {
    private static RenderPipeline terrain(RenderPipeline.Snippet... snippets) {
        return RenderPipeline.builder(snippets)
            .withLocation(LiteLightsClient.id("test/terrain_translucent"))
            .withVertexShader("core/terrain")
            .withFragmentShader("core/terrain")
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();
    }

    @Test
    void everyStageOfImprovedTransparencyIsToldFromTheUsualDraw() {
        assertFalse(EarlyPipelines.isForImprovedTransparency(terrain()));
        assertTrue(EarlyPipelines.isForImprovedTransparency(terrain(RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET)));
        assertTrue(EarlyPipelines.isForImprovedTransparency(terrain(RenderPipelines.OIT_TRANSMITTANCE_SNIPPET)));
        assertTrue(EarlyPipelines.isForImprovedTransparency(terrain(RenderPipelines.OIT_ACCUMULATE_SNIPPET)));
    }
}
