package com.thenathe.headroom.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.EXTMeshShader;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkMemoryBarrier2;

/** Memory barriers for commands recorded beside the game's own, and the stages they are used between. */
public final class Barriers {
    public static final long STAGE_COPY = VK10.VK_PIPELINE_STAGE_TRANSFER_BIT;
    public static final long STAGE_VERTEX = VK10.VK_PIPELINE_STAGE_VERTEX_SHADER_BIT;
    public static final long STAGE_FRAGMENT = VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
    public static final long STAGE_COMPUTE = VK10.VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
    /** Only on a device with mesh shaders. */
    public static final long STAGE_TASK = EXTMeshShader.VK_PIPELINE_STAGE_TASK_SHADER_BIT_EXT;

    private Barriers() {
    }

    public static void barrier(VkCommandBuffer commands, MemoryStack stack, long fromStage, long fromAccess, long toStage, long toAccess) {
        var barrier = VkMemoryBarrier2.calloc(1, stack).sType$Default()
                .srcStageMask(fromStage).srcAccessMask(fromAccess).dstStageMask(toStage).dstAccessMask(toAccess);
        KHRSynchronization2.vkCmdPipelineBarrier2KHR(commands, VkDependencyInfo.calloc(stack).sType$Default().pMemoryBarriers(barrier));
    }
}
