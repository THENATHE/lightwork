package com.thenathe.lightwork.lighting.rt;

import static com.thenathe.lightwork.engine.vulkan.Barriers.STAGE_COPY;
import static com.thenathe.lightwork.engine.vulkan.Barriers.STAGE_FRAGMENT;
import static com.thenathe.lightwork.engine.vulkan.Barriers.barrier;
import static com.thenathe.lightwork.engine.vulkan.DeviceMemory.align;
import static com.thenathe.lightwork.lighting.rt.AccelerationStructures.READ_STRUCTURE;
import static com.thenathe.lightwork.lighting.rt.AccelerationStructures.STAGE_BUILD;
import static com.thenathe.lightwork.lighting.rt.AccelerationStructures.TRIANGLES_PER_QUAD;
import static com.thenathe.lightwork.lighting.rt.AccelerationStructures.WRITE_STRUCTURE;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.KHRAccelerationStructure;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkAccelerationStructureBuildGeometryInfoKHR;
import org.lwjgl.vulkan.VkAccelerationStructureBuildRangeInfoKHR;
import org.lwjgl.vulkan.VkAccelerationStructureBuildSizesInfoKHR;
import org.lwjgl.vulkan.VkAccelerationStructureGeometryKHR;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The structures of mobs, and a small scene with only those in it. Terrain has its own, so nothing about that is built again
 * because a mob moved. Structures are made for being built quickly and always built anew, which for a few hundred
 * triangles takes about as long as fitting the old one to the new pose and leaves no bad one behind when a mob turns around.
 */
final class MobStructures {
    private static final int BOTTOM_FLAGS = KHRAccelerationStructure.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR;
    /** The address of what the shader looks up for a mob. */
    private static final int TABLE_ENTRY_BYTES = Long.BYTES;

    /** The structure of one mob with what the shader looks up in it. */
    final class Model {
        private AccelerationStructures.@Nullable Structure structure;
        private DeviceMemory.@Nullable Buffer shading;

        long bytes() {
            return (structure == null ? 0 : structure.buffer.size) + (shading == null ? 0 : shading.size);
        }

        void release() {
            if (structure != null) {
                structure.release();
                structure = null;
            }
            if (shading != null) {
                shading.release();
                shading = null;
            }
        }
    }

    /** A mob in the scene, at a place relative to its origin. {@code mask} is what a ray needs one bit of to meet it. */
    record Placement(long structure, long shading, float x, float y, float z, int mask) {
    }

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final AccelerationStructures structures;
    private final AccelerationStructures.Scratch scratch;
    private final AccelerationStructures.Scene scene;
    private DeviceMemory.@Nullable Buffer table;
    private List<Placement> placements = List.of();

    MobStructures(VulkanDevice device, DeviceMemory memory, AccelerationStructures structures) {
        this.device = device;
        this.memory = memory;
        this.structures = structures;
        scratch = structures.new Scratch();
        scene = structures.new Scene();
    }

    /** Builds a structure from the pose of each, all in one batch. */
    void build(VkCommandBuffer commands, List<MobModel> models) {
        List<MobModel> filled = new ArrayList<>();
        int quads = 0;
        int shadedQuads = 0;
        int largest = 0;
        for (MobModel model : models) {
            if (model.pose.quads() > 0) {
                filled.add(model);
                quads += model.pose.quads();
                shadedQuads += model.pose.otherQuads();
                largest = Math.max(largest, Math.max(model.pose.solidQuads(), model.pose.otherQuads()));
            }
        }
        if (filled.isEmpty()) {
            return;
        }

        structures.ensureQuadIndices(largest);
        DeviceMemory.Buffer positions = memory.upload((long) quads * SectionMesh.POSITION_BYTES_PER_QUAD, DeviceMemory.BUILD_INPUT);
        DeviceMemory.Buffer shading = memory.upload((long) Math.max(shadedQuads, 1) * MobPose.SHADING_BYTES_PER_QUAD,
                VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT | DeviceMemory.ADDRESSABLE);

        var infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(filled.size());
        var geometries = VkAccelerationStructureGeometryKHR.calloc(filled.size() * 2);
        var ranges = VkAccelerationStructureBuildRangeInfoKHR.calloc(filled.size() * 2);
        var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc().sType$Default();
        PointerBuffer rangePointers = MemoryUtil.memAllocPointer(filled.size());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // earlier frames may still look up what is written here
            barrier(commands, stack, STAGE_FRAGMENT, VK10.VK_ACCESS_SHADER_READ_BIT, STAGE_COPY, VK10.VK_ACCESS_TRANSFER_WRITE_BIT);

            long scratchSize = 0;
            long[] scratchOffsets = new long[filled.size()];
            long positionOffset = 0;
            long shadingOffset = 0;
            for (int i = 0; i < filled.size(); i++) {
                MobModel model = filled.get(i);
                MobPose pose = model.pose;
                pose.writePositions(positions.mapped + positionOffset);
                pose.writeShading(shading.mapped + shadingOffset);

                // like in the sections, the shader only sees the second one
                long corners = positions.address + positionOffset;
                structures.describe(geometries.get(i * 2), corners, pose.solidQuads(), KHRAccelerationStructure.VK_GEOMETRY_OPAQUE_BIT_KHR);
                structures.describe(geometries.get(i * 2 + 1), corners + AccelerationStructures.emptyOrAfter(pose.solidQuads(), pose.otherQuads()),
                        pose.otherQuads(), KHRAccelerationStructure.VK_GEOMETRY_NO_DUPLICATE_ANY_HIT_INVOCATION_BIT_KHR);
                ranges.get(i * 2).primitiveCount(pose.solidQuads() * TRIANGLES_PER_QUAD);
                ranges.get(i * 2 + 1).primitiveCount(pose.otherQuads() * TRIANGLES_PER_QUAD);
                rangePointers.put(i, ranges.address(i * 2));

                var info = infos.get(i).sType$Default()
                        .type(KHRAccelerationStructure.VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR)
                        .flags(BOTTOM_FLAGS)
                        .mode(KHRAccelerationStructure.VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
                        .geometryCount(2)
                        .pGeometries(geometries.slice(i * 2, 2));
                try (MemoryStack inner = stack.push()) {
                    KHRAccelerationStructure.vkGetAccelerationStructureBuildSizesKHR(device.vkDevice(),
                            KHRAccelerationStructure.VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info,
                            inner.ints(pose.solidQuads() * TRIANGLES_PER_QUAD, pose.otherQuads() * TRIANGLES_PER_QUAD), sizes);
                }
                scratchOffsets[i] = scratchSize;
                scratchSize += align(sizes.buildScratchSize(), structures.scratchAlignment());

                info.dstAccelerationStructure(withRoom(model, sizes.accelerationStructureSize(), pose.otherQuads()).handle);
                long shadingSize = (long) pose.otherQuads() * MobPose.SHADING_BYTES_PER_QUAD;
                if (shadingSize > 0) {
                    try (MemoryStack inner = stack.push()) {
                        VK10.vkCmdCopyBuffer(commands, shading.handle, model.structure.shading.handle,
                                VkBufferCopy.calloc(1, inner).srcOffset(shadingOffset).size(shadingSize));
                    }
                }
                positionOffset += (long) pose.quads() * SectionMesh.POSITION_BYTES_PER_QUAD;
                shadingOffset += shadingSize;
            }

            long scratchAddress = scratch.address(scratchSize);
            for (int i = 0; i < filled.size(); i++) {
                infos.get(i).scratchData().deviceAddress(scratchAddress + scratchOffsets[i]);
            }
            barrier(commands, stack, STAGE_FRAGMENT | STAGE_BUILD, READ_STRUCTURE | WRITE_STRUCTURE, STAGE_BUILD, READ_STRUCTURE | WRITE_STRUCTURE);
            KHRAccelerationStructure.vkCmdBuildAccelerationStructuresKHR(commands, infos, rangePointers);
            barrier(commands, stack, STAGE_BUILD | STAGE_COPY, WRITE_STRUCTURE | VK10.VK_ACCESS_TRANSFER_WRITE_BIT,
                    STAGE_BUILD | STAGE_FRAGMENT, READ_STRUCTURE | VK10.VK_ACCESS_SHADER_READ_BIT);
        } finally {
            infos.free();
            geometries.free();
            ranges.free();
            sizes.free();
            MemoryUtil.memFree(rangePointers);
        }
        positions.release();
        shading.release();
    }

