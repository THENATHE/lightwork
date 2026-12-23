package com.thenathe.litelights.api;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class DerivedPipelinesTest {
    private static RenderPipeline pipeline(String name) {
        return RenderPipeline.builder()
            .withLocation(LiteLightsMod.id("test/" + name))
            .withVertexShader("core/entity")
            .withFragmentShader("core/entity")
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();
    }

    @Test
    void aVariantIsMadeOnceAndKnowsItsSource() {
        AtomicInteger made = new AtomicInteger();
        DerivedPipelines.Kind kind = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> pipeline("variant" + made.incrementAndGet()));
        RenderPipeline source = pipeline("source");
        RenderPipeline variant = kind.of(source);
        assertSame(variant, kind.of(source));
        assertEquals(1, made.get());
        assertSame(source, DerivedPipelines.sourceOf(variant));
        assertNull(DerivedPipelines.sourceOf(source));
    }

    @Test
    void aPipelineWithoutAVariantIsAskedAboutOnce() {
        AtomicInteger asked = new AtomicInteger();
        DerivedPipelines.Kind kind = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> {
            asked.incrementAndGet();
            return null;
        });
        RenderPipeline source = pipeline("without");
        assertNull(kind.of(source));
        assertNull(kind.of(source));
        assertEquals(1, asked.get());
        assertSame(source, DerivedPipelines.original(source));
    }

    @Test
    void theOriginalIsFoundThroughStandInsButNotThroughSeparateOnes() {
        DerivedPipelines.Kind even = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> pipeline("even"));
        DerivedPipelines.Kind tinted = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, source -> pipeline("tinted"));
        DerivedPipelines.Kind caster = DerivedPipelines.kind(DerivedPipelines.Role.SEPARATE, source -> pipeline("caster"));
        RenderPipeline source = pipeline("game");
        assertSame(source, DerivedPipelines.original(tinted.of(even.of(source))));
        RenderPipeline shadow = caster.of(source);
        assertSame(shadow, DerivedPipelines.original(shadow));
        assertSame(source, DerivedPipelines.sourceOf(shadow));
    }
}
