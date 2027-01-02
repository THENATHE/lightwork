package com.thenathe.lightwork.engine.culling;

import com.thenathe.lightwork.api.VulkanOnly;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** Connects the two rows with the running game. */
public final class CullingClient {
    private static final String FAST_LEAVES = "Fast leaves already do this";
    private static boolean areLeavesFast;

    private CullingClient() {
    }

    public static void start() {
        DensityCulling.start();
        CullingRows.LEAVES.onActiveChange(CullingClient::updateLeafMode);
        CullingRows.LEAVES.setting().onChange(CullingClient::updateLeafMode);
        updateLeafMode();
        ClientLifecycleEvents.CLIENT_STARTED.register(CullingClient::checkGame);
        ClientTickEvents.END_CLIENT_TICK.register(CullingClient::checkLeavesOption);
    }

    /** What is only known once every mod has started and the graphics device is there. */
    private static void checkGame(Minecraft client) {
        if (VulkanOnly.switchedOff()) {
            CullingRows.LEAVES.setUnavailable("needs Vulkan");
            CullingRows.DENSITY.setUnavailable("needs Vulkan");
        } else if (CullingRows.LEAVES.isActive() && !FaceCulling.isHooked()) {
            CullingRows.LEAVES.fail("Sodium's faces can't be reached");
        }
    }

    /** With Fast leaves the game draws every leaf without holes and leaves out all faces between them. */
    private static void checkLeavesOption(Minecraft client) {
        boolean isFast = !client.options.cutoutLeaves().get();
        if (isFast != areLeavesFast && !VulkanOnly.switchedOff()) {
            areLeavesFast = isFast;
            CullingRows.LEAVES.setUnavailable(isFast ? FAST_LEAVES : null);
        }
    }

    private static void updateLeafMode() {
        if (LeafCulling.setMode(CullingRows.leafMode())) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> {
                if (client.level != null) {
                    client.levelExtractor.allChanged();
                }
            });
        }
    }
}
