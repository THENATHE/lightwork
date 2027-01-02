package com.thenathe.lightwork.engine.charts;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** A debug chart whose entries can be gone into, as the keys and the mouse see it ({@link ChartControls}). */
public interface SteeredChart {
    boolean isShown();

    /** What the chart is in now. */
    String path();

    /** The names of the entries in the order in which they are shown. */
    List<String> entries();

    /** @param entry its place in {@link #entries} */
    void goInto(int entry);

    /** Whether there is more to see inside an entry of the chart as it was drawn last. */
    boolean hasInside(String entry);

    /** Goes into an entry of the chart as it was drawn last, which the newest frame may not have any more. */
    void goInto(String entry);

    /** Returns the name of what it was in until now, or null if that was everything there is. */
    @Nullable String goBack();

    ChartHighlight highlight();

    /** Where it was drawn last. */
    ChartPlace place();
}
