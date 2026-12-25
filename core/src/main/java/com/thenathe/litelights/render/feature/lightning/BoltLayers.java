package com.thenathe.litelights.render.feature.lightning;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.mixin.lightpost.RenderTypeInvoker;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

/**
 * Vanilla's lightning render type without its depth. Vanilla's writes the depth of everything it
 * draws, also of a glow that is all but transparent, and the Mist field takes the depth for the end
 * of the line of sight: it left the mist behind a bolt out, in the outline of the bolt's quads.
 * The light is added to the picture, so the order it is drawn in makes no difference.
 */
public final class BoltLayers {
    private static final RenderPipeline GLOW_PIPELINE = RenderPipeline.builder()
        .withLocation(LiteLightsClient.id("pipeline/lightning_glow"))
        .withBindGroupLayout(BindGroupLayouts.GLOBALS)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .withVertexShader("core/rendertype_lightning")
        .withFragmentShader("core/rendertype_lightning")
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
        .build();

    private static final RenderType GLOW = RenderTypeInvoker.litelights$create("litelights_lightning_glow",
        RenderSetup.builder(BoltLayers::pipeline).sortOnUpload().createRenderSetup());

    private BoltLayers() {
    }

    /** For a bolt's soft light, and all of a dim bolt. */
    public static RenderType glow() {
        return GLOW;
    }

    /** With Improved Transparency (a stage) translucent things leave no depth, so vanilla's own serves. */
    private static RenderPipeline pipeline(@Nullable OitStage stage) {
        return stage == null ? GLOW_PIPELINE
            : RenderPipelines.additiveVisualEffect(new RenderPipelines.AdditiveVisualEffectParameters(PrimitiveTopology.QUADS, stage));
    }
}
