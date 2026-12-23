package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.thenathe.headroom.vulkan.Barriers;
import com.thenathe.headroom.vulkan.DeviceMemory;
import com.thenathe.headroom.vulkan.ShaderCompiler;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

/**
 * How far away the furthest is of what is drawn in each 2 x 2 pixels, each 4 x 4 and so on up to the whole picture, for
 * {@code terrain.task}. All levels lie one behind the other in a buffer. Made for a depth buffer of one size.
 */
final class DepthPyramid {
    /** One level: its size, and the place of its first value in the buffer. */
    record Level(int width, int height, int start) {
        int end() {
            return start + width * height;
        }
    }

    private static final int GROUP_SIZE = 8;
    private static final int STEP_BYTES = 6 * Integer.BYTES;

    private final VulkanDevice device;
    private final int width;
    private final int height;
    private final List<Level> levels;
    private final DeviceMemory.Buffer buffer;
    private long setLayout;
    private long layout;
    private long pipeline;
    private long descriptorPool;
    private long descriptorSet;

    /** {@code depth} has to stay the same view for as long as this is used. */
    DepthPyramid(VulkanDevice device, DeviceMemory memory, GpuTextureView depth) {
        if (!canCompute(device)) {
            throw new IllegalStateException("the graphics card's queue for drawing can't compute");
        }
        this.device = device;
        this.width = depth.getWidth(0);
        this.height = depth.getHeight(0);
        this.levels = levels(width, height);
        this.buffer = memory.deviceLocal((long) levels.getLast().end() * Float.BYTES, DeviceMemory.STORAGE);
        try {
            createPipeline();
            createSet(((VulkanGpuTextureView) depth).vkImageView());
        } catch (RuntimeException problem) {
            release();
            throw problem;
        }
    }

