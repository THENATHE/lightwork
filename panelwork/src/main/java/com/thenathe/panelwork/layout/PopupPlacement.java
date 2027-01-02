package com.thenathe.panelwork.layout;

/**
 * Where a popup list opens: under its anchor with their right edges in line, or above it when it doesn't fit below
 * and there is more room above. It is never nearer than {@link #MARGIN} to the window's sides, and when the room is
 * too short for all rows it is cut to the room and scrolls.
 */
public record PopupPlacement(int x, int y, int w, int h, boolean opensUp) {
    public static final int ROW_H = 14;
    public static final int INSET = 3;
    public static final int MAX_W = 320;
    public static final int MARGIN = 4;

    /**
     * @param widestRow the widest row's content: tick column, label and tag
     */
    public static PopupPlacement of(int anchorX, int anchorY, int anchorW, int anchorH, int screenW, int screenH, int rows, int widestRow) {
        int w = Math.min(Math.min(MAX_W, screenW - 2 * MARGIN), Math.max(anchorW, widestRow + 12));
        int x = Math.clamp(anchorX + anchorW - w, MARGIN, Math.max(MARGIN, screenW - MARGIN - w));

        int below = screenH - (anchorY + anchorH) - MARGIN;
        int above = anchorY - MARGIN;
        int contentH = rows * ROW_H;
        int room = Math.max(below, above) - 2 * INSET;
        int h = Math.max(ROW_H, Math.min(contentH, room)) + 2 * INSET;
        boolean opensUp = below < h && above > below;
        int y = opensUp ? anchorY - h : anchorY + anchorH;
        return new PopupPlacement(x, y, w, h, opensUp);
    }

    /** The height in which rows show. */
    public int viewH() {
        return h - 2 * INSET;
    }

    public int maxScroll(int rows) {
        return Math.max(0, rows * ROW_H - viewH());
    }

    /** The scroll that puts this row in the middle of the view, as the list opens. */
    public int scrollCentredOn(int row, int rows) {
        return Math.clamp(row * ROW_H - (viewH() - ROW_H) / 2, 0, maxScroll(rows));
    }

    /** The scroll after the keyboard moved to this row: unchanged when the row is in view, else just far enough. */
    public int scrollToShow(int row, int scroll) {
        int top = row * ROW_H;
        if (top < scroll) {
            return top;
        }
        if (top + ROW_H > scroll + viewH()) {
            return top + ROW_H - viewH();
        }
        return scroll;
    }
}
