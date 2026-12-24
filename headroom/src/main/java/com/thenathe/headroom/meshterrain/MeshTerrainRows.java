package com.thenathe.headroom.meshterrain;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.OptimizationGroup;
import com.thenathe.headroom.core.StandDown;

public final class MeshTerrainRows {
    /**
     * Sodium's solid and cutout chunk meshes drawn with mesh shaders, in every pass over them that the camera sees.
     * Automatic leaves everything to Sodium, which was faster in every measurement so far (docs/TIMINGS.md).
     */
    public static final Optimization MESH_TERRAIN = Optimization.automatic("mesh_terrain.mode")
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .awaitingNumber()
            .needs("sodium", "Sodium", "0.9.4")
            .givesWay(StandDown.to("meshelium", "Meshelium").always(), StandDown.to("nvidium", "Nvidium").always())
            .mixins("meshterrain.DefaultChunkRendererAccessor", "meshterrain.DefaultChunkRendererMixin", "meshterrain.FrontendRenderPassMixin",
                    "meshterrain.GlslCompilerAccessor", "meshterrain.MultiDrawBatchMixin", "meshterrain.PipelineBuilderMixin",
                    "meshterrain.RenderRegionMixin", "meshterrain.VulkanConstMixin", "meshterrain.VulkanDeviceMixin",
                    "meshterrain.VulkanRenderPassMixin", "meshterrain.VulkanRenderPipelineMixin")
            .build();

    private MeshTerrainRows() {
    }

    public static void register(HeadroomCore core) {
        core.register(MESH_TERRAIN);
    }
}
