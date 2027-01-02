package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The keys of the debug charts, in the game's Controls among its other debug keys. The game has nothing on the arrows, and
 * none of these takes a press away from anything else.
 */
public final class ChartKeys {
    /** Held together with the debug key (F3), like those of the game's charts, whose keys are 1 to 4. */
    public static final KeyMapping TOGGLE_GPU_CHART = debugKey("key.lightwork.gpu_chart", InputConstants.KEY_5, 5);

    static final KeyMapping NEXT = debugKey("key.lightwork.chart_next", InputConstants.KEY_DOWN, 6);
    static final KeyMapping PREVIOUS = debugKey("key.lightwork.chart_previous", InputConstants.KEY_UP, 7);
    static final KeyMapping GO_INTO = debugKey("key.lightwork.chart_into", InputConstants.KEY_RIGHT, 8);
    static final KeyMapping GO_BACK = debugKey("key.lightwork.chart_back", InputConstants.KEY_LEFT, 9);
    static final KeyMapping OTHER_CHART = debugKey("key.lightwork.chart_other", InputConstants.KEY_PAGEDOWN, 10);
    /** On and off again. */
    static final KeyMapping FREE_CURSOR = debugKey("key.lightwork.chart_cursor", InputConstants.KEY_PAGEUP, 11);

    private ChartKeys() {
    }

    private static KeyMapping debugKey(String name, int key, int order) {
        return new KeyMapping(name, InputConstants.Type.KEYBOARD, key, KeyMapping.Category.DEBUG, order);
    }

    static void register() {
        for (KeyMapping key : new KeyMapping[] {TOGGLE_GPU_CHART, NEXT, PREVIOUS, GO_INTO, GO_BACK, OTHER_CHART, FREE_CURSOR}) {
            KeyMappingHelper.registerKeyMapping(key);
        }
    }

    /** For the debug screen's own help, in its words. */
    public static String gpuChartHelp() {
        KeyMapping modifier = Minecraft.getInstance().options.keyDebugModifier;
        String keys = (modifier.isUnbound() ? "" : nameOf(modifier) + "+") + nameOf(TOGGLE_GPU_CHART);
        return "[" + keys + "] GPU breakdown " + (GpuChart.INSTANCE.isShown() ? "visible" : "hidden");
    }

    /** The same while a chart is shown that the arrows steer. */
    public static String steeringHelp(boolean hasSeveral) {
        String help = "Steer: [" + nameOf(PREVIOUS) + "] [" + nameOf(NEXT) + "] pick; [" + nameOf(GO_INTO) + "] in; [" + nameOf(GO_BACK) + "] back";
        return hasSeveral ? help + "; [" + nameOf(OTHER_CHART) + "] other chart" : help;
    }

    /** For the mouse, in play. */
    public static String cursorHelp() {
        return "[" + nameOf(FREE_CURSOR) + "] " + (FreeCursor.isFree() ? "back to the camera; click to go in or back" : "free the mouse cursor");
    }

    private static String nameOf(KeyMapping key) {
        Component name = key.getTranslatedKeyMessage();
        return name.getString();
    }
}
