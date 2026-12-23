package com.thenathe.headroom.meshterrain;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.List;
import java.util.Objects;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import org.jspecify.annotations.Nullable;

/**
 * What one of the game's pipelines for Sodium's vertices was made from, as far as one with mesh shaders needs it. The game
 * forgets it once the pipeline is made.
 *
 * @param info without its shader modules, which are closed by the time anyone reads this
 * @param vertexShader the source of its vertex shader, with includes and defines worked in
 * @param fragmentShader which of the shaders is the fragment shader
 */
public record TerrainPipeline(CreateInfo info, String vertexShader, int fragmentShader, String fragmentEntryPoint) {
    static TerrainPipeline of(CreateInfo info, String vertexShader) {
        for (int i = 0; i < info.shaders().size(); i++) {
            if (info.shaders().get(i).type() == ShaderType.FRAGMENT) {
                return new TerrainPipeline(info, vertexShader, i, info.shaders().get(i).entryPoint());
            }
        }
        throw new IllegalArgumentException(info.name() + " has no fragment shader");
    }

    /** Whether it draws corners that lie in Sodium's vertex buffer, whoever made it. */
    static boolean hasTerrainVertices(RenderPipeline pipeline) {
        // one for each buffer there could be, null for those that aren't used
        var formats = pipeline.getVertexFormatBindings().stream().filter(Objects::nonNull).toList();
        return formats.equals(List.of(ChunkMeshFormats.getCurrent().getVertexFormat()))
                && pipeline.getPrimitiveTopology() == PrimitiveTopology.QUADS && pipeline.getShaders().containsKey(ShaderType.FRAGMENT);
    }

    /** What nothing draws opaque terrain with, and so isn't built. */
    @Nullable String unsupported() {
        DepthStencilState depth = info.depthStencilState();
        if (depth == null) {
            return "it has no depth test";
        }
        return depth.stencilTest() != null ? "it has a stencil test" : null;
    }

    /**
     * Whether it is the one that draws opaque terrain itself, so its other version will be needed right away. Those of the
     * passes after it wait until something is drawn with them.
     */
    boolean drawsTheTerrainItself() {
        DepthStencilState depth = info.depthStencilState();
        return info.pushConstantsSize() == SODIUMS_PUSH_CONSTANTS && depth != null && depth.writeDepth()
                && !info.colorTargetStates().isEmpty() && info.colorTargetStates().stream().noneMatch(TerrainPipeline::blends);
    }

    /** With the game's depth, where closer is more. */
    boolean isHiddenByCloser() {
        DepthStencilState depth = info.depthStencilState();
        return depth != null && (depth.depthTest() == CompareOp.GREATER_THAN || depth.depthTest() == CompareOp.GREATER_THAN_OR_EQUAL
                || depth.depthTest() == CompareOp.EQUAL);
    }

    /** What Sodium pushes for each region. */
    private static final int SODIUMS_PUSH_CONSTANTS = 20;

    private static boolean blends(@Nullable ColorTargetState target) {
        return target != null && target.blendFunction().isPresent();
    }
}
