package com.thenathe.lightwork.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The shapes Lightwork's screens are drawn from. Boxes have their corner pixels cut, which
 * gives a soft, rounded look at every GUI scale without any textures.
 *
 * <p>They are Panelwork's shapes in its panel flavour, under the names the screens were written with.
 */
public final class Surfaces {
    private Surfaces() {
    }

    /** A filled box with its four corner pixels left out. */
    public static void rounded(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        com.thenathe.panelwork.draw.Surfaces.rounded(graphics, x, y, w, h, colour);
    }

    /** A rounded box with a one-pixel edge in another colour. */
    public static void framed(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int fill, int edge) {
        com.thenathe.panelwork.draw.Surfaces.framed(graphics, x, y, w, h, fill, edge);
    }

    /** The big panels: an edge, the fill, and a soft shadow to the right and below. */
    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        com.thenathe.panelwork.draw.Surfaces.panel(graphics, x, y, w, h);
    }

    public static void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        com.thenathe.panelwork.draw.Surfaces.card(graphics, x, y, w, h);
    }

    /** A sunken field: sliders, the search box. */
    public static void well(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int edge) {
        com.thenathe.panelwork.draw.Surfaces.well(graphics, x, y, w, h, edge);
    }

    /** A button face: a darker edge around it and a lighter line along its top. */
    public static void plate(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int face) {
        com.thenathe.panelwork.draw.Surfaces.plate(graphics, x, y, w, h, face);
    }

    /** A small label chip, such as a cost badge: text on a tinted pill with a coloured edge. */
    public static void chip(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        com.thenathe.panelwork.draw.Surfaces.chip(graphics, x, y, w, h, colour);
    }

    public static void outline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        com.thenathe.panelwork.draw.Surfaces.outline(graphics, x, y, w, h, colour);
    }
}
