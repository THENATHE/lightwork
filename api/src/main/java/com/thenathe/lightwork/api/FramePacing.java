package com.thenathe.lightwork.api;

/**
 * Whether work on the render thread that can wait keeps to a share of each frame. The switch is one of the engine module's rows, and
 * the work is that of modules which don't know the engine module.
 */
public final class FramePacing {
    private static volatile boolean isOn;

    private FramePacing() {
    }

    public static boolean isOn() {
        return isOn;
    }

    public static void setOn(boolean on) {
        isOn = on;
    }
}
