package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.render.api.RenderFeature;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class PipelineOwnersTest {
    private static RenderPipeline withShader(String name, String shader) {
        Identifier id = Identifier.parse(shader);
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(LightworkClient.id("test/" + name))
            .withVertexShader(id)
            .withFragmentShader(id)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    }

    @Test
    void aPostShaderFailureBelongsToItsOwnFeatureAndHasNoFallback() {
        RenderPipeline bloom = withShader("bloom", "lightwork:post/bloom_prefilter");
        PipelineOwners.claim(RenderFeature.BLOOM, bloom);
        assertEquals(RenderFeature.BLOOM, PipelineOwners.ownerOf(bloom));
        assertNull(PipelineVariants.fallbackFor(bloom));
    }

    @Test
    void anUnclaimedLightworkPipelineCountsAsPostProcessingNotShadows() {
        RenderPipeline unclaimed = withShader("unclaimed", "lightwork:post/some_new_pass");
        assertEquals(RenderFeature.POST_PROCESSING, PipelineOwners.ownerOf(unclaimed));
    }

    @Test
    void replacementShadersBelongToTheShadingAndFallBackToTheOriginal() {
        RenderPipeline terrain = withShader("terrain", "lightwork:core/terrain");
        RenderPipeline entity = withShader("entity", "lightwork:core/entity");
        RenderPipeline sodium = withShader("sodium", "lightwork:sodium/block_layer_opaque");
        assertEquals(RenderFeature.TERRAIN_SHADING, PipelineOwners.ownerOf(terrain));
        assertEquals(RenderFeature.ENTITY_SHADING, PipelineOwners.ownerOf(entity));
        assertEquals(RenderFeature.SODIUM_TERRAIN, PipelineOwners.ownerOf(sodium));
        assertNotNull(PipelineVariants.fallbackFor(terrain));
    }

    @Test
    void theCloudShaderBelongsToTheCloudsRow() {
        RenderPipeline clouds = withShader("clouds", "lightwork:core/clouds");
        assertEquals(RenderFeature.CLOUDS, PipelineOwners.ownerOf(clouds));
        assertNotNull(PipelineVariants.fallbackFor(clouds));
    }

    @Test
    void otherModsPipelinesAreNotOurs() {
        assertNull(PipelineOwners.ownerOf(RenderPipelines.LEASH));
        assertNull(PipelineVariants.fallbackFor(RenderPipelines.LEASH));
    }
}
