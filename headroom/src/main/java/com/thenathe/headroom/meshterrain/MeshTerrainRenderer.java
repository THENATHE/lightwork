package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.meshterrain.GroupLists.GroupList;
import com.thenathe.headroom.meshterrain.RegionGroups.Groups;
import com.thenathe.headroom.mixin.meshterrain.DefaultChunkRendererAccessor;
import com.thenathe.headroom.vulkan.DeviceMemory;
import java.nio.LongBuffer;
import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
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
import org.lwjgl.vulkan.EXTMeshShader;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkCommandBuffer;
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
    private static final Counter GROUPS = Counter.of("mesh_terrain.groups");
    private static final Counter LISTS = Counter.of("mesh_terrain.lists");

    /** One for each of Sodium's buffers, which are shared by regions or belong to one. */
    private static final int MAX_VERTEX_SETS = 2048;
    /** One for each buffer of {@link GroupLists}. */
    private static final int MAX_LIST_SETS = 256;

    private final VulkanDevice device;
    private final MeshPipelines shared;
    private final DeviceMemory memory;
    private final GroupLists lists;
    private final long descriptorPool;
    private final long longestStorage;
    private final int mostGroups;
    private final Map<GpuBuffer, Long> vertexSets = new IdentityHashMap<>();
    private final FaceGroups groups = new FaceGroups();

    // of the pass that is being recorded
    private @Nullable OpenPass open;
    private @Nullable VulkanRenderPipeline source;
    private @Nullable MeshPipeline pipeline;
    private boolean isPipelineBound;
    private long boundVertices;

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
            long mostAtOnce = Math.min(Integer.toUnsignedLong(meshLimits.maxMeshWorkGroupCount(0)), Integer.toUnsignedLong(meshLimits.maxMeshWorkGroupTotalCount()));
            this.mostGroups = (int) Math.min(GroupLists.LONGEST, mostAtOnce);
        }
        this.descriptorPool = createPool();
        this.lists = new GroupLists(device, memory, alignment, buffer ->
                createSet(shared.groupsLayout(), VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER_DYNAMIC, buffer.handle, GroupLists.LONGEST_BYTES));
    }

    private long createPool() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(2, stack);
            sizes.get(0).type(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(MAX_VERTEX_SETS);
            sizes.get(1).type(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER_DYNAMIC).descriptorCount(MAX_LIST_SETS);
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateDescriptorPool(device.vkDevice(), VkDescriptorPoolCreateInfo.calloc(stack).sType$Default()
                    .flags(VK10.VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT).maxSets(MAX_VERTEX_SETS + MAX_LIST_SETS).pPoolSizes(sizes), null, handle),
                    "make the descriptor pool of mesh terrain");
            return handle.get(0);
        }
    }

    /** False if the region can't be drawn this way. Then nothing was recorded, and the game's pipeline is bound. */
    boolean draw(RenderPass pass, TerrainRenderPass terrainPass, ChunkRenderList sections, RegionGroups kept, int version, CameraTransform camera) {
        if (!(pass instanceof BackedPass backed) || !(backed.headroom$backend() instanceof OpenPass openPass)) {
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
        Groups toDraw = kept.get(passIndex);
        if (toDraw == null || toDraw.version() != version) {
            toDraw = listGroups(region.getStorage(terrainPass), sections, version, camera);
            kept.set(passIndex, toDraw);
        }
        GpuBuffer vertices = region.getResources().getGeometryBuffer();
        if (!toDraw.isPossible() || vertices.size() > longestStorage) {
            bindSource();
            return false;
        }
        if (toDraw.list() == null) {
            return true;
        }
        if ("draw".equals(System.getProperty(FAIL_PROPERTY))) {
            throw new IllegalStateException("a test asked for this");
        }
        long vertexSet = findVertexSet(vertices);
        if (vertexSet == 0) {
            bindSource();
            return false;
        }

        record(toDraw.list(), vertexSet);
        return true;
    }

    private void record(GroupList list, long vertexSet) {
        VkCommandBuffer commands = open.headroom$commands();
        open.headroom$bindDescriptors();
        if (!isPipelineBound) {
            VK10.vkCmdBindPipeline(commands, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.handle());
            isPipelineBound = true;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (vertexSet != boundVertices) {
                VK10.vkCmdBindDescriptorSets(commands, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.layout(), MeshPipelines.VERTICES_SET, stack.longs(vertexSet), null);
                boundVertices = vertexSet;
            }
            VK10.vkCmdBindDescriptorSets(commands, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.layout(), MeshPipelines.GROUPS_SET, stack.longs(list.descriptorSet()),
                    stack.ints(list.offset()));
        }
        EXTMeshShader.vkCmdDrawMeshTasksEXT(commands, list.count(), 1, 1);
        DRAWS.add();
        RecentPasses.OF_THE_GAME.drew();
        GROUPS.add(list.count());
    }

    private void begin(OpenPass openPass) {
        finish();
        open = openPass;
        source = openPass.headroom$pipeline();
        pipeline = source == null ? null : ((SourcePipeline) (Object) source).headroom$meshPipeline();
    }

    /** After the last region of a pass, or before anything else is drawn in it. */
    void finish() {
        bindSource();
        open = null;
        source = null;
        pipeline = null;
        boundVertices = 0;
    }

    private void bindSource() {
        if (isPipelineBound) {
            isPipelineBound = false;
            VK10.vkCmdBindPipeline(open.headroom$commands(), VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, source.vkPipeline());
        }
    }

    /** What Sodium draws of the region: the sections in its order, without the directions that it leaves out. */
    private Groups listGroups(SectionRenderDataStorage storage, ChunkRenderList sections, int version, CameraTransform camera) {
        LISTS.add();
        RenderRegion region = sections.getRegion();
        boolean leavesOutFacings = SodiumClientMod.options().performance.useBlockFaceCulling;
        groups.begin();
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
            if (facings != 0) {
                DefaultChunkRendererAccessor.headroom$addDraws(groups, data, facings);
            }
        }
        if (groups.count() == 0) {
            return new Groups(version, groups.areComplete(), null);
        }
        GroupList list = groups.areComplete() && groups.count() <= mostGroups ? lists.add(groups) : null;
        return new Groups(version, list != null, list);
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
        long set = createSet(shared.verticesLayout(), VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, ((VulkanGpuBuffer) vertices).vkBuffer(), vertices.size());
        if (set != 0) {
            vertexSets.put(vertices, set);
        }
        return set;
    }

    /** With the start of a buffer. 0 if there is no room for another set, which only leaves something to Sodium. */
    private long createSet(long layout, int type, long buffer, long length) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer handle = stack.callocLong(1);
            int result = VK10.vkAllocateDescriptorSets(device.vkDevice(), VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                    .descriptorPool(descriptorPool).pSetLayouts(stack.longs(layout)), handle);
            if (result == VK11.VK_ERROR_OUT_OF_POOL_MEMORY || result == VK10.VK_ERROR_FRAGMENTED_POOL) {
                return 0;
            }
            DeviceMemory.check(result, "allocate a descriptor set for mesh terrain");
            long set = handle.get(0);
            VK10.vkUpdateDescriptorSets(device.vkDevice(), VkWriteDescriptorSet.calloc(1, stack).sType$Default().dstSet(set).descriptorType(type).descriptorCount(1)
                    .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(buffer).range(length)), null);
            return set;
        }
    }

    /** What is in the shared buffers now, for tests. */
    String describeMemory() {
        return "%d lists in %d KiB".formatted(lists.listCount(), memory.liveBytes() >> 10);
    }

    void release() {
        device.createCommandEncoder().queueForDestroy(() -> {
            VK10.vkDestroyDescriptorPool(device.vkDevice(), descriptorPool, null);
            memory.close();
        });
    }
}
