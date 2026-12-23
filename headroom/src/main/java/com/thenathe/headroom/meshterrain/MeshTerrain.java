package com.thenathe.headroom.meshterrain;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDeviceLossException;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.litelights.api.MovingTextures;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where mesh terrain meets Sodium, and Vibrancy's passes over the same terrain. Sodium builds, sorts and uploads everything
 * as always. For each section it builds, the faces are also cut into {@link Meshlets}, and where it would draw the solid or
 * cutout faces of a region, {@link MeshTerrainRenderer} draws the same faces from the same buffer, with a mesh shader made
 * of the same vertex shader and with the same fragment shader.
 *
 * <p>Whatever goes wrong while drawing turns the row off, and the region is drawn the usual way in the same frame. A shader
 * that can't be used only leaves its own passes to the usual way.
 */
public final class MeshTerrain {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final Optimization ROW = MeshTerrainRows.MESH_TERRAIN;
    private static final Counter BUILT_MESHLETS = Counter.of("mesh_terrain.built.meshlets");
    private static final Counter BUILT_QUADS = Counter.of("mesh_terrain.built.quads");
    private static final Counter LEFT_TO_SODIUM = Counter.of("mesh_terrain.left_to_sodium");

    private static final Map<RenderRegion, RegionMeshlets> REGIONS = new HashMap<>();
    private static @Nullable MeshTerrainRenderer renderer;
    /** The one that tells how the kept sections move. */
    private static MovingTextures.@Nullable Grid usedGrid;

    /** Until the game is started again, or the row is turned off and on. */
    private static boolean isOcclusionBroken;

    /** Why the passes with these pipelines are drawn the usual way. */
    private static final Map<String, String> UNUSABLE = new TreeMap<>();

    private MeshTerrain() {
    }

    /** On the thread that built the section. */
    public static @Nullable Meshlets @Nullable [] makeMeshlets(Map<TerrainRenderPass, BuiltSectionMeshParts> meshes) {
        if (!ROW.isActive() || meshes.isEmpty()) {
            return null;
        }
        try {
            Meshlets[] made = new Meshlets[RegionMeshlets.PASSES];
            for (int pass = 0; pass < RegionMeshlets.PASSES; pass++) {
                BuiltSectionMeshParts mesh = meshes.get(DefaultTerrainRenderPasses.ALL[pass]);
                if (mesh != null) {
                    made[pass] = MeshletBuilder.build(mesh.getVertexData().getDirectBuffer(), mesh.getVertexSegments(), MovingTextures.grid());
                    BUILT_MESHLETS.add(made[pass].count());
                    BUILT_QUADS.add(made[pass].quadCount());
                }
            }
            return made;
        } catch (RuntimeException | LinkageError problem) {
            fail("a section could not be cut into meshlets", problem);
            return null;
        }
    }

    /** After Sodium uploaded sections of a region. */
    public static void keepMeshlets(RenderRegion region, Collection<BuilderTaskOutput> results) {
        if (!ROW.isActive()) {
            return;
        }
        try {
            RegionMeshlets kept = REGIONS.computeIfAbsent(region, key -> renderer().createRegion());
            renderer().occluders().outdate();
            for (BuilderTaskOutput result : results) {
                // the others only sorted a section's translucent faces again
                if (result instanceof BuiltMeshlets built) {
                    for (int pass = 0; pass < RegionMeshlets.PASSES; pass++) {
                        kept.set(pass, result.section.getSectionIndex(), withMotion(built.headroom$meshlets(pass)));
                    }
                }
            }
        } catch (RuntimeException | LinkageError problem) {
            fail("the meshlets of a section could not be stored", problem);
        }
    }

    private static @Nullable Meshlets withMotion(@Nullable Meshlets meshlets) {
        if (usedGrid == null) {
            usedGrid = MovingTextures.grid();
        }
        return meshlets == null || meshlets.textures() == null || usedGrid == null ? meshlets : MeshletBuilder.findMotion(meshlets, usedGrid);
    }

