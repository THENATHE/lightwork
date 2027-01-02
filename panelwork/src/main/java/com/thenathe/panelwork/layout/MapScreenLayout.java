package com.thenathe.panelwork.layout;

/**
 * Where the parts of a map screen are at a window size: a panel over the whole window with a heading line, the
 * map, a column beside it for a list, and a line of buttons under both. A narrow window gives the column less, and
 * never so much that the map has no room left.
 *
 * @param sideW the width of the column beside the map; 0 when the screen has none
 */
public record MapScreenLayout(int panelX, int panelY, int panelW, int panelH, int bodyY, int bodyH, int mapW, int sideX, int sideW, int footerY) {
    public static final int MARGIN = 4;
    public static final int PAD = 6;
    public static final int HEADING_H = 18;
    public static final int FOOTER_H = 18;
    public static final int GAP = 6;
    public static final int SIDE_MIN_W = 112;
    public static final int SIDE_MAX_W = 168;
    /** The map keeps this much width whatever the column would like. */
    public static final int MAP_MIN_W = 120;
    private static final double SIDE_SHARE = 0.34;

    public static MapScreenLayout of(int windowW, int windowH, boolean hasSide) {
        int panelW = Math.max(1, windowW - 2 * MARGIN);
        int panelH = Math.max(1, windowH - 2 * MARGIN);
        int inner = panelW - 2 * PAD;
        int sideW = 0;
        if (hasSide) {
            int wanted = Math.clamp((int) Math.round(panelW * SIDE_SHARE), SIDE_MIN_W, SIDE_MAX_W);
            sideW = Math.max(0, Math.min(wanted, inner - GAP - MAP_MIN_W));
        }
        int mapW = sideW == 0 ? inner : inner - GAP - sideW;
        int bodyY = MARGIN + PAD - 1 + HEADING_H;
        int footerY = MARGIN + panelH - PAD + 1 - FOOTER_H;
        int bodyH = Math.max(1, footerY - 4 - bodyY);
        return new MapScreenLayout(MARGIN, MARGIN, panelW, panelH, bodyY, bodyH, mapW, MARGIN + panelW - PAD - sideW, sideW, footerY);
    }

    public int left() {
        return panelX + PAD;
    }

    public int right() {
        return panelX + panelW - PAD;
    }

    /** Where the heading line's text and buttons stand. */
    public int headingY() {
        return panelY + PAD - 2;
    }

    public boolean hasSide() {
        return sideW > 0;
    }
}
