package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.thenathe.litelights.LiteLightsClient;
import java.util.List;
import org.junit.jupiter.api.Test;

class PipelineRecipeTest {
    private static final BindGroupLayout SCENE = BindGroupLayout.builder().withUniform("Scene", UniformType.COMBINED_IMAGE_SAMPLER).build();
    private static final BindGroupLayout FACES = BindGroupLayout.builder().withUniform("Faces", UniformType.TEXEL_BUFFER, GpuFormat.RG32_UINT).build();
    private static final RenderPassLayout.Subpass LEVEL = subpass(GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);

    private static RenderPassLayout.Subpass subpass(GpuFormat... formats) {
        return PassLayouts.only(PassLayouts.ofFormats(List.of(formats)));
    }

    private static RenderPipeline.Builder pipeline() {
        return RenderPipeline.builder()
            .withLocation(LiteLightsClient.id("test/recipe"))
            .withVertexShader("core/item")
            .withFragmentShader("core/item")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    @Test
    void theSamePipelineMadeTwiceHasTheSameRecipe() {
        String first = PipelineRecipe.write(pipeline().withBindGroupLayout(SCENE).withBindGroupLayout(FACES).withShaderDefine("A").withShaderDefine("B").build(), LEVEL);
        String second = PipelineRecipe.write(pipeline().withShaderDefine("B").withShaderDefine("A").withBindGroupLayout(FACES).withBindGroupLayout(SCENE).build(), LEVEL);
        assertNotNull(first);
        assertEquals(first, second);
    }

    @Test
    void whatChangesTheCompiledPipelineChangesTheRecipe() {
        String plain = PipelineRecipe.write(pipeline().build(), LEVEL);
        assertNotEquals(plain, PipelineRecipe.write(pipeline().build(), subpass(GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT)));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withShaderDefine("A").build(), LEVEL));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withShaderDefine("A", 1).build(), LEVEL));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withCull(false).build(), LEVEL));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withColorTargetState(ColorTargetState.DEFAULT).build(), LEVEL));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withPushConstantSize(16).build(), LEVEL));
        assertNotEquals(plain, PipelineRecipe.write(pipeline().withBindGroupLayout(FACES).build(), LEVEL));
    }

    @Test
    void aPassOfSeveralPartsHasNone() {
        RenderPassLayout.Builder builder = RenderPassLayout.builder("two parts");
        RenderPassLayout.Builder.Attachment colour = builder.withAttachment(GpuFormat.RGBA8_UNORM);
        builder.withSubpass("first").withColorAttachment(colour);
        builder.withSubpass("second").withColorAttachment(colour);
        assertNull(PipelineRecipe.write(pipeline().build(), builder.build().subpass(0)));
    }

    @Test
    void aDamagedLineIsLeftOut() {
        String line = PipelineRecipe.write(pipeline().build(), LEVEL);
        assertNull(PipelineRecipe.read(""));
        assertNull(PipelineRecipe.read("not json"));
        assertNull(PipelineRecipe.read("[]"));
        assertNull(PipelineRecipe.read("{}"));
        assertNull(PipelineRecipe.read(line.substring(0, line.length() / 2)));
        assertNull(PipelineRecipe.read(line.replace("RGBA8_UNORM", "NO_SUCH_FORMAT")));
    }
}
