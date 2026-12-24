package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.vulkan.DeviceMemory;
import com.thenathe.headroom.vulkan.ShaderCompiler;
import java.nio.LongBuffer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.EXTMeshShader;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;

/**
 * Makes the pipelines with a mesh stage made of the game's vertex shader ({@link MeshShaderSource}). All the rest is as in the
 * game's pipeline, down to its fragment shader. There is no task stage, as having one at all costs more than Sodium's way of
 * drawing does (docs/TIMINGS.md).
 *
 * <p>Set 0 and the push constants are the ones of the game's pipeline, so what the game bound for it stays bound. Set 1 has
 * Sodium's vertices, set 2 the list of what to draw of a region. What all pipelines share is made with the first and lives as long as
 * the device. Any thread can make one, as the game does.
 */
public final class MeshPipelines {
    public static final int MESH_STAGE = EXTMeshShader.VK_SHADER_STAGE_MESH_BIT_EXT;

    // as in buffers.glsl
    static final int VERTICES_SET = 1;
    static final int GROUPS_SET = 2;

    /** What the game gives for its own. The range has to be the same one for the values to stay. */
    private static final int GAME_PUSH_CONSTANT_STAGES = Integer.MAX_VALUE;

    private static @Nullable MeshPipelines shared;

    private final VulkanDevice device;
    private final long verticesLayout;
    private final long groupsLayout;

    private MeshPipelines(VulkanDevice device) {
        this.device = device;
        verticesLayout = createSetLayout(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER);
        groupsLayout = createSetLayout(VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER_DYNAMIC);
    }

    static synchronized MeshPipelines of(VulkanDevice device) {
        if (shared == null) {
            shared = new MeshPipelines(device);
        }
        return shared;
    }

    /** As the device is closed. */
    static synchronized void release() {
        if (shared != null) {
            MeshPipelines released = shared;
            shared = null;
            released.device.createCommandEncoder().queueForDestroy(() -> {
                VK10.vkDestroyDescriptorSetLayout(released.device.vkDevice(), released.verticesLayout, null);
                VK10.vkDestroyDescriptorSetLayout(released.device.vkDevice(), released.groupsLayout, null);
            });
        }
    }

    static String meshSource(TerrainPipeline terrain) throws MeshShaderSource.Unsupported {
        return MeshShaderSource.generate(terrain.vertexShader(), terrain.info().attribBindings(), terrain.info().uniforms(),
                ShaderCompiler.read("meshterrain/buffers.glsl"), ShaderCompiler.read("meshterrain/terrain.mesh"));
    }