    /** Keeps what the model has as long as the new pose fits, with some room for armour and the like. */
    private AccelerationStructures.Structure withRoom(MobModel model, long size, int shadedQuads) {
        if (model.structure == null) {
            model.structure = new Model();
        }
        Model kept = model.structure;
        if (kept.structure == null || kept.structure.buffer.size < size) {
            if (kept.structure != null) {
                kept.structure.release();
            }
            kept.structure = structures.new Structure(KHRAccelerationStructure.VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR, size + size / 4);
        }
        long shadingSize = (long) shadedQuads * MobPose.SHADING_BYTES_PER_QUAD;
        if (shadingSize > 0 && (kept.shading == null || kept.shading.size < shadingSize)) {
            if (kept.shading != null) {
                kept.shading.release();
            }
            kept.shading = memory.deviceLocal(shadingSize + shadingSize / 4, DeviceMemory.STORAGE | VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        }
        return kept.structure;
    }

    /** Null while there is nothing of it that a ray could meet. */
    static @Nullable Placement place(MobModel model, double originX, double originY, double originZ, int mask) {
        Model kept = model.structure;
        if (!model.isBuilt || model.built.quads() == 0 || kept == null || kept.structure == null) {
            return null;
        }
        return new Placement(kept.structure.address, kept.shading == null ? 0L : kept.shading.address,
                (float) (model.position.x - originX), (float) (model.position.y - originY), (float) (model.position.z - originZ), mask);
    }

    boolean needsScene(List<Placement> placements, boolean isRebuilt) {
        return !placements.isEmpty() && (isRebuilt || !placements.equals(this.placements));
    }

    /** Builds the scene again with these in it. */
    void buildScene(VkCommandBuffer commands, List<Placement> placements) {
        this.placements = placements;
        int count = placements.size();
        if (table != null) {
            table.release();
        }
        table = memory.upload((long) count * TABLE_ENTRY_BYTES, DeviceMemory.STORAGE);
        DeviceMemory.Buffer instances = memory.upload((long) count * AccelerationStructures.INSTANCE_BYTES, DeviceMemory.BUILD_INPUT);
        for (int index = 0; index < count; index++) {
            Placement placement = placements.get(index);
            AccelerationStructures.writeInstance(instances.mapped + (long) index * AccelerationStructures.INSTANCE_BYTES, index,
                    placement.structure, placement.x, placement.y, placement.z, placement.mask);
            MemoryUtil.memPutLong(table.mapped + (long) index * TABLE_ENTRY_BYTES, placement.shading);
        }
        scene.build(commands, instances.address, count, KHRAccelerationStructure.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR, scratch);
        instances.release();
    }

    long sceneAddress() {
        return scene.address();
    }

    long tableAddress() {
        return table == null ? 0L : table.address;
    }

    /** Without those of the models. */
    long bytes() {
        return scene.bytes() + (table == null ? 0 : table.size) + scratch.bytes();
    }

    void close() {
        scene.release();
        scratch.release();
        if (table != null) {
            table.release();
            table = null;
        }
    }
}