    private static boolean canCompute(VulkanDevice device) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var count = stack.callocInt(1);
            VK10.vkGetPhysicalDeviceQueueFamilyProperties(device.vkDevice().getPhysicalDevice(), count, null);
            var families = VkQueueFamilyProperties.calloc(count.get(0), stack);
            VK10.vkGetPhysicalDeviceQueueFamilyProperties(device.vkDevice().getPhysicalDevice(), count, families);
            return (families.get(device.graphicsQueue().queueFamilyIndex()).queueFlags() & VK10.VK_QUEUE_COMPUTE_BIT) != 0;
        }
    }

    /** Each is half the size of the one before, rounded up, and the last is a single value. */
    static List<Level> levels(int width, int height) {
        List<Level> levels = new ArrayList<>();
        int start = 0;
        do {
            width = (width + 1) / 2;
            height = (height + 1) / 2;
            Level level = new Level(width, height, start);
            levels.add(level);
            start = level.end();
        } while (width > 1 || height > 1);
        return List.copyOf(levels);
    }

    static String source() {
        return "#version 460\n#extension GL_EXT_samplerless_texture_functions : require\n" + ShaderCompiler.read("meshterrain/pyramid.comp");
    }

    private void createPipeline() {
        long shader = ShaderCompiler.createModule(device, "pyramid.comp", Shaderc.shaderc_compute_shader, source());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(2, stack);
            bindings.get(0).binding(0).descriptorType(VK10.VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE).descriptorCount(1).stageFlags(VK10.VK_SHADER_STAGE_COMPUTE_BIT);
            bindings.get(1).binding(1).descriptorType(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1).stageFlags(VK10.VK_SHADER_STAGE_COMPUTE_BIT);
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateDescriptorSetLayout(device.vkDevice(), VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .pBindings(bindings), null, handle), "make the descriptor layout of the depth pyramid");
            setLayout = handle.get(0);
            DeviceMemory.check(VK10.vkCreatePipelineLayout(device.vkDevice(), VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .pSetLayouts(stack.longs(setLayout))
                    .pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK10.VK_SHADER_STAGE_COMPUTE_BIT).size(STEP_BYTES)),
                    null, handle), "make the pipeline layout of the depth pyramid");
            layout = handle.get(0);
            VkComputePipelineCreateInfo.Buffer info = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout)
                    .stage(VkPipelineShaderStageCreateInfo.calloc(stack).sType$Default()
                            .stage(VK10.VK_SHADER_STAGE_COMPUTE_BIT).module(shader).pName(stack.UTF8("main")));
            DeviceMemory.check(VK10.vkCreateComputePipelines(device.vkDevice(), VK10.VK_NULL_HANDLE, info, null, handle), "make the pipeline of the depth pyramid");
            pipeline = handle.get(0);
        } finally {
            VK10.vkDestroyShaderModule(device.vkDevice(), shader, null);
        }
    }

    private void createSet(long depthView) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(2, stack);
            sizes.get(0).type(VK10.VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE).descriptorCount(1);
            sizes.get(1).type(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1);
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateDescriptorPool(device.vkDevice(), VkDescriptorPoolCreateInfo.calloc(stack).sType$Default()
                    .maxSets(1).pPoolSizes(sizes), null, handle), "make the descriptor pool of the depth pyramid");
            descriptorPool = handle.get(0);
            DeviceMemory.check(VK10.vkAllocateDescriptorSets(device.vkDevice(), VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                    .descriptorPool(descriptorPool).pSetLayouts(stack.longs(setLayout)), handle), "allocate the descriptor set of the depth pyramid");
            descriptorSet = handle.get(0);

            VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(2, stack);
            // the game leaves all its pictures in this layout
            writes.get(0).sType$Default().dstSet(descriptorSet).dstBinding(0).descriptorType(VK10.VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE).descriptorCount(1)
                    .pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(depthView).imageLayout(VK10.VK_IMAGE_LAYOUT_GENERAL));
            writes.get(1).sType$Default().dstSet(descriptorSet).dstBinding(1).descriptorType(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
                    .pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(buffer.handle).range(buffer.size));
            VK10.vkUpdateDescriptorSets(device.vkDevice(), writes, null);
        }
    }

    /** From what was drawn into the depth buffer so far. Outside of render passes, after which the game waits for everything itself. */
    void update() {
        var encoder = device.createCommandEncoder();
        var commands = encoder.allocateAndBeginTransientCommandBuffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VK10.vkCmdBindPipeline(commands, VK10.VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            VK10.vkCmdBindDescriptorSets(commands, VK10.VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, stack.longs(descriptorSet), null);
            Level source = new Level(width, height, -1);
            for (Level target : levels) {
                VK10.vkCmdPushConstants(commands, layout, VK10.VK_SHADER_STAGE_COMPUTE_BIT, 0,
                        stack.ints(source.width(), source.height(), target.width(), target.height(), source.start(), target.start()));
                VK10.vkCmdDispatch(commands, (target.width() + GROUP_SIZE - 1) / GROUP_SIZE, (target.height() + GROUP_SIZE - 1) / GROUP_SIZE, 1);
                Barriers.barrier(commands, stack, Barriers.STAGE_COMPUTE, VK10.VK_ACCESS_SHADER_WRITE_BIT,
                        Barriers.STAGE_COMPUTE | Barriers.STAGE_TASK, VK10.VK_ACCESS_SHADER_READ_BIT | VK10.VK_ACCESS_SHADER_WRITE_BIT);
                source = target;
            }
        }
        DeviceMemory.check(VK10.vkEndCommandBuffer(commands), "record the depth pyramid");
        encoder.execute(commands);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    DeviceMemory.Buffer buffer() {
        return buffer;
    }

    /** Once the graphics card is done with it. */
    void release() {
        buffer.release();
        device.createCommandEncoder().queueForDestroy(() -> {
            VK10.vkDestroyDescriptorPool(device.vkDevice(), descriptorPool, null);
            VK10.vkDestroyPipeline(device.vkDevice(), pipeline, null);
            VK10.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
            VK10.vkDestroyDescriptorSetLayout(device.vkDevice(), setLayout, null);
        });
    }
}
