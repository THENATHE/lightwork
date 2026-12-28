package com.thenathe.headroom.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRFragmentShadingRate;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDeviceFragmentShadingRateFeaturesKHR;
import org.lwjgl.vulkan.VkPipelineFragmentShadingRateStateCreateInfoKHR;

/**
 * Pipelines whose shader runs once for two by two pixels, on graphics cards that can do that. What they cover and the depth
 * test stay as fine as before: only the colour is the same for all pixels of a square that the triangle covers.
 */
public final class CoarseShading {
    private static final StartGuard GUARD = new StartGuard("coarse shading", FabricLoader.getInstance().getConfigDir().resolve("lightwork-coarse-shading-start.json"));
    /** For tests: {@code headroom.coarse.disable} and {@code headroom.coarse.simulateMissing}, see {@link OptionalFeatures}. */
    private static final OptionalFeatures FEATURES = new OptionalFeatures("coarse shading", "headroom.coarse", CoarseShading::createFeatureSet, () -> true, GUARD);
    private static final Set<String> COARSE = ConcurrentHashMap.newKeySet();

    private CoarseShading() {
    }

    private static FeatureSet createFeatureSet() {
        VulkanPNextStruct shadingRate = new VulkanPNextStruct(VkPhysicalDeviceFragmentShadingRateFeaturesKHR.class);
        return new FeatureSet("Headroom coarse shading", Set.of(KHRFragmentShadingRate.VK_KHR_FRAGMENT_SHADING_RATE_EXTENSION_NAME),
                Set.of(new VulkanFeature(shadingRate, "pipelineFragmentShadingRate")));
    }

    /** Before the game makes its graphics device. */
    public static void register() {
        FEATURES.register();
    }

    /** Needs the graphics device, so only from the render thread once the game has started. */
    public static boolean isAvailable() {
        return FEATURES.isAvailable();
    }

    public static @Nullable String unavailableReason() {
        return FEATURES.unavailableReason();
    }

    /** Before the pipeline of this name is made. */
    public static void use(String pipeline) {
        COARSE.add(pipeline);
    }

    /** Right before the driver makes a pipeline. Every card with the feature can do two by two pixels. */
    public static void apply(VulkanDevice device, String pipeline, VkGraphicsPipelineCreateInfo.Buffer info, MemoryStack stack) {
        if (!COARSE.contains(pipeline) || !FEATURES.areOn(device)) {
            return;
        }
        var rate = VkPipelineFragmentShadingRateStateCreateInfoKHR.calloc(stack).sType$Default()
                .combinerOps(0, KHRFragmentShadingRate.VK_FRAGMENT_SHADING_RATE_COMBINER_OP_KEEP_KHR)
                .combinerOps(1, KHRFragmentShadingRate.VK_FRAGMENT_SHADING_RATE_COMBINER_OP_KEEP_KHR);
        rate.fragmentSize().set(2, 2);
        info.pNext(rate);
    }
}
