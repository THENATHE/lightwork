package com.thenathe.litelights.render.hdr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.util.List;
import org.junit.jupiter.api.Test;

class FloatLayoutsTest {
    private static final RenderPassLayout WORLD = RenderPassLayout.simple("world", GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);

    @Test
    void theOrdinaryPictureKeepsItsLayout() {
        assertSame(WORLD, FloatLayouts.fitting(WORLD, 0, GpuFormat.RGBA8_UNORM));
        assertSame(WORLD, FloatLayouts.fitting(WORLD, 1, GpuFormat.D32_FLOAT));
        assertSame(WORLD, FloatLayouts.fitting(WORLD, 0, GpuFormat.R32_FLOAT), "a mistake stays one");
        assertSame(WORLD, FloatLayouts.fitting(WORLD, 5, GpuFormat.RGBA16_FLOAT), "one too many stays the game's to refuse");
    }

    @Test
    void theHalfFloatPictureChangesOnlyItsOwnAttachment() {
        RenderPassLayout fitted = FloatLayouts.fitting(WORLD, 0, GpuFormat.RGBA16_FLOAT);
        assertEquals(RenderPassLayout.simple("world", GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT), fitted);
        assertEquals("world", fitted.name());
        assertSame(fitted, FloatLayouts.fitting(WORLD, 0, GpuFormat.RGBA16_FLOAT));
        assertSame(fitted, FloatLayouts.fitting(fitted, 0, GpuFormat.RGBA16_FLOAT));
    }

    @Test
    void everySubpassKeepsItsAttachments() {
        RenderPassLayout.Builder builder = RenderPassLayout.builder("two");
        var mask = builder.withAttachment(GpuFormat.RGBA8_UNORM);
        var picture = builder.withAttachment(GpuFormat.RGBA8_UNORM);
        var depth = builder.withAttachment(GpuFormat.D32_FLOAT);
        builder.withSubpass("mask").withColorAttachment(null).withColorAttachment(mask).withDepthAttachment(depth);
        builder.withSubpass("picture").withInputAttachment(mask).withColorAttachment(picture);
        RenderPassLayout fitted = FloatLayouts.fitting(builder.build(), 1, GpuFormat.RGBA16_FLOAT);

        assertEquals(List.of(GpuFormat.RGBA8_UNORM, GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT), fitted.attachmentFormats());
        assertEquals(List.of((byte) -1, (byte) 0), fitted.subpass(0).colorAttachments());
        assertEquals(2, fitted.subpass(0).depthStencilAttachment());
        assertEquals(List.of((byte) 0), fitted.subpass(1).inputAttachments());
        assertEquals(List.of((byte) 1), fitted.subpass(1).colorAttachments());
        assertEquals(-1, fitted.subpass(1).depthStencilAttachment());
    }
}
