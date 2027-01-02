package com.thenathe.panelwork.draw;

import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Palette;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The shapes every screen is drawn from. Boxes have their corner pixels cut, which gives a soft, rounded look at
 * every GUI scale without any textures. The methods without a palette draw in the panel flavour.
 */
public final class Surfaces {
    private static final int PAPER_EDGE = 0xFF5A4122;
    private static final int PAPER_EDGE_INNER = 0xFF8D6B3B;

    private Surfaces() {
    }

    /** A filled box with its four corner pixels left out. */
    public static void rounded(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        if (w < 3 || h < 3) {
            graphics.fill(x, y, x + w, y + h, colour);
            return;
        }
        graphics.fill(x + 1, y, x + w - 1, y + h, colour);
        graphics.fill(x, y + 1, x + 1, y + h - 1, colour);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    /** A rounded box with a one-pixel edge in another colour. */
    public static void framed(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int fill, int edge) {
        rounded(graphics, x, y, w, h, edge);
        rounded(graphics, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** The big panels: an edge, the fill, and a soft shadow to the right and below. */
    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        panel(graphics, Palette.PANEL, x, y, w, h);
    }

    public static void panel(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int w, int h) {
        graphics.fill(x + 2, y + h, x + w, y + h + 2, palette.panelShadow);
        graphics.fill(x + w, y + 2, x + w + 2, y + h + 2, palette.panelShadow);
        framed(graphics, x, y, w, h, palette.panel, palette.panelEdge);
    }

    public static void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        card(graphics, Palette.PANEL, x, y, w, h);
    }

    public static void card(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int w, int h) {
        framed(graphics, x, y, w, h, palette.card, palette.cardEdge);
    }

    /** A sunken field: sliders, the search box. */
    public static void well(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int edge) {
        well(graphics, Palette.PANEL, x, y, w, h, edge);
    }

    public static void well(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int w, int h, int edge) {
        framed(graphics, x, y, w, h, palette.well, edge);
    }

    /** A button face: a darker edge around it and a lighter line along its top. */
    public static void plate(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int face) {
        framed(graphics, x, y, w, h, face, Colours.shade(face, -0.45F));
        graphics.fill(x + 2, y + 1, x + w - 2, y + 2, Colours.shade(face, 0.18F));
    }

    /** A small label chip, such as a cost badge: text on a tinted pill with a coloured edge. */
    public static void chip(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        framed(graphics, x, y, w, h, Colours.withAlpha(Colours.shade(colour, -0.75F), 0xFF), Colours.shade(colour, -0.25F));
    }

    public static void outline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        graphics.fill(x + 1, y, x + w - 1, y + 1, colour);
        graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, colour);
        graphics.fill(x, y + 1, x + 1, y + h - 1, colour);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    /**
     * The frame around a map: a dark line, the bronze, and a dark line again, three pixels in all. Only the frame
     * is drawn; what it holds starts {@link #FRAME} pixels in.
     */
    public static void frame(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int w, int h) {
        ring(graphics, x, y, w, h, palette.frameDark);
        ring(graphics, x + 1, y + 1, w - 2, h - 2, palette.frameLight);
        ring(graphics, x + 2, y + 2, w - 4, h - 4, palette.frameDark);
    }

    /** How thick {@link #frame} is. */
    public static final int FRAME = 3;

    /** A piece of paper with a brown edge: plaques, and the names on a map. Ink goes on it without shadow. */
    public static void paper(GuiGraphicsExtractor graphics, Palette palette, int x, int y, int w, int h) {
        rounded(graphics, x, y, w, h, PAPER_EDGE);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, PAPER_EDGE_INNER);
        graphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, palette.paper);
        graphics.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, palette.paperShade);
    }

    /** A square one-pixel outline with its corners, unlike {@link #outline}. */
    public static void ring(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        graphics.fill(x, y, x + w, y + 1, colour);
        graphics.fill(x, y + h - 1, x + w, y + h, colour);
        graphics.fill(x, y + 1, x + 1, y + h - 1, colour);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }
}
