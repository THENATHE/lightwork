package com.thenathe.lightwork.engine.charts;

import java.util.ArrayList;
import java.util.List;

/**
 * The pie of a chart as it lies on the screen: a round plate seen at an angle, with a rim below its front. Places are
 * counted from its middle, across and down. What is drawn and what the mouse finds both go by this.
 */
public record Pie(List<Slice> slices) {
    static final float RADIUS = 105.0F;
    /** How much of its height is left at that angle. */
    static final float FLATNESS = 0.5F;
    public static final float THICKNESS = 10.0F;
    static final Pie NONE = new Pie(List.of());

    private static final double FULL_TURN = 2.0 * Math.PI;

    /** From one share of the whole to another. The first begins at the middle of the front, and they go on to the right. */
    public record Slice(double begin, double end) {
    }

    /** @param whole what all sizes are together */
    static Pie of(double[] sizes, double whole) {
        if (whole <= 0.0) {
            return NONE;
        }
        List<Slice> slices = new ArrayList<>(sizes.length);
        double begin = 0.0;
        for (double size : sizes) {
            double end = begin + size / whole;
            slices.add(new Slice(begin, end));
            begin = end;
        }
        return new Pie(List.copyOf(slices));
    }

    public static float acrossAt(double share) {
        return (float) Math.sin(share * FULL_TURN) * RADIUS;
    }

    public static float downAt(double share) {
        return (float) Math.cos(share * FULL_TURN) * RADIUS * FLATNESS;
    }

    /** The slice at a place, or -1 beside the pie. The rim belongs to the slice above it. */
    int sliceAt(double across, double down) {
        double edge = Math.sqrt(Math.max(0.0, RADIUS * RADIUS - across * across)) * FLATNESS;
        if (Math.abs(across) > RADIUS || down < -edge || down > edge + THICKNESS) {
            return -1;
        }
        double turn = Math.atan2(across, Math.min(down, edge) / FLATNESS);
        double share = (turn < 0.0 ? turn + FULL_TURN : turn) / FULL_TURN;
        for (int index = 0; index < slices.size(); index++) {
            if (share >= slices.get(index).begin && share < slices.get(index).end) {
                return index;
            }
        }
        return -1;
    }
}
