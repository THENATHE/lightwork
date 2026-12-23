package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.thenathe.litelights.api.DerivedPipelines;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.renderer.ShaderDefines;
import org.jspecify.annotations.Nullable;

/**
 * The game makes the sides of entity models brighter or darker depending on where they face. Pipelines that do this have a
 * second version without it, which is chosen for each draw. The game's own pipelines stay as they are.
 */
public final class EntityFaceShading {
    private static final String PER_FACE = "PER_FACE_LIGHTING";

    /** LiteLights casts shadows with the pipeline that these stand in for. */
    private static final DerivedPipelines.Kind unshaded = DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, EntityFaceShading::createUnshaded);

    private EntityFaceShading() {
    }

    private static boolean isRemoved() {
        return VibrancySettings.enabled && VibrancySettings.removeFaceShading;
    }

    public static RenderPipeline choose(RenderPipeline pipeline) {
        RenderPipeline version = isRemoved() ? unshaded.of(pipeline) : null;
        return version == null ? pipeline : version;
    }

    /** Has the versions compiled together with the game's pipelines instead of when they are first seen. */
    public static Stream<PipelineCache.Key> addUnshaded(Stream<PipelineCache.Key> pipelines) {
        if (!isRemoved()) {
            return pipelines;
        }

        return pipelines.flatMap(key -> {
            RenderPipeline version = unshaded.of(key.pipeline());
            return version == null ? Stream.of(key) : Stream.of(key, new PipelineCache.Key(version, key.subpass()));
        });
    }

    /** Null for pipelines that don't shade faces. */
    private static @Nullable RenderPipeline createUnshaded(RenderPipeline pipeline) {
        ShaderDefines defines = pipeline.getShaderDefines();

        if (!defines.flags().contains(PER_FACE)) {
            return null;
        }

        Set<String> flags = new LinkedHashSet<>(defines.flags());
        flags.remove(PER_FACE);
        flags.add("NO_CARDINAL_LIGHTING");

        return new RenderPipeline(
                pipeline.getLocation().withSuffix("/vibrancy_unshaded"),
                pipeline.getShaders(),
                new ShaderDefines(defines.values(), flags),
                pipeline.getBindGroupLayouts(),
                pipeline.getColorTargetStates().toArray(ColorTargetState[]::new),
                pipeline.getDepthStencilState(),
                pipeline.getPolygonMode(),
                pipeline.isCull(),
                pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new),
                pipeline.getPrimitiveTopology(),
                pipeline.pushConstantSize());
    }
}
