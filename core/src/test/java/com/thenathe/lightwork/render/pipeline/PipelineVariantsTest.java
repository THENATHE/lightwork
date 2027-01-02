package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.render.api.RenderFeature;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Two pipelines at one location with different definitions, as vanilla's plain and glinting item
 * pipelines were up to 26.3 (26.4 gives each variant a location of its own, but a mod's pipelines
 * may still share one).
 */
class PipelineVariantsTest {
    private static final RenderPipeline PLAIN = sharingALocation().build();
    private static final RenderPipeline GLINT = sharingALocation().withShaderDefine("GLINT").build();

    private static RenderPipeline.Builder sharingALocation() {
        return RenderPipeline.builder()
            .withLocation(LightworkClient.id("test/shared_location"))
            .withVertexShader("core/item")
            .withFragmentShader("core/item")
            .withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    @Test
    void theTestPipelinesShareALocationButNotADefinition() {
        assertEquals(PLAIN.getLocation(), GLINT.getLocation());
        assertNotEquals(PLAIN.getShaderDefines(), GLINT.getShaderDefines());
    }

    @Test
    void pipelinesSharingALocationAreAllKept() {
        List<RenderPipeline> known = PipelineVariants.withRegistered(null, PLAIN);
        known = PipelineVariants.withRegistered(known, GLINT);
        assertEquals(List.of(PLAIN, GLINT), known);
    }

    @Test
    void aRebuiltPipelineReplacesItsOlderCopy() {
        List<RenderPipeline> known = PipelineVariants.withRegistered(null, PLAIN);
        known = PipelineVariants.withRegistered(known, GLINT);
        known = PipelineVariants.withRegistered(known, PLAIN);
        assertEquals(List.of(GLINT, PLAIN), known);
    }

    @Test
    void eachCompiledPipelineFindsItsOwnSource() {
        List<RenderPipeline> known = List.of(PLAIN, GLINT);
        // Whichever registered last, the plain item draw must get the plain item's caster variant.
        assertSame(PLAIN, PipelineVariants.pickSource(known, candidate -> candidate == PLAIN));
        assertSame(GLINT, PipelineVariants.pickSource(known, candidate -> candidate == GLINT));
        assertSame(PLAIN, PipelineVariants.pickSource(List.of(GLINT, PLAIN), candidate -> candidate == PLAIN));
    }

    @Test
    void aLonePipelineNeedsNoCheckAndAnUnknownOneIsNull() {
        assertSame(PLAIN, PipelineVariants.pickSource(List.of(PLAIN), candidate -> false));
        assertNull(PipelineVariants.pickSource(List.of(PLAIN, GLINT), candidate -> false));
    }

    @Test
    void aStandInSharesTheCasterOfTheOriginal() {
        DerivedPipelines.Kind even = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> withLightworkShader("even"));
        RenderPipeline original = withLightworkShader("original");
        RenderPipeline caster = PipelineVariants.casterVariant(original);
        assertNotNull(caster);
        assertSame(caster, PipelineVariants.casterVariant(even.of(original)));
        assertSame(original, DerivedPipelines.sourceOf(caster));
        assertSame(RenderFeature.MOB_SHADOWS, PipelineOwners.ownerOf(caster));
    }

    private static RenderPipeline withLightworkShader(String name) {
        return RenderPipeline.builder()
            .withLocation(LightworkClient.id("test/" + name))
            .withVertexShader(LightworkClient.id("core/entity"))
            .withFragmentShader(LightworkClient.id("core/entity"))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();
    }
}
