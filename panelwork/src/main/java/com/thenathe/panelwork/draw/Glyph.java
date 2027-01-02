package com.thenathe.panelwork.draw;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A small one-colour picture drawn with fills, tinted by whoever draws it. {@link Glyphs} has the kit's own; a mod
 * makes more with {@link PixelGlyph}, or lets an enum of its own implement this.
 */
public interface Glyph {
    int width();

    int height();

    void draw(GuiGraphicsExtractor graphics, int x, int y, int colour);

    default void drawCentred(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        draw(graphics, x + (w - width()) / 2, y + (h - height()) / 2, colour);
    }
}
