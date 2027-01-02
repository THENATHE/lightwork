package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.lighting.render.EntityGeometry.StackedPart;
import java.nio.ByteBuffer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.Minecraft;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Parts of a model that are in the same place: armour and its trim, a shield and its patterns, a villager and its clothes. The
 * game draws one over the other. Light is added to what is on screen, so each of them would add its own there, and what is
 * painted would be brighter than what isn't. This finds the part on top in every pixel, which is the only one to be lit, see
 * {@code entity_layers.glsl}. Nothing is drawn or kept while there are no such models near a light.
 */
public final class EntityLayers {
    private static final int MATRIX_BYTES = 2 * PushConstants.MAT4;
    private static final Vector4f NOTHING = new Vector4f(0.0F);

    private static final RenderPassLayout PASS_LAYOUT = RenderPassLayout.simple(
            "Lightwork lighting entity layers", GpuFormat.RGBA8_UNORM, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
    private static final BindGroupLayout BIND_GROUP_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_LayerTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_LayerColorTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();
    private static final BindGroupLayout MATRIX_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_LayerMatrices", UniformType.UNIFORM_BUFFER)
            .build();

    /** The part on top, by the number of a vertex, with a depth buffer of its own. */
    private static @Nullable TextureTarget onTop;
    private static @Nullable TextureTarget colors;
    private static @Nullable GpuBuffer matrices;
    private static boolean isDrawn;

    private EntityLayers() {
    }

    static BindGroupLayout getBindGroupLayout() {
        return BIND_GROUP_LAYOUT;
    }

    static BindGroupLayout getMatrixLayout() {
        return MATRIX_LAYOUT;
    }

    /** Whether there is anything to look up in this frame. */
    static boolean isDrawn() {
        return isDrawn;
    }

    /** Outside of render passes, once the models are uploaded. */
    public static void prepare(LightFrame frame) {
        isDrawn = false;
        // what the light passes use as well, so that both cover the same pixels
        ChunkRenderMatrices current = ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getMatrices();

        if (EntityGeometry.getStackedParts().isEmpty() || current == null) {
            return;
        }

        resize(frame.screenWidth, frame.screenHeight);
        writeMatrices(current);

        RenderPassDescriptor.Builder descriptor = RenderPassDescriptor.builder(() -> "Layers of entities", PASS_LAYOUT);
        descriptor.withAttachment(onTop.getColorTextureView(), NOTHING);
        descriptor.withAttachment(colors.getColorTextureView(), NOTHING);
        descriptor.withAttachment(onTop.getDepthTextureView(), 0.0F);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            isDrawn = draw(pass);
        }
    }

    /** Returns false if the driver rejected the shader, in which case every part is lit as if it were alone. */
    private static boolean draw(RenderPass pass) {
        pass.setUniform("u_LayerMatrices", matrices);
        VertexFormat format = null;
        EntityBatch bound = null;

        // one after the other, as batches are in no order
        for (StackedPart stacked : EntityGeometry.getStackedParts()) {
            EntityBatch batch = stacked.batch();

            if (batch != bound) {
                QuadDraws.draw(pass);

                if (batch.key.format() != format) {
                    format = batch.key.format();

                    if (!EntityGeometry.usePipeline(pass, LightPipelines.entityLayers(format))) {
                        return false;
                    }
                }

                PushConstants.begin().vec4(batch.key.layers().inShader(), 0.0F, 0.0F, 0.0F).push(pass);
                batch.bindTexture(pass);
                bound = batch;
            }

            batch.collect(stacked.part());
        }

        QuadDraws.draw(pass);
        return true;
    }

    private static void resize(int width, int height) {
        if (onTop != null && onTop.width == width && onTop.height == height) {
            return;
        }

        closeTargets();
        onTop = new TextureTarget("Entity layers", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        colors = new TextureTarget("Entity layer colours", width, height, GpuFormat.RGBA8_UNORM, null);
    }

    private static void writeMatrices(ChunkRenderMatrices current) {
        if (matrices == null) {
            matrices = RenderSystem.getDevice().createBuffer(
                    () -> "Entity layer matrices", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, MATRIX_BYTES);
        }

        ByteBuffer data = MemoryUtil.memAlloc(MATRIX_BYTES);

        try {
            current.projection().get(0, data);
            current.modelView().get(PushConstants.MAT4, data);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(matrices.slice(), data);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** For all passes that light entities. The pipelines have these textures even if there is nothing in them. */
    public static void bind(RenderPass pass) {
        GpuTextureView nothing = BlockLightRenderer.getNoMaterial();
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        pass.setUniform("u_LayerTex", isDrawn ? onTop.getColorTextureView() : nothing, sampler);
        pass.setUniform("u_LayerColorTex", isDrawn ? colors.getColorTextureView() : nothing, sampler);
    }

    private static void closeTargets() {
        if (onTop != null) {
            onTop.destroyBuffers();
            colors.destroyBuffers();
            onTop = null;
            colors = null;
        }
    }

    public static void close() {
        isDrawn = false;
        closeTargets();

        if (matrices != null) {
            matrices.close();
            matrices = null;
        }
    }
}
