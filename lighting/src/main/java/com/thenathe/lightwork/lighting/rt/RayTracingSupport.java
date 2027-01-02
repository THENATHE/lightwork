package com.thenathe.lightwork.lighting.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.thenathe.lightwork.engine.mixin.vulkan.FrontendGpuDeviceAccessor;
import com.thenathe.lightwork.engine.vulkan.OptionalFeatures;
import com.thenathe.lightwork.engine.vulkan.StartGuard;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkPhysicalDeviceAccelerationStructureFeaturesKHR;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceRayQueryFeaturesKHR;

/** Whether the running game can trace rays, decided only by what the device offered and the game enabled. */
public final class RayTracingSupport {
    /** Every start asks for the features, so that ray tracing can be turned on at any time. */
    private static final StartGuard GUARD = new StartGuard("ray tracing", FabricLoader.getInstance().getConfigDir().resolve("lightwork-ray-tracing-start.json"));
    /** For tests: {@code lightwork.lighting.rt.disable} and {@code lightwork.lighting.rt.simulateMissing}, see {@link OptionalFeatures}. */
    private static final OptionalFeatures FEATURES = new OptionalFeatures("ray tracing", "lightwork.lighting.rt", RayTracingSupport::createFeatureSet,
            () -> true, GUARD);

    private RayTracingSupport() {
    }

    private static FeatureSet createFeatureSet() {
        VulkanPNextStruct accelerationStructure = new VulkanPNextStruct(VkPhysicalDeviceAccelerationStructureFeaturesKHR.class);
        VulkanPNextStruct rayQuery = new VulkanPNextStruct(VkPhysicalDeviceRayQueryFeaturesKHR.class);
        return new FeatureSet("Lightwork lighting ray query",
                Set.of("VK_KHR_acceleration_structure", "VK_KHR_ray_query", "VK_KHR_deferred_host_operations"), Set.of(
                        new VulkanFeature(accelerationStructure, "accelerationStructure"),
                        new VulkanFeature(rayQuery, "rayQuery"),
                        new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "bufferDeviceAddress")));
    }

    /** Before the game makes its graphics device. */
    static void register() {
        FEATURES.register();
    }

    /** Whether this start left ray tracing out after one that failed, and what the next one does. Null if the device can't do it. */
    static StartGuard.@Nullable State startState() {
        return GUARD.state();
    }

    static void tryNextStart() {
        GUARD.tryAgain();
    }

    /** The answer for the running game. Needs the graphics device, so call it from the render thread once the game has started. */
    public static boolean isAvailable() {
        return FEATURES.isAvailable();
    }

    /** Why {@link #isAvailable()} is false, or null when it is true. */
    public static @Nullable String unavailableReason() {
        return FEATURES.unavailableReason();
    }

    static VulkanDevice device() {
        return FEATURES.device();
    }

    /** How many textures one shader can read on this device, at least 16 by the Vulkan specification. -1 if it can't be asked. */
    public static int maxSamplersPerStage() {
        if (!(RenderSystem.getDevice() instanceof FrontendGpuDevice frontend)
                || !(((FrontendGpuDeviceAccessor) frontend).getBackend() instanceof VulkanDevice vulkan)) {
            return -1;
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            var properties = VkPhysicalDeviceProperties.malloc(stack);
            VK12.vkGetPhysicalDeviceProperties(vulkan.vkDevice().getPhysicalDevice(), properties);
            int samplers = properties.limits().maxPerStageDescriptorSamplers();
            int images = properties.limits().maxPerStageDescriptorSampledImages();
            // both are unsigned
            return Integer.compareUnsigned(samplers, images) < 0 ? samplers : images;
        }
    }

    /** For the log: which device it is and what was turned on for it. */
    static String describeDevice() {
        return FEATURES.describeDevice();
    }
}