    /** Once {@link MovingTextures} knows more, or something else. */
    static void followTextures() {
        MovingTextures.Grid grid = MovingTextures.grid();
        if (grid != null && usedGrid != null && !usedGrid.isSame(grid)) {
            // which faces have which texture is forgotten by now
            Minecraft.getInstance().levelExtractor.allChanged();
        } else if (grid != null) {
            REGIONS.values().forEach(region -> region.findMotion(grid));
        }
        // with a new atlas, the game builds all sections again itself
        usedGrid = grid;
    }

    public static void forgetSection(RenderRegion region, int section) {
        RegionMeshlets kept = REGIONS.get(region);
        if (kept != null) {
            for (int pass = 0; pass < RegionMeshlets.PASSES; pass++) {
                kept.set(pass, section, null);
            }
        }
    }

    public static void forgetRegion(RenderRegion region) {
        RegionMeshlets kept = REGIONS.remove(region);
        if (kept != null) {
            kept.clear();
        }
    }

    /**
     * In place of {@code batch}, with the pipeline, uniforms, vertex buffer and push constants that are set for it. False if
     * it has to be drawn itself. Call {@link #finish} after the last region.
     */
    public static boolean draw(RenderPass pass, TerrainRenderPass terrainPass, ChunkRenderList sections, MultiDrawBatch batch, CameraTransform camera) {
        if (!ROW.isActive() || terrainPass.isTranslucent()) {
            return false;
        }
        try {
            RegionMeshlets meshlets = REGIONS.get(sections.getRegion());
            boolean isDrawn = false;
            if (meshlets != null) {
                isDrawn = renderer().draw(pass, terrainPass, sections, meshlets, ((CountedBatch) batch).headroom$version(), camera);
            } else {
                finish();
            }
            if (!isDrawn) {
                LEFT_TO_SODIUM.add();
            }
            return isDrawn;
        } catch (GpuDeviceLossException loss) {
            // nothing can draw any more, and the game has to hear of it
            throw loss;
        } catch (RuntimeException | LinkageError problem) {
            finish();
            fail("it could not draw", problem);
            return false;
        }
    }

    /**
     * Before any terrain of a frame is drawn, and once Sodium knows what it will draw. If this goes wrong, only faces behind
     * others are drawn again.
     */
    public static void findHidden(ChunkRenderListIterable regions, ChunkRenderMatrices matrices, CameraTransform camera, GpuBuffer sectionTimes) {
        if (!ROW.isActive() || renderer == null || isOcclusionBroken) {
            return;
        }
        if (!MeshTerrainRows.OCCLUSION.get()) {
            renderer.occluders().release();
            return;
        }
        try {
            if ("occlusion".equals(System.getProperty(MeshTerrainRenderer.FAIL_PROPERTY))) {
                throw new IllegalStateException("a test asked for this");
            }
            renderer.occluders().prepare(renderer, regions, matrices, camera, sectionTimes);
        } catch (GpuDeviceLossException loss) {
            throw loss;
        } catch (RuntimeException | LinkageError problem) {
            isOcclusionBroken = true;
            renderer.finish();
            renderer.occluders().release();
            LOGGER.warn("Mesh terrain also draws what is hidden: {}", problem.getMessage());
            LOGGER.debug("Mesh terrain can't tell what is hidden", problem);
            reportUnusable("occlusion culling", String.valueOf(problem.getMessage()));
        }
    }

    /** Like {@link #draw}, for solid terrain. A region that can't be drawn this way hides nothing. */
    static void drawOccluders(MeshTerrainRenderer renderer, RenderPass pass, ChunkRenderList sections, CameraTransform camera) {
        RegionMeshlets meshlets = REGIONS.get(sections.getRegion());
        if (meshlets != null) {
            CountedBatch batch = (CountedBatch) sections.getRegion().getCachedBatch(DefaultTerrainRenderPasses.SOLID);
            renderer.draw(pass, DefaultTerrainRenderPasses.SOLID, sections, meshlets, batch.headroom$version(), camera);
        }
    }

