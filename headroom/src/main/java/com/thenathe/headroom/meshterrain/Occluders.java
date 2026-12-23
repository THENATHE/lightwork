package com.thenathe.headroom.meshterrain;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.vulkan.DeviceMemory;
import com.thenathe.litelights.api.DerivedPipelines;
import java.nio.ByteBuffer;
import java.util.Iterator;
import java.util.LinkedHashMap;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

/**
 * Finds out what the terrain of a frame hides, before any of it is drawn. The solid faces that don't move are drawn once
 * more, only for their depth, and {@link DepthPyramid} is made of that. The task stage then leaves out the meshlets that
 * are behind it in every pass with the same view.
 *
 * <p>So nothing that is drawn depends on an older frame, and nothing can pop up late however fast the camera moves. The
 * older frame's pyramid only keeps this first pass small: what was hidden then isn't drawn in it. If that was wrong, less is
 * hidden this time.
 */
final class Occluders {
    /** Where the pyramid was seen from. */
    record View(Matrix4f projection, Matrix4f modelView, CameraTransform camera) {
        boolean isFrom(CameraTransform other) {
            return camera.intX == other.intX && camera.intY == other.intY && camera.intZ == other.intZ
                    && camera.fracX == other.fracX && camera.fracY == other.fracY && camera.fracZ == other.fracZ;
        }
    }

    private static final Identifier FRAGMENT_SHADER = Identifier.fromNamespaceAndPath("headroom", "meshterrain/occluders");
    private static final DerivedPipelines.Kind PIPELINES = DerivedPipelines.kind(DerivedPipelines.Role.SEPARATE, Occluders::createPipeline);

    /** As large as Sodium's own, which starts with the matrices, the colour of the fog and the camera's place in its block. */
    private static final int GLOBALS_BYTES = 256;
    private static final int CAMERA_OFFSET = 36 * Float.BYTES;
    /** What Sodium pushes for each region: where it is, a time and its number. */
    private static final int PUSH_CONSTANTS_BYTES = 20;
    private static final int UNIFORM_ALIGNMENT = 256;

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private @Nullable RenderTarget target;
    private @Nullable DepthPyramid pyramid;
    private @Nullable View view;
    private boolean isCurrent;

    Occluders(VulkanDevice device, DeviceMemory memory) {
        this.device = device;
        this.memory = memory;
    }

