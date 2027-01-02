package com.thenathe.lightwork.engine.charts;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Where a chart was drawn last and what lies where in it, for the mouse. All but {@code scale} is in the chart's own units.
 *
 * @param path   what the chart was in
 * @param scale  units of the screen in one of the chart's own, as the debug screen can have a scale of its own
 * @param panel  the chart's background
 * @param firstLine the top of the first entry's text
 * @param lines  the names of the entries as they were drawn, from the top
 * @param pieX   the middle of the pie
 * @param pie    a slice for each entry, in the same order
 */
public record ChartPlace(String path, float scale, Panel panel, int firstLine, List<String> lines, int pieX, int pieY, Pie pie) {
    static final ChartPlace NOWHERE = new ChartPlace("", 1.0F, new Panel(0, 0, 0, 0), 0, List.of(), 0, 0, Pie.NONE);

    public static final int LINE_HEIGHT = 9;
    /** From the panel's edge to the bar behind a picked entry. */
    static final int LINE_INSET = 3;

    public record Panel(int left, int top, int right, int bottom) {
        boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    /** Where the bar behind an entry begins. */
    public int lineTop(int line) {
        return firstLine - 1 + line * LINE_HEIGHT;
    }

    boolean isOver(double screenX, double screenY) {
        return panel.contains(screenX / scale, screenY / scale);
    }

    /** The entry whose line or slice is there, or null between and beside them. */
    public @Nullable String entryAt(double screenX, double screenY) {
        double x = screenX / scale;
        double y = screenY / scale;
        int index = pie.sliceAt(x - pieX, y - pieY);
        if (index < 0 && x >= panel.left + LINE_INSET && x < panel.right - LINE_INSET) {
            index = Math.floorDiv((int) Math.floor(y) - lineTop(0), LINE_HEIGHT);
        }
        return index >= 0 && index < lines.size() ? lines.get(index) : null;
    }
}
