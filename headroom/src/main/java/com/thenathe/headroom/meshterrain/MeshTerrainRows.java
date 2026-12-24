package com.thenathe.headroom.meshterrain;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.OptimizationGroup;
import com.thenathe.headroom.core.Setting;
import com.thenathe.headroom.core.StandDown;

public final class MeshTerrainRows {
    /** Whether faces behind other terrain are left out as well. Finding them has cost more than it saved wherever it was measured. */
    public static final Setting<Boolean> OCCLUSION = Setting.toggle("mesh_terrain.occlusion", false);

    /**
     * Sodium's solid and cutout chunk meshes drawn with mesh shaders, in every pass over them that the camera sees.
     * Automatic leaves everything to Sodium, which was faster in every measurement so far (docs/TIMINGS.md).
     */
    public static final Optimization MESH_TERRAIN = Optimization.automatic("mesh_terrain.mode")
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .awaitingNumber()
            .with(OCCLUSION)
            .needs("sodium", "Sodium", "0.9.4")
            .givesWay(StandDown.to("meshelium", "Meshelium").always(), StandDown.to("nvidium", "Nvidium").always())
            .mixins("meshterrain.ChunkBuildOutputMixin", "meshterrain.DefaultChunkRendererMixin", "meshterrain.FrontendRenderPassMixin",
                    "meshterrain.GlslCompilerAccessor", "meshterrain.MultiDrawBatchMixin", "meshterrain.PipelineBuilderMixin",
                    "meshterrain.RenderRegionManagerMixin", "meshterrain.RenderRegionMixin", "meshterrain.RenderSectionManagerMixin",
                    "meshterrain.SodiumWorldRendererAccessor", "meshterrain.VulkanConstMixin", "meshterrain.VulkanDeviceMixin",
                    "meshterrain.VulkanRenderPassMixin", "meshterrain.VulkanRenderPipelineMixin")
            .build();

    private MeshTerrainRows() {
    }

    public static void register(HeadroomCore core) {
        core.register(MESH_TERRAIN);
    }
}