    /** Once everything that Sodium draws in this frame is known, and before the first render pass that draws terrain. */
    void prepare(MeshTerrainRenderer renderer, ChunkRenderListIterable regions, ChunkRenderMatrices matrices, CameraTransform camera, GpuBuffer sectionTimes) {
        isCurrent = false;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (target == null || target.width != main.width || target.height != main.height) {
            resize(main.width, main.height);
        }

        RenderPipeline pipeline = pipeline();
        var descriptor = RenderPassDescriptor.builder(() -> "Terrain that hides other terrain", RenderPassLayouts.DEPTH_ONLY);
        descriptor.withAttachment(target.getDepthTextureView(), 0F);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());
            if (compiled == null) {
                throw new IllegalStateException("its pipeline could not be made");
            }
            pass.setPipeline(compiled);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("u_Globals", uploadGlobals(matrices, camera));
            pass.setUniform("u_SectionTimeInfo", sectionTimes);
            pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setUniform("u_BlockTex", DefaultTerrainRenderPasses.SOLID.getAtlas(),
                    ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getTerrainSampler());
            draw(renderer, pass, regions, camera);
        }
        pyramid.update();
        view = new View(new Matrix4f(matrices.projection()), new Matrix4f(matrices.modelView()), camera);
        isCurrent = true;
    }

    private static void draw(MeshTerrainRenderer renderer, RenderPass pass, ChunkRenderListIterable regions, CameraTransform camera) {
        renderer.beginOccluders();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer constants = stack.calloc(PUSH_CONSTANTS_BYTES);
            Iterator<ChunkRenderList> iterator = regions.iterator(false);
            while (iterator.hasNext()) {
                ChunkRenderList sections = iterator.next();
                RenderRegion region = sections.getRegion();
                if (region.getStorage(DefaultTerrainRenderPasses.SOLID) == null || region.getResources() == null
                        || region.getCachedBatch(DefaultTerrainRenderPasses.SOLID).isEmpty()) {
                    continue;
                }
                constants.putFloat(0, region.getOriginX() - camera.intX).putFloat(4, region.getOriginY() - camera.intY).putFloat(8, region.getOriginZ() - camera.intZ);
                pass.pushConstants(constants);
                MeshTerrain.drawOccluders(renderer, pass, sections, camera);
            }
        } finally {
            renderer.finish();
        }
    }

    private void resize(int width, int height) {
        release();
        target = new TextureTarget("Terrain that hides other terrain", width, height, null, GpuFormat.D32_FLOAT);
        pyramid = new DepthPyramid(device, memory, target.getDepthTextureView());
    }

    /** Sodium's for solid terrain, so with the vertex shader that places it when it is drawn, but only for the depth. */
    private static RenderPipeline pipeline() {
        RenderPipeline source = SodiumTerrainPipelines.compileProgram(new ShaderCompilationParameters(DefaultTerrainRenderPasses.SOLID, null,
                Minecraft.getInstance().options.improvedFog().get(), Minecraft.getInstance().gameRenderer.useImprovedTransparency(), false,
                SodiumClientMod.options().performance.useSphericalRenderFog, ChunkMeshFormats.getCurrent()));
        RenderPipeline pipeline = PIPELINES.of(source);
        if (pipeline == null) {
            throw new IllegalStateException("Sodium's pipeline has no shaders");
        }
        return pipeline;
    }

    private static @Nullable RenderPipeline createPipeline(RenderPipeline source) {
        var shaders = new LinkedHashMap<>(source.getShaders());
        if (shaders.replace(ShaderType.FRAGMENT, FRAGMENT_SHADER) == null) {
            return null;
        }
        // the constructor is only open to subclasses
        return new RenderPipeline(source.getLocation().withSuffix("/headroom_occluders"), shaders, source.getShaderDefines(), source.getBindGroupLayouts(),
                new ColorTargetState[0], source.getDepthStencilState(), source.getPolygonMode(), source.isCull(),
                source.getVertexFormatBindings().toArray(VertexFormat[]::new), source.getPrimitiveTopology(), source.pushConstantSize()) {
        };
    }

    /** Sodium makes its own later in the frame, when it knows the fog. Only the vertices' places count here. */
    private static GpuBufferSlice uploadGlobals(ChunkRenderMatrices matrices, CameraTransform camera) {
        try (var globals = RenderSystem.getDevice().createCommandEncoder().transientMemory().allocateGpuMapped(GLOBALS_BYTES, UNIFORM_ALIGNMENT, GpuBuffer.USAGE_UNIFORM)) {
            ByteBuffer data = globals.data();
            for (int i = 0; i < GLOBALS_BYTES; i++) {
                data.put(i, (byte) 0);
            }
            matrices.projection().get(0, data);
            matrices.modelView().get(16 * Float.BYTES, data);
            data.putFloat(CAMERA_OFFSET, camera.fracX).putFloat(CAMERA_OFFSET + 4, camera.fracY).putFloat(CAMERA_OFFSET + 8, camera.fracZ);
            return globals.slice();
        }
    }

    /** The terrain is no longer what it was when the pyramid was made. */
    void outdate() {
        isCurrent = false;
    }

    @Nullable DepthPyramid pyramid() {
        return pyramid;
    }

    /** Of the newest pyramid, null if there is none yet. */
    @Nullable View view() {
        return view;
    }

    /** Whether the pyramid tells what is hidden in a picture of this size from there. The shader compares the matrices as well. */
    boolean isFor(CameraTransform camera, int width, int height) {
        return isCurrent && view != null && view.isFrom(camera) && pyramid != null && pyramid.width() == width && pyramid.height() == height;
    }

    void release() {
        isCurrent = false;
        view = null;
        if (pyramid != null) {
            pyramid.release();
            pyramid = null;
        }
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
    }
}
