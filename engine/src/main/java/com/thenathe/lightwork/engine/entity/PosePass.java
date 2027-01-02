package com.thenathe.lightwork.engine.entity;

import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.engine.vulkan.ShaderCompiler;
import com.thenathe.lightwork.engine.vulkan.SlowBuilds;
import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;

/** Runs the shader that works out the vertices of {@link PosedModels} and copies them into the game's vertex buffer. */
final class PosePass {
    /** For tests: {@code start} or {@code frame} makes that fail. */
    static final String FAIL_PROPERTY = "lightwork.engine.pose.fail";
    /** The fewest groups in a row that every graphics card can do. */
    private static final int MOST_GROUPS = 65535;
    private static final int PUSH_CONSTANTS_SIZE = 32;
    private static final long SMALLEST = 1 << 18;

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final long layout;
    private final long pipeline;

    private DeviceMemory.@Nullable Buffer corners;
    private @Nullable ModelMeshes cornersOf;
    private int cornersThere;
    private DeviceMemory.@Nullable Buffer vertices;

    PosePass(VulkanDevice device) {
        if ("start".equals(System.getProperty(FAIL_PROPERTY))) {
            throw new IllegalStateException("a test asked for this");
        }
        this.device = device;
        long shader = ShaderCompiler.createModule(device, "pose.comp", Shaderc.shaderc_compute_shader, ShaderCompiler.read("entity/pose.comp"));
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreatePipelineLayout(device.vkDevice(), VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK10.VK_SHADER_STAGE_COMPUTE_BIT).size(PUSH_CONSTANTS_SIZE)),
                    null, handle), "make the pipeline layout for models");
            layout = handle.get(0);
            var info = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout)
                    .stage(VkPipelineShaderStageCreateInfo.calloc(stack).sType$Default()
                            .stage(VK10.VK_SHADER_STAGE_COMPUTE_BIT).module(shader).pName(stack.UTF8("main")));
            int result;
            try (SlowBuilds.Build _ = SlowBuilds.start("lightwork:pose.comp")) {
                result = VK10.vkCreateComputePipelines(device.vkDevice(), VK10.VK_NULL_HANDLE, info, null, handle);
            }
            if (result != VK10.VK_SUCCESS) {
                VK10.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
                throw new IllegalStateException("Could not make the pipeline for models: Vulkan error " + result);
            }
            pipeline = handle.get(0);
        } finally {
            VK10.vkDestroyShaderModule(device.vkDevice(), shader, null);
        }
        memory = new DeviceMemory(device, "models");
    }

    /** Where in the game's buffer a run belongs, which is only known once that was uploaded. */
    interface Placement {
        long byteOffset(PosedModels.Run run);
    }

    /** Outside of render passes. {@code target} is the game's vertex buffer, whose own contents are already on their way. */
    void run(PosedModels models, ModelMeshes meshes, long target, Placement placement) {
        if ("frame".equals(System.getProperty(FAIL_PROPERTY))) {
            throw new IllegalStateException("a test asked for this");
        }
        VulkanCommandEncoder encoder = device.createCommandEncoder();
        VkCommandBuffer commands = encoder.allocateAndBeginTransientCommandBuffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // the game's copy into its buffer, and this pass in the last frame
            VulkanCommandEncoder.memoryBarrier(commands, stack);
            uploadCorners(commands, stack, meshes);

            DeviceMemory.Buffer parts = memory.upload((long) models.parts() * PosedModels.PART_WORDS * Integer.BYTES, DeviceMemory.STORAGE);
            MemoryUtil.memIntBuffer(parts.mapped, models.parts() * PosedModels.PART_WORDS).put(models.words(), 0, models.parts() * PosedModels.PART_WORDS);
            parts.release();
            vertices = atLeast(vertices, (long) models.vertices() * PosedModels.VERTEX_BYTES, VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT);

            VK10.vkCmdBindPipeline(commands, VK10.VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            for (int first = 0; first < models.parts(); first += MOST_GROUPS) {
                ByteBuffer addresses = stack.calloc(PUSH_CONSTANTS_SIZE)
                        .putLong(0, corners.address).putLong(8, parts.address).putLong(16, vertices.address).putInt(24, first);
                VK10.vkCmdPushConstants(commands, layout, VK10.VK_SHADER_STAGE_COMPUTE_BIT, 0, addresses);
                VK10.vkCmdDispatch(commands, Math.min(MOST_GROUPS, models.parts() - first), 1, 1);
            }
            VulkanCommandEncoder.memoryBarrier(commands, stack);
            copy(commands, models.runs(), target, placement);
            VulkanCommandEncoder.memoryBarrier(commands, stack);
        }
        DeviceMemory.check(VK12.vkEndCommandBuffer(commands), "end the commands for models");
        GpuSections.push("models posed on the card");
        encoder.execute(commands);
        GpuSections.pop();
    }

    private void uploadCorners(VkCommandBuffer commands, MemoryStack stack, ModelMeshes meshes) {
        if (cornersOf == meshes && cornersThere == meshes.corners()) {
            return;
        }
        DeviceMemory.Buffer before = corners;
        corners = atLeast(corners, (long) meshes.corners() * ModelMeshes.CORNER_WORDS * Integer.BYTES, VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        // new models only add to the end
        int first = cornersOf == meshes && corners == before ? cornersThere * ModelMeshes.CORNER_WORDS : 0;
        int length = meshes.corners() * ModelMeshes.CORNER_WORDS - first;
        DeviceMemory.Buffer source = memory.upload((long) length * Integer.BYTES, VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT | DeviceMemory.ADDRESSABLE);
        MemoryUtil.memIntBuffer(source.mapped, length).put(meshes.words(), first, length);
        VK10.vkCmdCopyBuffer(commands, source.handle, corners.handle, VkBufferCopy.calloc(1, stack).dstOffset((long) first * Integer.BYTES).size((long) length * Integer.BYTES));
        VulkanCommandEncoder.memoryBarrier(commands, stack);
        source.release();
        cornersOf = meshes;
        cornersThere = meshes.corners();
    }

    private DeviceMemory.Buffer atLeast(DeviceMemory.@Nullable Buffer buffer, long size, int usage) {
        if (buffer != null && buffer.size >= size) {
            return buffer;
        }
        if (buffer != null) {
            buffer.release();
        }
        return memory.deviceLocal(Math.max(SMALLEST, Long.highestOneBit(size) * 2), DeviceMemory.STORAGE | usage);
    }

    private void copy(VkCommandBuffer commands, List<PosedModels.Run> runs, long target, Placement placement) {
        VkBufferCopy.Buffer regions = VkBufferCopy.calloc(runs.size());
        try {
            for (int i = 0; i < runs.size(); i++) {
                PosedModels.Run run = runs.get(i);
                regions.get(i).srcOffset((long) run.first * PosedModels.VERTEX_BYTES).dstOffset(placement.byteOffset(run))
                        .size((long) run.count * PosedModels.VERTEX_BYTES);
            }
            VK10.vkCmdCopyBuffer(commands, vertices.handle, target, regions);
        } finally {
            regions.free();
        }
    }

    /** While the game stops, or once the row is off, with frames that use it still under way. */
    void release() {
        device.createCommandEncoder().queueForDestroy(() -> {
            VK10.vkDestroyPipeline(device.vkDevice(), pipeline, null);
            VK10.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
            memory.close();
        });
    }
}
