package com.thenathe.panelwork.field;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Palette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * What marks a place on a map: a place icon, or a pin in any colour for a mark the player set, and under it the
 * place's name on a slip of paper. All of them are drawn around the point they mark, so a caller only works out
 * where that point is.
 */
public final class Marker {
    /** How near the pointer has to be to a marker's point to count as over it, in pixels. */
    public static final int REACH = 7;
    private static final int LABEL_GAP = 2;

    private Marker() {
    }

    /** A place icon centred on a point. {@code chosen} puts a yellow ring around it. */
    public static void icon(GuiGraphicsExtractor graphics, Palette palette, PlaceIcon icon, int x, int y, int size, boolean chosen) {
        icon.draw(graphics, x - size / 2, y - size / 2, size);
        if (chosen) {
            graphics.outline(x - size / 2 - 1, y - size / 2 - 1, size + 2, size + 2, palette.paperChosen);
        }
    }

    /** A place icon that can't be reached or used just now: faded. */
    public static void fadedIcon(GuiGraphicsExtractor graphics, PlaceIcon icon, int x, int y, int size) {
        icon.draw(graphics, x - size / 2, y - size / 2, size, 0x80FFFFFF);
    }

    /** A pin with its tip on a point: a round head in this colour with a dark edge, on a short needle. */
    public static void pin(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int colour, boolean chosen) {
        int left = x - Glyphs.PIN.width() / 2;
        int top = y - Glyphs.PIN.height() + 1;
        int edge = chosen ? palette.paperChosen : Colours.shade(colour, -0.6F);
        // The edge is the same picture one pixel to each side, under the head.
        Glyphs.PIN.draw(graphics, left - 1, top, edge);
        Glyphs.PIN.draw(graphics, left + 1, top, edge);
        Glyphs.PIN.draw(graphics, left, top - 1, edge);
        Glyphs.PIN.draw(graphics, left, top, Colours.withAlpha(colour, 0xFF));
        graphics.fill(x, y - 1, x + 1, y + 1, palette.ink);
    }

    /** A small square dot, for things too many or too minor for a pin. */
    public static void dot(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int colour) {
        graphics.fill(x - 2, y - 2, x + 2, y + 2, palette.ink);
        graphics.fill(x - 1, y - 1, x + 1, y + 1, Colours.withAlpha(colour, 0xFF));
    }

    /**
     * A name in ink on a slip of paper, centred under a point. The chosen place's slip is yellow and opaque; the
     * others let the map show through.
     *
     * @param below how far under the point the slip starts: half the marker's height
     */
    public static void label(GuiGraphicsExtractor graphics, Font font, Palette palette, Component name, int x, int y, int below, boolean chosen) {
        int w = font.width(name) + 4;
        int left = x - w / 2;
        int top = y + below + LABEL_GAP;
        graphics.fill(left, top, left + w, top + 10, chosen ? palette.paperChosen : palette.paperLabel);
        graphics.text(font, name, left + 2, top + 1, palette.ink, false);
    }

    public static boolean isOver(double mouseX, double mouseY, int x, int y) {
        return Math.abs(mouseX - x) <= REACH && Math.abs(mouseY - y) <= REACH;
    }
}
