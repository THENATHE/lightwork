package com.thenathe.headroom.meshterrain;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDeviceLossException;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.core.Optimization;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where mesh terrain meets Sodium, and Vibrancy's passes over the same terrain. Sodium builds, sorts and uploads everything
 * as always. Where it would draw the solid or cutout faces of a region, {@link MeshTerrainRenderer} draws the same faces from
 * the same buffer, with a mesh shader made of the same vertex shader and with the same fragment shader. What is drawn is taken
 * from Sodium's own draws ({@link FaceGroups}), so nothing has to be built for it, and it can be turned on and off at any time.
 *
 * <p>Whatever goes wrong while drawing turns the row off, and the region is drawn the usual way in the same frame. A shader
 * that can't be used only leaves its own passes to the usual way.
 */
public final class MeshTerrain {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final Optimization ROW = MeshTerrainRows.MESH_TERRAIN;
    private static final Counter LEFT_TO_SODIUM = Counter.of("mesh_terrain.left_to_sodium");

    private static final Map<RenderRegion, RegionGroups> REGIONS = new HashMap<>();
    private static @Nullable MeshTerrainRenderer renderer;

    /** Why the passes with these pipelines are drawn the usual way. */
    private static final Map<String, String> UNUSABLE = new TreeMap<>();

    private MeshTerrain() {
    }

    public static void forgetRegion(RenderRegion region) {
        RegionGroups kept = REGIONS.remove(region);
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
            RegionGroups groups = REGIONS.computeIfAbsent(sections.getRegion(), region -> new RegionGroups());
            boolean isDrawn = renderer().draw(pass, terrainPass, sections, groups, ((CountedBatch) batch).headroom$version(), camera);
            if (!isDrawn) {
                LEFT_TO_SODIUM.add();
                RecentPasses.OF_THE_GAME.left();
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

    /** Puts the pipeline back that the game believes is set. */
    public static void finish() {
        if (renderer != null) {
            renderer.finish();
        }
        if (ROW.isActive()) {
            RecentPasses.OF_THE_GAME.finish(System.nanoTime());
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

    /** Lets go of the lists and all buffers, once the graphics card is done with them. The pipelines stay with the game's. */
    public static void release() {
        REGIONS.clear();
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