    /** With one binding. */
    private long createSetLayout(int type) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(1, stack)
                    .descriptorType(type).descriptorCount(1).stageFlags(MESH_STAGE);
            LongBuffer handle = stack.callocLong(1);
            DeviceMemory.check(VK10.vkCreateDescriptorSetLayout(device.vkDevice(),
                    VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings), null, handle), "make a descriptor layout of mesh terrain");
            return handle.get(0);
        }
    }

    long verticesLayout() {
        return verticesLayout;
    }

    long groupsLayout() {
        return groupsLayout;
    }

    /** {@code setLayout} and {@code fragmentModule} are those of the game's pipeline. */
    MeshPipeline create(TerrainPipeline terrain, long setLayout, long fragmentModule) throws MeshShaderSource.Unsupported {
        if ("pipeline".equals(System.getProperty(MeshTerrainRenderer.FAIL_PROPERTY))) {
            throw new IllegalStateException("a test asked for this");
        }
        CreateInfo info = terrain.info();
        long meshShader = ShaderCompiler.createModule(device, info.name() + " (mesh)", Shaderc.shaderc_mesh_shader, meshSource(terrain), false);
        long layout = VK10.VK_NULL_HANDLE;
        long pipeline = VK10.VK_NULL_HANDLE;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            layout = createLayout(stack, info, setLayout);
            pipeline = createPipeline(stack, terrain, layout, meshShader, fragmentModule);
            long made = pipeline;
            device.instance().debug().setObjectName(device.vkDevice(), VK10.VK_OBJECT_TYPE_PIPELINE, made, () -> "Mesh terrain for " + info.name());
            return new MeshPipeline(pipeline, layout);
        } finally {
            VK10.vkDestroyShaderModule(device.vkDevice(), meshShader, null);
            if (pipeline == VK10.VK_NULL_HANDLE) {
                VK10.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
            }
        }
    }

    private long createLayout(MemoryStack stack, CreateInfo info, long setLayout) {
        VkPipelineLayoutCreateInfo layout = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                .pSetLayouts(stack.longs(setLayout, verticesLayout, groupsLayout));
        if (info.pushConstantsSize() != 0) {
            layout.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(GAME_PUSH_CONSTANT_STAGES).size(info.pushConstantsSize()));
        }
        LongBuffer handle = stack.callocLong(1);
        DeviceMemory.check(VK10.vkCreatePipelineLayout(device.vkDevice(), layout, null, handle), "make the pipeline layout");
        return handle.get(0);
    }

    private long createPipeline(MemoryStack stack, TerrainPipeline terrain, long layout, long meshShader, long fragmentModule) {
        CreateInfo info = terrain.info();
        VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
        stages.get(0).sType$Default().stage(MESH_STAGE).module(meshShader).pName(stack.UTF8("main"));
        stages.get(1).sType$Default().stage(VK10.VK_SHADER_STAGE_FRAGMENT_BIT).module(fragmentModule).pName(stack.UTF8(terrain.fragmentEntryPoint()));

        DepthStencilState depth = info.depthStencilState();
        VkGraphicsPipelineCreateInfo.Buffer pipeline = VkGraphicsPipelineCreateInfo.calloc(1, stack).sType$Default()
                .pStages(stages)
                .pViewportState(VkPipelineViewportStateCreateInfo.calloc(stack).sType$Default().viewportCount(1).scissorCount(1))
                .pRasterizationState(VkPipelineRasterizationStateCreateInfo.calloc(stack).sType$Default()
                        .polygonMode(VulkanConst.toVk(info.polygonMode()))
                        .cullMode(info.cull() ? VK10.VK_CULL_MODE_BACK_BIT : VK10.VK_CULL_MODE_NONE)
                        .frontFace(VK10.VK_FRONT_FACE_CLOCKWISE)
                        .depthBiasEnable(depth.depthBiasConstant() != 0 || depth.depthBiasScaleFactor() != 0)
                        .depthBiasConstantFactor(depth.depthBiasConstant())
                        .depthBiasSlopeFactor(depth.depthBiasScaleFactor())
                        .lineWidth(1))
                .pMultisampleState(VkPipelineMultisampleStateCreateInfo.calloc(stack).sType$Default().rasterizationSamples(VK10.VK_SAMPLE_COUNT_1_BIT))
                .pDepthStencilState(VkPipelineDepthStencilStateCreateInfo.calloc(stack).sType$Default()
                        .depthTestEnable(true).depthWriteEnable(depth.writeDepth()).depthCompareOp(VulkanConst.toVk(depth.depthTest())))
                .pColorBlendState(VkPipelineColorBlendStateCreateInfo.calloc(stack).sType$Default().pAttachments(describeTargets(stack, info)))
                .pDynamicState(VkPipelineDynamicStateCreateInfo.calloc(stack).sType$Default()
                        .pDynamicStates(stack.ints(VK10.VK_DYNAMIC_STATE_VIEWPORT, VK10.VK_DYNAMIC_STATE_SCISSOR)))
                .layout(layout)
                .renderPass(device.renderpassCache().getRenderPass(info.subpass().renderPassLayout()))
                .subpass(info.subpass().index());
        LongBuffer handle = stack.callocLong(1);
        int result = VK10.vkCreateGraphicsPipelines(device.vkDevice(), VK10.VK_NULL_HANDLE, pipeline, null, handle);
        if (result != VK10.VK_SUCCESS) {
            throw new IllegalStateException("Could not make the pipeline: Vulkan error " + result);
        }
        return handle.get(0);
    }

    private static VkPipelineColorBlendAttachmentState.Buffer describeTargets(MemoryStack stack, CreateInfo info) {
        VkPipelineColorBlendAttachmentState.Buffer targets = VkPipelineColorBlendAttachmentState.calloc(info.subpass().colorAttachments().size(), stack);
        for (int i = 0; i < info.colorTargetStates().size(); i++) {
            ColorTargetState state = info.colorTargetStates().get(i);
            if (state == null) {
                continue;
            }
            VkPipelineColorBlendAttachmentState target = targets.get(i);
            target.colorWriteMask(VulkanConst.toVk(state));
            if (state.blendFunction().isPresent()) {
                BlendFunction blend = state.blendFunction().get();
                target.blendEnable(true)
                        .colorBlendOp(VulkanConst.toVk(blend.color().op()))
                        .srcColorBlendFactor(VulkanConst.toVk(blend.color().sourceFactor()))
                        .dstColorBlendFactor(VulkanConst.toVk(blend.color().destFactor()))
                        .alphaBlendOp(VulkanConst.toVk(blend.alpha().op()))
                        .srcAlphaBlendFactor(VulkanConst.toVk(blend.alpha().sourceFactor()))
                        .dstAlphaBlendFactor(VulkanConst.toVk(blend.alpha().destFactor()));
            }
        }
        return targets;
    }

    /** When no frame that is still being drawn can use it. */
    public static void destroy(VulkanDevice device, MeshPipeline pipeline) {
        VK10.vkDestroyPipeline(device.vkDevice(), pipeline.handle(), null);
        VK10.vkDestroyPipelineLayout(device.vkDevice(), pipeline.layout(), null);
    }
}
