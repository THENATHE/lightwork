package com.thenathe.lightwork.gui.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;

/** Shared rules for highlight and trimming text: Panelwork's, under the name the screens were written with. */
public final class Ink {
    private Ink() {
    }

    /**
     * A widget lights up when hovered, or when focused from the keyboard. A mouse click also
     * focuses a widget, but that alone shouldn't leave it lit.
     */
    public static boolean hot(AbstractWidget widget) {
        return com.thenathe.panelwork.draw.Ink.hot(widget);
    }

    /** Shortens text to fit a width, ending with an ellipsis when anything was cut. */
    public static String trim(Font font, String text, int width) {
        return com.thenathe.panelwork.draw.Ink.trim(font, text, width);
    }
}
