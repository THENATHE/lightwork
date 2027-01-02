package com.thenathe.panelwork.layout;

/** The arithmetic of a scroll area and its bar. */
public final class ScrollMaths {
    public static final int MIN_THUMB = 12;

    private ScrollMaths() {
    }

    public static int maxScroll(int contentH, int viewH) {
        return Math.max(0, contentH - viewH);
    }

    public static int clamp(int scroll, int contentH, int viewH) {
        return Math.clamp(scroll, 0, maxScroll(contentH, viewH));
    }

    /** The thumb's length: the view's share of the content, never under {@link #MIN_THUMB}. */
    public static int thumbH(int viewH, int maxScroll) {
        return Math.max(MIN_THUMB, viewH * viewH / (viewH + maxScroll));
    }

    /** How far down the track the thumb's top is. */
    public static int thumbOffset(int viewH, int scroll, int maxScroll) {
        return maxScroll == 0 ? 0 : Math.round((viewH - thumbH(viewH, maxScroll)) * ((float) scroll / maxScroll));
    }

    /** The scroll for a pointer this far down the track: pressing the track jumps there. */
    public static int scrollAt(double pointerOffset, int viewH, int maxScroll) {
        float position = (float) (pointerOffset / viewH);
        return Math.clamp(Math.round(position * maxScroll), 0, maxScroll);
    }

    /**
     * The scroll that brings a span into view with a little to spare: unchanged when it is in view already.
     *
     * @param top    the span's top, from the content's top
     * @param bottom the span's bottom
     */
    public static int scrollToShow(int top, int bottom, int scroll, int contentH, int viewH, int spare) {
        int wanted = scroll;
        if (top - scroll < 0) {
            wanted = top - spare;
        } else if (bottom - scroll > viewH) {
            wanted = bottom - viewH + spare;
        }
        return clamp(wanted, contentH, viewH);
    }
}
