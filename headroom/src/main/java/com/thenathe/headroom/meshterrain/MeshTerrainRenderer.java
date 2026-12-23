package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.meshterrain.RegionMeshlets.Tasks;
import com.thenathe.headroom.vulkan.DeviceMemory;
import java.nio.LongBuffer;
import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.EXTMeshShader;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkPhysicalDeviceMeshShaderPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

/**
 * Records the draws of regions inside the render pass Sodium or Vibrancy draws in, with whatever pipeline is set there.
 * Everything that can go wrong with a region comes before its first command, so it can still be drawn the usual way.
 */
final class MeshTerrainRenderer {
    /** For tests: {@code pipeline} or {@code draw}, for an error there. */
    static final String FAIL_PROPERTY = "headroom.mesh.fail";

    private static final Counter DRAWS = Counter.of("mesh_terrain.draws");
    private static final Counter MESHLETS = Counter.of("mesh_terrain.meshlets");
    private static final Counter OUTSIDE_VIEW = Counter.of("mesh_terrain.outside_view");
    private static final Counter FACING_AWAY = Counter.of("mesh_terrain.facing_away");
    private static final Counter HIDDEN = Counter.of("mesh_terrain.hidden");
    private static final Counter DRAWN = Counter.of("mesh_terrain.drawn");
    private static final Counter OCCLUDERS = Counter.of("mesh_terrain.occluders");
    private static final Counter TASK_LISTS = Counter.of("mesh_terrain.task_lists");

    /** The words of {@code Pass} in {@code terrain.task}: the camera's block, whether to count, four counts, and what the depth pyramid is for. */
    private static final int PASS_WORDS = 48;
    private static final int COUNTS_START = 4 * Integer.BYTES;
    private static final int PYRAMID_START = 8;
    // what pyramidUse can be
    private static final int PYRAMID_NOT_USED = 0;
    private static final int PYRAMID_DRAWS_OCCLUDERS = 1;
    private static final int PYRAMID_SKIPS_HIDDEN = 2;
    /** Bound where there is no pyramid. */
    private static final int NO_PYRAMID_BYTES = 16;
    /** What a shader sees of the tasks at once. A region with more is left to Sodium. */
    private static final int TASKS_BYTES = 1 << 18;
    private static final int MOST_TASKS = (TASKS_BYTES / Integer.BYTES - DrawTasks.HEADER_WORDS) / DrawTasks.WORDS;

    /** A few for each frame, of which the graphics card can still be busy with some. */
    private static final int MAX_PASS_SETS = 256;
    /** One for each of Sodium's buffers, which are shared by regions or belong to one. */
    private static final int MAX_VERTEX_SETS = 2048;

    private final VulkanDevice device;
    private final MeshPipelines shared;
    private final DeviceMemory memory;
    private final SharedWords meshletWords;
    private final SharedWords taskWords;
    private final SharedWords passWords;
    private final long descriptorPool;
    private final long longestStorage;
    private final int mostTasks;
    private final Map<GpuBuffer, Long> vertexSets = new IdentityHashMap<>();
    private final DrawTasks tasks = new DrawTasks();
    private final Occluders occluders;
    private final DeviceMemory.Buffer noPyramid;

    // of the pass that is being recorded
    private @Nullable OpenPass open;
    private @Nullable VulkanRenderPipeline source;
    private @Nullable MeshPipeline pipeline;
    private long passSet;
    private DeviceMemory.@Nullable Buffer boundMeshlets;
    private DeviceMemory.@Nullable Buffer boundTasks;
    private boolean isPipelineBound;
    private boolean isCounting;
    private boolean isDrawingOccluders;
    /** How many the tasks of this pass have. An array, as it is read when the pass is long over. */
    private int[] passMeshlets = new int[1];

