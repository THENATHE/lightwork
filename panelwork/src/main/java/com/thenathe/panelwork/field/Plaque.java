package com.thenathe.panelwork.field;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Palette;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A sign's face: a slip of paper with a place's icon, its name in ink, and a few smaller lines under it. It heads
 * a sign's dialog, and stands under the crosshair when a sign is looked at.
 */
public final class Plaque {
    public static final int HEAD_H = 26;
    private static final int PAD = 6;
    private static final int LINE = 10;

    private Plaque() {
    }

    /** The plaque's height for these lines under its name, at this width. */
    public static int height(Font font, int w, List<Component> lines) {
        int wrapped = 0;
        for (Component line : lines) {
            wrapped += font.split(line, w - 2 * PAD).size();
        }
        return HEAD_H + (wrapped == 0 ? 0 : wrapped * LINE + 4);
    }

    /** The width a plaque needs to show this name whole. */
    public static int widthFor(Font font, Component name) {
        return PAD + PlaceIcon.SIZE + 5 + font.width(name) + PAD;
    }

    /**
     * @param icon  the place's icon; null for a plaque with only words
     * @param lines smaller lines under the name, such as who may travel here
     */
    public static void draw(GuiGraphicsExtractor graphics, Font font, Palette palette, int x, int y, int w, PlaceIcon icon, Component name, List<Component> lines) {
        Surfaces.paper(graphics, palette, x, y, w, height(font, w, lines));
        int textX = x + PAD;
        if (icon != null) {
            icon.draw(graphics, textX, y + 5);
            textX += PlaceIcon.SIZE + 5;
        }
        graphics.text(font, Ink.trim(font, name.getString(), x + w - PAD - textX), textX, y + 9, palette.ink, false);
        int lineY = y + HEAD_H;
        for (Component line : lines) {
            for (FormattedCharSequence wrapped : font.split(line, w - 2 * PAD)) {
                graphics.text(font, wrapped, x + PAD, lineY, palette.inkDim, false);
                lineY += LINE;
            }
        }
    }
}