    /** Puts the pipeline back that the game believes is set. */
    public static void finish() {
        if (renderer != null) {
            renderer.finish();
        }
    }

    private static MeshTerrainRenderer renderer() {
        if (renderer == null) {
            renderer = new MeshTerrainRenderer(MeshTerrainSupport.FEATURES.device());
        }
        return renderer;
    }

    /** Also while the row is off, as a pipeline is only made once and the row can be turned on after that. */
    public static void keepVertexShader(RenderPipeline pipeline, ShaderSource sources, GlslCompiler compiler, DeviceInfo device, CreateInfo info) {
        try {
            TerrainShaders.keep(pipeline, sources, compiler, device, info);
        } catch (RuntimeException | LinkageError problem) {
            TerrainShaders.forget();
            leaveOut(info.name(), problem);
        }
    }

    /** Whether the pipeline that is being made on this thread draws terrain, on a device with mesh shaders. */
    public static boolean isTerrain(VulkanDevice device, CreateInfo info) {
        return TerrainShaders.find(info) != null && MeshTerrainSupport.FEATURES.areOn(device);
    }

    /** What a mesh pipeline like it is made from, or null if there can't be one. */
    public static @Nullable TerrainPipeline takeTerrain(VulkanDevice device, CreateInfo info) {
        TerrainPipeline terrain = isTerrain(device, info) ? TerrainShaders.find(info) : null;
        TerrainShaders.forget();
        return terrain;
    }

    /** The terrain's own are made along with the game's, so nothing stutters when it is first drawn. */
    public static boolean isNeededRightAway(TerrainPipeline terrain) {
        return ROW.isActive() && terrain.drawsTheTerrainItself();
    }

    public static @Nullable MeshPipeline makePipeline(VulkanDevice device, TerrainPipeline terrain, long setLayout, long fragmentModule) {
        String name = terrain.info().name();
        try {
            String reason = terrain.unsupported();
            if (reason != null) {
                throw new MeshShaderSource.Unsupported(reason);
            }
            MeshPipeline pipeline = MeshPipelines.of(device).create(terrain, setLayout, fragmentModule);
            LOGGER.info("Mesh terrain can draw {}", name);
            reportUnusable(name, null);
            return pipeline;
        } catch (MeshShaderSource.Unsupported | RuntimeException | LinkageError problem) {
            leaveOut(name, problem);
            return null;
        }
    }

    private static void leaveOut(String pipeline, Throwable problem) {
        LOGGER.warn("Mesh terrain leaves {} to the usual way: {}", pipeline, problem.getMessage());
        LOGGER.debug("Mesh terrain can't draw {}", pipeline, problem);
        reportUnusable(pipeline, String.valueOf(problem.getMessage()));
    }

    private static void reportUnusable(String pipeline, @Nullable String reason) {
        synchronized (UNUSABLE) {
            if (reason == null) {
                UNUSABLE.remove(pipeline);
            } else {
                UNUSABLE.put(pipeline, reason.lines().findFirst().orElse(""));
            }
            var first = UNUSABLE.entrySet().stream().findFirst();
            ROW.setLimitation(first.map(entry -> "without " + entry.getKey() + ": " + entry.getValue()).orElse(null));
        }
    }

    private static void fail(String what, Throwable problem) {
        LOGGER.debug("Mesh terrain failed", problem);
        ROW.fail(what + ", Sodium draws all terrain: " + problem.getMessage());
    }

    /** Lets go of the meshlets and all buffers, once the graphics card is done with them. The pipelines stay with the game's. */
    public static void release() {
        REGIONS.clear();
        usedGrid = null;
        if (isOcclusionBroken) {
            isOcclusionBroken = false;
            reportUnusable("occlusion culling", null);
        }
        if (renderer != null) {
            renderer.finish();
            renderer.release();
            renderer = null;
        }
    }

    /** As the device is closed, so nothing of ours is left on it. */
    public static void releaseAll() {
        release();
        MeshPipelines.release();
    }

    /** For tests. */
    public static String describeMemory() {
        return renderer == null ? "nothing" : renderer.describeMemory();
    }
}
