package com.thenathe.lightwork.lighting.ambient;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import java.util.LinkedHashSet;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws the plants, leaves and everything else with holes twice: first only their depth, with a shader that knows no more
 * than where the holes are, and then their colours, just where that depth is what is seen. The shader for the colours is the
 * longest of all. Without the first draw it runs for every layer of leaves behind one another, for all of the holes in
 * them, and for the ground that they hide.
 *
 * <p>Only with Lightwork's terrain shader. The first draw comes before solid terrain, and in every case that it can't
 * handle it is left out, or draws the colours as well as if nothing were different.
 */
public final class CutoutDepth {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork lighting");
    /** {@code -Dlightwork.lighting.debug.cutoutDepth=false} is only for comparing. */
    private static final boolean IS_ALLOWED = !"false".equals(System.getProperty("lightwork.lighting.debug.cutoutDepth"));

    /** Has the shader end where it knows whether there is a hole. */
    private static final String FIRST_DEFINE = "LIGHTWORK_CUTOUT_DEPTH_FIRST";
    /** What the shader leaves out of a quad that lies in the same place as another one, such as the grass at the sides of a block. */
    static final String KNOWN_DEFINE = "LIGHTWORK_CUTOUT_DEPTH_KNOWN";
    static final DepthStencilState KNOWN_DEPTH = new DepthStencilState(CompareOp.EQUAL, false);

    private static final DerivedPipelines.Kind FIRST = DerivedPipelines.kind(DerivedPipelines.Role.SEPARATE, CutoutDepth::createFirst);

    private static boolean isDrawing;
    private static boolean isKnown;
    /** The driver doesn't take one of the shaders. */
    private static boolean isBroken;

    private CutoutDepth() {
    }

    /** {@code layer} has Sodium draw all terrain with holes, and is not called where that wouldn't help. */
    public static void draw(Runnable layer) {
        isKnown = false;

        // Relief that goes around edges leaves out more than the holes of a texture, and given to a texture that has holes it moves them.
        if (!IS_ALLOWED || isBroken || !AmbientTerrain.hasKnownPlaces() || AmbientTerrain.isUnavailable()
                || SurfaceShading.hasDepth() && (SurfaceShading.hasEdges() || SurfaceShading.hasReliefInHoles())) {
            return;
        }

        isDrawing = true;

        try {
            layer.run();
        } finally {
            isDrawing = false;
        }
    }

    /** Whether the terrain that Sodium draws now is only for its depth. */
    static boolean isDrawing() {
        return isDrawing;
    }

    /** Whether the depth of the terrain that is drawn now is there already. */
    static boolean isKnown() {
        return isKnown;
    }

    /** Once all terrain with holes was drawn. */
    public static void finish() {
        isKnown = false;
    }

    /** The pipeline for the depth of what {@code pipeline} draws, or null if it can't be had. */
    static @Nullable CompiledRenderPipeline first(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(FIRST.of(pipeline), subpass);

        if (compiled == null) {
            giveUp();
            return null;
        }

        isKnown = true;
        return compiled;
    }

    static void giveUp() {
        if (!isBroken) {
            isBroken = true;
            LOGGER.error("(Lightwork lighting) Plants and leaves are drawn in one go until the game restarts, a shader was rejected on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }

        isKnown = false;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    static void retry() {
        isBroken = false;
    }

    private static RenderPipeline createFirst(RenderPipeline pipeline) {
        ShaderDefines defines = pipeline.getShaderDefines();
        var flags = new LinkedHashSet<>(defines.flags());
        flags.add(FIRST_DEFINE);
        ColorTargetState[] targets = pipeline.getColorTargetStates().stream()
                .map(target -> new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE))
                .toArray(ColorTargetState[]::new);

        return new RenderPipeline(
                pipeline.getLocation().withSuffix("/lighting_cutout_depth"),
                pipeline.getShaders(),
                new ShaderDefines(defines.values(), flags),
                pipeline.getBindGroupLayouts(),
                targets,
                pipeline.getDepthStencilState(),
                pipeline.getPolygonMode(),
                pipeline.isCull(),
                pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new),
                pipeline.getPrimitiveTopology(),
                pipeline.pushConstantSize()
        );
    }
}
