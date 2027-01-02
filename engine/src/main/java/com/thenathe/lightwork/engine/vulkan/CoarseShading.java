package com.thenathe.lightwork.engine.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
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
 *
 * <p>There are two kinds. One does so everywhere ({@link #use}). In the other the vertex shader says for each face whether
 * it does ({@link #useByFace}), which is a feature of its own.
 */
public final class CoarseShading {
    private static final StartGuard GUARD = new StartGuard("coarse shading", FabricLoader.getInstance().getConfigDir().resolve("lightwork-coarse-shading-start.json"));
    /** For tests: {@code lightwork.engine.coarse.disable} and {@code lightwork.engine.coarse.simulateMissing}, see {@link OptionalFeatures}. */
    private static final OptionalFeatures FEATURES = new OptionalFeatures("coarse shading", "lightwork.engine.coarse", CoarseShading::createFeatureSet, () -> true, GUARD);
    private static final StartGuard BY_FACE_GUARD = new StartGuard("coarse shading by the face", FabricLoader.getInstance().getConfigDir().resolve("lightwork-coarse-faces-start.json"));
    /** For tests: {@code lightwork.engine.coarseFaces.disable} and {@code lightwork.engine.coarseFaces.simulateMissing}. */
    private static final OptionalFeatures BY_FACE_FEATURES = new OptionalFeatures("coarse shading by the face", "lightwork.engine.coarseFaces", CoarseShading::createByFaceSet, () -> true, BY_FACE_GUARD);
    private static final Set<String> COARSE = ConcurrentHashMap.newKeySet();
    private static final Set<String> BY_FACE = ConcurrentHashMap.newKeySet();

    private CoarseShading() {
    }

    private static FeatureSet createFeatureSet() {
        return featureSet("Lightwork engine coarse shading", "pipelineFragmentShadingRate");
    }

    private static FeatureSet createByFaceSet() {
        return featureSet("Lightwork engine coarse shading by the face", "pipelineFragmentShadingRate", "primitiveFragmentShadingRate");
    }

    private static FeatureSet featureSet(String name, String... features) {
        VulkanPNextStruct shadingRate = new VulkanPNextStruct(VkPhysicalDeviceFragmentShadingRateFeaturesKHR.class);
        return new FeatureSet(name, Set.of(KHRFragmentShadingRate.VK_KHR_FRAGMENT_SHADING_RATE_EXTENSION_NAME),
                Arrays.stream(features).map(feature -> new VulkanFeature(shadingRate, feature)).collect(Collectors.toUnmodifiableSet()));
    }

    /** Before the game makes its graphics device. */
    public static void register() {
        FEATURES.register();
        BY_FACE_FEATURES.register();
    }

    /** Needs the graphics device, so only from the render thread once the game has started. */
    public static boolean isAvailable() {
        return FEATURES.isAvailable();
    }

    public static @Nullable String unavailableReason() {
        return FEATURES.unavailableReason();
    }

    /** Whether vertex shaders can say it for each face, as {@link #isAvailable}. */
    public static boolean isAvailableByFace() {
        return BY_FACE_FEATURES.isAvailable();
    }

    public static @Nullable String byFaceUnavailableReason() {
        return BY_FACE_FEATURES.unavailableReason();
    }

    /** Before the pipeline of this name is made. */
    public static void use(String pipeline) {
        COARSE.add(pipeline);
    }

    /**
     * Before the pipeline of this name is made, or any that is made from it and has this name with a slash and more behind it.
     * Their vertex shader writes {@code gl_PrimitiveShadingRateEXT}.
     */
    public static void useByFace(String pipeline) {
        BY_FACE.add(pipeline);
    }

    static boolean isByFace(String pipeline) {
        return BY_FACE.stream().anyMatch(name -> pipeline.equals(name) || pipeline.startsWith(name + "/"));
    }

    /** Right before the driver makes a pipeline. Every card with the feature can do two by two pixels. */
    public static void apply(VulkanDevice device, String pipeline, VkGraphicsPipelineCreateInfo.Buffer info, MemoryStack stack) {
        if (COARSE.contains(pipeline) && FEATURES.areOn(device)) {
            setRate(info, stack, 2, KHRFragmentShadingRate.VK_FRAGMENT_SHADING_RATE_COMBINER_OP_KEEP_KHR);
        } else if (isByFace(pipeline) && BY_FACE_FEATURES.areOn(device)) {
            setRate(info, stack, 1, KHRFragmentShadingRate.VK_FRAGMENT_SHADING_RATE_COMBINER_OP_REPLACE_KHR);
        }
    }

    /** {@code ofFace} is what becomes of the pipeline's own rate when the vertex shader has one for the face. */
    private static void setRate(VkGraphicsPipelineCreateInfo.Buffer info, MemoryStack stack, int pixels, int ofFace) {
        var rate = VkPipelineFragmentShadingRateStateCreateInfoKHR.calloc(stack).sType$Default()
                .combinerOps(0, ofFace)
                .combinerOps(1, KHRFragmentShadingRate.VK_FRAGMENT_SHADING_RATE_COMBINER_OP_KEEP_KHR);
        rate.fragmentSize().set(pixels, pixels);
        info.pNext(rate);
    }
}
