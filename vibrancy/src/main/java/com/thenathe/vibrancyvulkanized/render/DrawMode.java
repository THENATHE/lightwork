package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;

/** The ways to submit many terrain draws at once. */
public enum DrawMode {
    /** Needs an extension of Vulkan that not every driver has. */
    INTERLEAVED,
    /** The game doesn't start on a device without it. */
    INDIRECT;

    private static DrawMode current = RenderSystem.getDevice().getDeviceInfo().features().multiDrawDirectInterleaved() ? INTERLEAVED : INDIRECT;

    public static DrawMode getCurrent() {
        return current;
    }

    /** Can be set to the other mode to try it out, lists that already exist keep theirs. */
    public static void setCurrent(DrawMode mode) {
        current = mode;
    }
}
