package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.StagedVertexBuffer;

/**
 * Parts of models that only differ in their vertices, so that one bind is enough for all of them and any selection can go
 * into a single call. Their order doesn't matter: light is added up, and shadow maps keep what is nearest.
 */
public final class EntityBatch {
    /** Instead of a number of vertices, for a draw that holds nothing else and may not be finished yet. */
    static final int WHOLE_DRAW = -1;

    /** Whether parts of a model share their place with others, see {@link EntityLayers}. */
    public enum Layers {
        /** There is nothing else in its place. */
        NONE,
        /** Others can lie on it, or it on others. */
        STACKED,
        /** The game blends it with what is below, together with everything solid. */
        PAINTED;

        /** What {@code entity_layers.glsl} knows it by. */
        float inShader() {
            return ordinal();
        }
    }

    /**
     * Formats, textures and samplers are compared by identity, as the game has one object for each. What is translucent is
     * drawn after everything solid and blended with it, and what casts a tint lets light through where it is translucent.
     * Vertices that the game built for its own picture are in another buffer than those built here.
     */
    public record Key(VertexFormat format, GpuTextureView texture, GpuSampler sampler, boolean isTranslucent, boolean castsTint, boolean isFromGame, Layers layers) {
        /** Vertices in the buffer of {@link EntityGeometry}, with nothing else in their place. */
        public Key(VertexFormat format, GpuTextureView texture, GpuSampler sampler, boolean isTranslucent, boolean castsTint) {
            this(format, texture, sampler, isTranslucent, castsTint, false, Layers.NONE);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key
                    && format == key.format
                    && texture == key.texture
                    && sampler == key.sampler
                    && isTranslucent == key.isTranslucent
                    && castsTint == key.castsTint
                    && isFromGame == key.isFromGame
                    && layers == key.layers;
        }

        @Override
        public int hashCode() {
            int hash = System.identityHashCode(texture);
            hash = hash * 31 + System.identityHashCode(format);
            hash = hash * 31 + System.identityHashCode(sampler);
            return (hash * 3 + layers.ordinal()) * 8 + (isFromGame ? 4 : 0) + (isTranslucent ? 2 : 0) + (castsTint ? 1 : 0);
        }
    }

    public final Key key;
    private final boolean hasLightLevel;
    private GpuTextureView material;

    // one of each for every part
    private final List<EntityGeometry.Entry> entries = new ArrayList<>();
    private final List<StagedVertexBuffer.Draw> stagedDraws = new ArrayList<>();
    /** Where the part begins in its draw, which can hold several entities if the game made it. */
    private int[] firstVertices = new int[16];
    private int[] vertexCounts = new int[16];
    private int[] indexCounts = new int[16];
    private int[] baseVertices = new int[16];

    public EntityBatch(Key key) {
        this.key = key;
        hasLightLevel = key.format.contains("UV2");
    }

    /** The alpha from which it stops light entirely. */
    public float getShadowCutoff() {
        return key.castsTint ? EntityGeometry.TINT_CUTOFF : EntityGeometry.CUTOUT;
    }

    /** Whether models say how bright it is where they are. Without that there is no telling how bright it is already, or whether the sky is above it. */
    public boolean hasLightLevel() {
        return hasLightLevel;
    }

    /** For the shaders, 0 if every pixel of it can be lit without looking for other parts. */
    public float getLayers() {
        return EntityLayers.isDrawn() ? key.layers.inShader() : 0.0F;
    }

    public int size() {
        return entries.size();
    }

    public EntityGeometry.Entry entry(int part) {
        return entries.get(part);
    }

    void add(EntityGeometry.Entry entry, StagedVertexBuffer.Draw draw, int firstVertex, int vertexCount) {
        int part = size();

        if (part == firstVertices.length) {
            firstVertices = Arrays.copyOf(firstVertices, part * 2);
            vertexCounts = Arrays.copyOf(vertexCounts, part * 2);
        }

        firstVertices[part] = firstVertex;
        vertexCounts[part] = vertexCount;
        entries.add(entry);
        stagedDraws.add(draw);
    }

    /** Hands out the vertices of a part, in as many pieces as they were made in. Only for an {@link EntityGeometry.ModelReader}. */
    public void read(int part, Consumer<ByteBuffer> reader) {
        read(stagedDraws.get(part), firstVertices[part], vertexCounts[part], reader);
    }

    private static int countVertices(StagedVertexBuffer.Draw draw, int vertexCount) {
        return vertexCount == WHOLE_DRAW ? draw.indexCount / 6 * 4 : vertexCount;
    }

    /** {@code vertexCount} can be {@link #WHOLE_DRAW}. */
    static void read(StagedVertexBuffer.Draw draw, int firstVertex, int vertexCount, Consumer<ByteBuffer> reader) {
        int stride = draw.format.getVertexSize();
        int start = firstVertex * stride;
        int end = start + countVertices(draw, vertexCount) * stride;
        int offset = 0;

        for (ByteBufferBuilder.Result slice : draw.vertexBufferSlices) {
            ByteBuffer vertices = slice.byteBuffer();
            int size = vertices.remaining();
            int from = Math.max(start - offset, 0);
            int to = Math.min(end - offset, size);

            if (from < to) {
                reader.accept(vertices.slice(vertices.position() + from, to - from).order(vertices.order()));
            }

            offset += size;
        }
    }

    /** Looks up where the vertices ended up. Outside of render passes, as the material can be a texture that isn't loaded yet. */
    void onUploaded() {
        int size = size();

        if (indexCounts.length < size) {
            indexCounts = new int[size * 2];
            baseVertices = new int[size * 2];
        }

        for (int part = 0; part < size; part++) {
            StagedVertexBuffer.Draw draw = stagedDraws.get(part);
            indexCounts[part] = PrimitiveTopology.QUADS.indexCount(countVertices(draw, vertexCounts[part]));
            baseVertices[part] = draw.vertexOffset / key.format.getVertexSize() + firstVertices[part];
            QuadIndices.require(indexCounts[part]);
        }

        stagedDraws.clear();
        material = EntityMaterials.of(key.texture);
    }

    void clear() {
        entries.clear();
        stagedDraws.clear();
    }

    /** Also binds the vertices, so this has to follow the pipeline. */
    public void bindTexture(RenderPass pass) {
        EntityGeometry.bindVertices(pass, key.isFromGame);
        pass.setUniform("u_BlockTex", key.texture, key.sampler);
        CoveredSprite.bind(pass, key.texture);
    }

    public void bindMaterial(RenderPass pass) {
        pass.setUniform("u_MaterialTex", material, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    /** Adds one of the parts to {@link QuadDraws}, which draws all that were chosen at once. */
    public void collect(int part) {
        QuadDraws.add(indexCounts[part], baseVertices[part]);
    }
}
