package com.thenathe.panelwork.layout;

/** The arithmetic of a stepped value between two limits, as sliders and steppers use it. */
public final class Steps {
    private Steps() {
    }

    /** How far along its range a value is, from 0 to 1. A range of one value is at 0. */
    public static double share(int min, int max, int value) {
        int span = max - min;
        return span == 0 ? 0 : (double) (value - min) / span;
    }

    /** The value on a step nearest to this share of the range, never above the most. */
    public static int valueAt(int min, int max, int step, double share) {
        double raw = min + share * (max - min);
        int steps = (int) Math.round((raw - min) / step);
        return Math.min(max, min + steps * step);
    }

    /** One step up or down (or several), kept inside the limits. */
    public static int moved(int min, int max, int step, int value, int by) {
        return Math.clamp((long) value + (long) by * step, min, max);
    }

    /** Where a handle of this width stands in a track, for a share of the range. The track has a 1 pixel edge. */
    public static int handleOffset(double share, int trackW, int handleW) {
        return 1 + (int) Math.round(share * (trackW - 2 - handleW));
    }
}