    MeshTerrainRenderer(VulkanDevice device) {
        this.device = device;
        this.shared = MeshPipelines.of(device);
        this.memory = new DeviceMemory(device, "mesh terrain");
        int alignment;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var meshLimits = VkPhysicalDeviceMeshShaderPropertiesEXT.calloc(stack).sType$Default();
            var limits = VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(meshLimits);
            VK11.vkGetPhysicalDeviceProperties2(device.vkDevice().getPhysicalDevice(), limits);
            this.longestStorage = Integer.toUnsignedLong(limits.properties().limits().maxStorageBufferRange());
            alignment = (int) limits.properties().limits().minStorageBufferOffsetAlignment();
            long mostGroups = Math.min(Integer.toUnsignedLong(meshLimits.maxTaskWorkGroupCount(0)), Integer.toUnsignedLong(meshLimits.maxTaskWorkGroupTotalCount()));
            this.mostTasks = (int) Math.min(MOST_TASKS, mostGroups);
        }
        int unitWords = Math.max(alignment, PASS_WORDS * Integer.BYTES) / Integer.BYTES;
        this.meshletWords = new SharedWords(device, memory, MeshletBuilder.WORDS, 1 << 16, 0, longestStorage);
        this.taskWords = new SharedWords(device, memory, unitWords, 1 << 12, TASKS_BYTES, Integer.MAX_VALUE);
        this.passWords = new SharedWords(device, memory, unitWords, 64, 0, Integer.MAX_VALUE);
        this.descriptorPool = createPool();
        this.occluders = new Occluders(device, memory);
        this.noPyramid = memory.deviceLocal(NO_PYRAMID_BYTES, DeviceMemory.STORAGE);
    }

    private long createPool() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(3, stack);
            sizes.get(0).type(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(MAX_PASS_SETS * 3 + MAX_VERTEX_SETS);
            sizes.get(1).type(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER_DYNAMIC).descriptorCount(MAX_PASS_SETS);
            sizes.get(2).type(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(MAX_PASS_SETS);
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateDescriptorPool(device.vkDevice(), VkDescriptorPoolCreateInfo.calloc(stack).sType$Default()
                    .flags(VK10.VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT).maxSets(MAX_PASS_SETS + MAX_VERTEX_SETS).pPoolSizes(sizes), null, handle),
                    "make the descriptor pool of mesh terrain");
            return handle.get(0);
        }
    }

    RegionMeshlets createRegion() {
        return new RegionMeshlets(meshletWords, taskWords);
    }

    Occluders occluders() {
        return occluders;
    }

    /** What is drawn between this and {@link #finish} only tells what hides other terrain. */
    void beginOccluders() {
        finish();
        isDrawingOccluders = true;
    }

    /** False if the region is not ready or can't be drawn this way. Then nothing was recorded, and the game's pipeline is bound. */
    boolean draw(RenderPass pass, TerrainRenderPass terrainPass, ChunkRenderList sections, RegionMeshlets meshlets, int version, CameraTransform camera) {
        if (!(pass instanceof NamedUniforms named) || !(named.headroom$backend() instanceof OpenPass openPass)) {
            throw new IllegalStateException("The game's render pass is a " + pass.getClass().getName());
        }
        if (openPass != open || openPass.headroom$pipeline() != source) {
            begin(openPass);
        }
        if (pipeline == null) {
            return false;
        }

        RenderRegion region = sections.getRegion();
        int passIndex = DefaultTerrainRenderPasses.getPassIndex(terrainPass);
        Tasks toDraw = meshlets.tasks(passIndex);
        if (toDraw == null || toDraw.version() != version) {
            toDraw = listTasks(region.getStorage(terrainPass), sections, meshlets, passIndex, version, camera);
            meshlets.setTasks(passIndex, toDraw);
        }
        GpuBuffer vertices = region.getResources().getGeometryBuffer();
        if (!toDraw.isPossible() || vertices.size() > longestStorage) {
            bindSource();
            return false;
        }
        if (toDraw.piece() == null) {
            return true;
        }
        if ("draw".equals(System.getProperty(FAIL_PROPERTY))) {
            throw new IllegalStateException("a test asked for this");
        }
        if (passSet == 0 || boundMeshlets != meshletWords.buffer() || boundTasks != taskWords.buffer()) {
            passSet = createPassSet(named.headroom$uniforms(), camera);
        }
        long vertexSet = findVertexSet(vertices);
        if (passSet == 0 || vertexSet == 0) {
            bindSource();
            return false;
        }

        record(toDraw, vertexSet);
        return true;
    }

    private void record(Tasks toDraw, long vertexSet) {
        var commands = open.headroom$commands();
        open.headroom$bindDescriptors();
        if (!isPipelineBound) {
            VK10.vkCmdBindPipeline(commands, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.handle());
            isPipelineBound = true;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VK10.vkCmdBindDescriptorSets(commands, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.layout(), 1, stack.longs(passSet, vertexSet),
                    stack.ints((int) taskWords.offset(toDraw.piece())));
        }
        EXTMeshShader.vkCmdDrawMeshTasksEXT(commands, toDraw.count(), 1, 1);
        if (isDrawingOccluders) {
            return;
        }
        DRAWS.add();
        passMeshlets[0] += toDraw.meshletCount();
    }

    private void begin(OpenPass openPass) {
        close();
        open = openPass;
        source = openPass.headroom$pipeline();
        pipeline = source == null ? null : ((SourcePipeline) (Object) source).headroom$meshPipeline();
    }

    /** After the last region of a pass, or before anything else is drawn in it. */
    void finish() {
        close();
        isDrawingOccluders = false;
    }

    private void close() {
        bindSource();
        open = null;
        source = null;
        pipeline = null;
        passSet = 0;
        boundMeshlets = null;
        boundTasks = null;
    }

    private void bindSource() {
        if (isPipelineBound) {
            isPipelineBound = false;
            VK10.vkCmdBindPipeline(open.headroom$commands(), VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, source.vkPipeline());
        }
    }

    /** The sections in Sodium's order, without the directions that Sodium leaves out as well. */
    private Tasks listTasks(SectionRenderDataStorage storage, ChunkRenderList sections, RegionMeshlets meshlets, int pass, int version, CameraTransform camera) {
        TASK_LISTS.add();
        RenderRegion region = sections.getRegion();
        boolean leavesOutFacings = SodiumClientMod.options().performance.useBlockFaceCulling;
        tasks.begin(region.getOriginX(), region.getOriginY(), region.getOriginZ());
        ByteIterator iterator = sections.sectionsWithGeometryIterator(false);
        while (iterator != null && iterator.hasNext()) {
            int section = iterator.nextByteAsInt();
            long data = storage.getDataPointer(section);
            int facings = SectionRenderDataUnsafe.getSliceMask(data);
            if (leavesOutFacings) {
                facings &= DefaultChunkRenderer.getVisibleFaces(camera.intX, camera.intY, camera.intZ,
                        region.getChunkX() + LocalSectionIndex.unpackX(section),
                        region.getChunkY() + LocalSectionIndex.unpackY(section),
                        region.getChunkZ() + LocalSectionIndex.unpackZ(section));
            }
            if (facings == 0) {
                continue;
            }
            RegionMeshlets.Section ofSection = meshlets.get(pass, section);
            if (ofSection == null || ofSection.piece() == null || ofSection.meshlets().quadCount() * 4L != countVertices(data)) {
                // it was built while no meshlets were made
                return new Tasks(version, false, null, 0, 0);
            }
            tasks.addSection(section, (int) SectionRenderDataUnsafe.getBaseVertex(data), ofSection.piece().first(), ofSection.meshlets(), facings);
        }
        if (tasks.count() > mostTasks) {
            return new Tasks(version, false, null, 0, 0);
        }
        return new Tasks(version, true, tasks.count() == 0 ? null : taskWords.add(tasks.toArray()), tasks.count(), tasks.meshletCount());
    }

    private static long countVertices(long data) {
        long count = 0;
        for (int i = 0; i < ModelQuadFacing.COUNT; i++) {
            count += SectionRenderDataUnsafe.getVertexCount(data, i);
        }
        return count;
    }

    private long createPassSet(Map<String, Object> uniforms, CameraTransform camera) {
        if (!(uniforms.get("u_Globals") instanceof GpuBufferSlice globals)) {
            throw new IllegalStateException("nothing is bound as u_Globals");
        }
        long set = allocateSet(shared.passLayout());
        if (set == 0) {
            return 0;
        }
        device.createCommandEncoder().queueForDestroy(() -> VK10.vkFreeDescriptorSets(device.vkDevice(), descriptorPool, set));

        isCounting = Counter.isCounting();
        SharedWords.Piece ofPass = passWords.add(describePass(camera));
        passMeshlets = new int[1];
        if (isCounting) {
            readCountsLater(passWords.buffer().mapped + passWords.offset(ofPass) + COUNTS_START);
        }
        passWords.remove(ofPass);

        boundMeshlets = meshletWords.buffer();
        boundTasks = taskWords.buffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            DepthPyramid pyramid = occluders.pyramid();
            DeviceMemory.Buffer depths = pyramid == null ? noPyramid : pyramid.buffer();
            VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(5, stack);
            write(writes, stack, set, MeshPipelines.MESHLETS, VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, boundMeshlets.handle, 0, boundMeshlets.size);
            write(writes, stack, set, MeshPipelines.TASKS, VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER_DYNAMIC, boundTasks.handle, 0, TASKS_BYTES);
            write(writes, stack, set, MeshPipelines.GLOBALS, VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, handleOf(globals.buffer()), globals.offset(), globals.length());
            write(writes, stack, set, MeshPipelines.PASS, VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, passWords.buffer().handle, passWords.offset(ofPass), PASS_WORDS * Integer.BYTES);
            write(writes, stack, set, MeshPipelines.PYRAMID, VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, depths.handle, 0, depths.size);
            VK10.vkUpdateDescriptorSets(device.vkDevice(), writes, null);
        }
        return set;
    }

    private int[] describePass(CameraTransform camera) {
        int[] words = new int[PASS_WORDS];
        words[0] = camera.intX;
        words[1] = camera.intY;
        words[2] = camera.intZ;
        words[3] = isCounting ? 1 : 0;

        int use = findPyramidUse(camera);
        words[PYRAMID_START + 35] = use;
        Occluders.View view = occluders.view();
        if (use != PYRAMID_NOT_USED && view != null) {
            float[] matrix = new float[16];
            putFloats(words, PYRAMID_START, view.projection().get(matrix));
            putFloats(words, PYRAMID_START + 16, view.modelView().get(matrix));
            // each part on its own, as the whole numbers are too large for a float
            CameraTransform from = view.camera();
            putFloats(words, PYRAMID_START + 32, camera.intX - from.intX + (camera.fracX - from.fracX),
                    camera.intY - from.intY + (camera.fracY - from.fracY), camera.intZ - from.intZ + (camera.fracZ - from.fracZ));
            words[PYRAMID_START + 36] = occluders.pyramid().width();
            words[PYRAMID_START + 37] = occluders.pyramid().height();
        }
        return words;
    }

    private int findPyramidUse(CameraTransform camera) {
        if (isDrawingOccluders) {
            return PYRAMID_DRAWS_OCCLUDERS;
        }
        return pipeline.isHiddenByCloser() && occluders.isFor(camera, open.headroom$width(), open.headroom$height()) ? PYRAMID_SKIPS_HIDDEN : PYRAMID_NOT_USED;
    }

    private static void putFloats(int[] words, int start, float... values) {
        for (int i = 0; i < values.length; i++) {
            words[start + i] = Float.floatToRawIntBits(values[i]);
        }
    }

    /** The graphics card writes its counts to the buffer. They are read when it is done with the frame. */
    private void readCountsLater(long address) {
        boolean areOccluders = isDrawingOccluders;
        int[] meshlets = passMeshlets;
        device.createCommandEncoder().queueForDestroy(() -> {
            if (areOccluders) {
                OCCLUDERS.add(MemoryUtil.memGetInt(address + 12));
                return;
            }
            MESHLETS.add(meshlets[0]);
            OUTSIDE_VIEW.add(MemoryUtil.memGetInt(address));
            FACING_AWAY.add(MemoryUtil.memGetInt(address + 4));
            HIDDEN.add(MemoryUtil.memGetInt(address + 8));
            DRAWN.add(MemoryUtil.memGetInt(address + 12));
        });
    }

    private long findVertexSet(GpuBuffer vertices) {
        Long known = vertexSets.get(vertices);
        if (known != null) {
            return known;
        }
        vertexSets.entrySet().removeIf(entry -> {
            if (entry.getKey().isClosed()) {
                long unused = entry.getValue();
                device.createCommandEncoder().queueForDestroy(() -> VK10.vkFreeDescriptorSets(device.vkDevice(), descriptorPool, unused));
                return true;
            }
            return false;
        });
        long set = allocateSet(shared.verticesLayout());
        if (set != 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(1, stack);
                write(writes, stack, set, 0, VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, handleOf(vertices), 0, vertices.size());
                VK10.vkUpdateDescriptorSets(device.vkDevice(), writes, null);
            }
            vertexSets.put(vertices, set);
        }
        return set;
    }

    /** 0 if there is no room for another, which only leaves something to Sodium. */
    private long allocateSet(long layout) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer handle = stack.callocLong(1);
            int result = VK10.vkAllocateDescriptorSets(device.vkDevice(), VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                    .descriptorPool(descriptorPool).pSetLayouts(stack.longs(layout)), handle);
            if (result == VK11.VK_ERROR_OUT_OF_POOL_MEMORY || result == VK10.VK_ERROR_FRAGMENTED_POOL) {
                return 0;
            }
            DeviceMemory.check(result, "allocate a descriptor set for mesh terrain");
            return handle.get(0);
        }
    }

    private static long handleOf(GpuBuffer buffer) {
        return ((VulkanGpuBuffer) buffer).vkBuffer();
    }

    private static void write(VkWriteDescriptorSet.Buffer writes, MemoryStack stack, long set, int binding, int type, long handle, long offset, long length) {
        writes.get(binding).sType$Default().dstSet(set).dstBinding(binding).descriptorType(type).descriptorCount(1)
                .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(handle).offset(offset).range(length));
    }

    /** What is in the shared buffers now, for tests. */
    String describeMemory() {
        return "%d meshes and %d task lists in %d KiB".formatted(meshletWords.pieceCount(), taskWords.pieceCount(), memory.liveBytes() >> 10);
    }

    void release() {
        occluders.release();
        device.createCommandEncoder().queueForDestroy(() -> {
            VK10.vkDestroyDescriptorPool(device.vkDevice(), descriptorPool, null);
            memory.close();
        });
    }
}
