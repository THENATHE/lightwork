package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.mixin.collection.DefaultChunkRendererAccessor;
import net.typho.vibrancy.mixin.collection.SodiumWorldRendererAccessor;
import net.typho.vibrancy.mixin.render.RenderSectionManagerAccessor;

/** Repeats the draws Sodium already has for this frame, which are the terrain that the camera sees. */
public final class VisibleTerrain {
    private VisibleTerrain() {
    }

    /** Whether there is any region that {@code isWanted} says yes to. */
    public static boolean hasAny(boolean translucent, Predicate<ChunkRenderList> isWanted) {
        RenderSectionManager sectionManager = Vibrancy.getSectionManager();

        if (sectionManager == null) {
            return false;
        }

        Iterator<ChunkRenderList> renderLists = sectionManager.getRenderLists().iterator(translucent);

        while (renderLists.hasNext()) {
            if (isWanted.test(renderLists.next())) {
                return true;
            }
        }

        return false;
    }

    /**
     * {@code pipeline} has to be set, and Sodium's globals if it is for solid terrain. Mesh terrain draws it the same way as
     * the terrain it lies on, if it is on. {@code setUp} is called for each region that has any draws, before its first one.
     */
    public static void draw(RenderPass pass, RenderPipeline pipeline, CameraTransform camera, boolean translucent, Consumer<RenderRegion> setUp) {
        draw(pass, pipeline, camera, translucent, list -> true, setUp);
    }

    /** The same for the regions that {@code isWanted} says yes to. */
    public static void draw(RenderPass pass, RenderPipeline pipeline, CameraTransform camera, boolean translucent, Predicate<ChunkRenderList> isWanted, Consumer<RenderRegion> setUp) {
        RenderSectionManager sectionManager = Vibrancy.getSectionManager();

        if (sectionManager == null || !(((RenderSectionManagerAccessor) sectionManager).vibrancy$chunkRenderer() instanceof DefaultChunkRendererAccessor chunkRenderer)) {
            return;
        }

        boolean hasSortedIndices = translucent && ((SodiumWorldRendererAccessor) SodiumWorldRenderer.instance()).vibrancy$useTranslucencySorting();
        DrawContext drawContext = chunkRenderer.vibrancy$drawContext();

        if (!hasSortedIndices) {
            GpuBuffer sharedIndices = chunkRenderer.vibrancy$sharedIndexBuffer().getBufferObject();

            if (sharedIndices == null) {
                return;
            }

            pass.setIndexBuffer(sharedIndices, IndexType.INT);
        }

        drawContext.setContext(pass, pipeline);

        List<TerrainRenderPass> terrainPasses = translucent ? Vibrancy.translucentPasses : Vibrancy.solidPasses;
        Iterator<ChunkRenderList> renderLists = sectionManager.getRenderLists().iterator(translucent);
        // many regions share one
        GpuBuffer geometry = null;

        while (renderLists.hasNext()) {
            ChunkRenderList sections = renderLists.next();
            RenderRegion region = sections.getRegion();
            RenderRegion.DeviceResources resources = region.getResources();

            if (resources == null || !isWanted.test(sections)) {
                continue;
            }

            boolean isSetUp = false;

            for (TerrainRenderPass terrainPass : terrainPasses) {
                if (region.getStorage(terrainPass) == null) {
                    continue;
                }

                MultiDrawBatch batch = region.getCachedBatch(terrainPass);

                if (batch.isEmpty()) {
                    continue;
                }

                if (!isSetUp) {
                    setUp.accept(region);

                    if (geometry != resources.getGeometryBuffer()) {
                        geometry = resources.getGeometryBuffer();
                        pass.setVertexBuffer(0, geometry.slice());
                    }

                    if (hasSortedIndices) {
                        pass.setIndexBuffer(resources.getIndexBuffer(), IndexType.INT);
                    }

                    isSetUp = true;
                }

                if (!MeshTerrain.draw(pass, terrainPass, sections, batch, camera)) {
                    batch.draw(drawContext);
                }
                Vibrancy.drawCallsThisFrame++;
            }
        }

        MeshTerrain.finish();
        drawContext.endDraw();
    }
}
