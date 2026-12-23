package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.vulkan.OptionalFeatures;
import com.thenathe.litelights.api.MovingTextures;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.vulkan.VkPhysicalDeviceMeshShaderFeaturesEXT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether the running game can draw terrain with mesh shaders. This is loaded without Sodium too, so it names none of its
 * classes. {@link MeshTerrain} does, and is only used once the row was on, which needs Sodium.
 */
public final class MeshTerrainSupport {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final Optimization ROW = MeshTerrainRows.MESH_TERRAIN;

    /** For tests: {@code headroom.mesh.disable} and {@code headroom.mesh.simulateMissing}, see {@link OptionalFeatures}. */
    static final OptionalFeatures FEATURES = new OptionalFeatures("mesh terrain", "headroom.mesh", MeshTerrainSupport::createFeatureSet, ROW::isActive);

    private MeshTerrainSupport() {
    }

    private static FeatureSet createFeatureSet() {
        VulkanPNextStruct meshShader = new VulkanPNextStruct(VkPhysicalDeviceMeshShaderFeaturesEXT.class);
        return new FeatureSet("Headroom mesh shaders", Set.of("VK_EXT_mesh_shader"), Set.of(
                new VulkanFeature(meshShader, "taskShader"),
                new VulkanFeature(meshShader, "meshShader"),
                // which DeviceMemory needs for every buffer
                new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "bufferDeviceAddress")));
    }

    /** Before the game makes its graphics device. */
    public static void register() {
        FEATURES.register();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> check());
        // it can change on any thread, and in the middle of a frame when an error turns it off
        ROW.onActiveChange(() -> Minecraft.getInstance().execute(MeshTerrainSupport::follow));
        MovingTextures.onChange(() -> {
            if (ROW.isActive()) {
                MeshTerrain.followTextures();
            }
        });
    }

    private static void check() {
        if (!ROW.isActive()) {
            return;
        }
        String reason = FEATURES.isAvailable() ? SodiumFormat.findChange() : FEATURES.unavailableReason();
        if (reason == null) {
            LOGGER.info("Mesh terrain runs on {}", FEATURES.describeDevice());
        } else {
            LOGGER.warn("Mesh terrain is not available, Sodium draws all terrain: {}", reason);
            ROW.setUnavailable(reason);
        }
    }

    private static void follow() {
        if (!ROW.isActive()) {
            MeshTerrain.release();
        } else if (Minecraft.getInstance().level != null) {
            // sections that were built while it was off have no meshlets
            Minecraft.getInstance().levelExtractor.allChanged();
        }
    }
}
