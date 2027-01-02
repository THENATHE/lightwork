package com.thenathe.lightwork.engine.charts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What the parts of a frame took on the graphics card, on average.
 *
 * @param ownMillis what each part took without its own parts, by its index
 * @param seconds   from the first frame in the average to the last
 * @param lastFrame the number of the newest frame in the average
 */
public record GpuReport(double[] ownMillis, int frames, double seconds, long lastFrame) {
    static final GpuReport NOTHING = new GpuReport(new double[0], 0, 0.0, 0L);

    /** The name of what is left of a part when its own parts are taken away. */
    public static final String REST = "other";
    /** Less can't be told from the clock's own steps. */
    private static final double LEAST_MILLIS = 0.0005;

    /** One line of the chart. {@code part} is the whole itself for what is left of it. */
    public record Share(GpuPart part, boolean isRest, double millis) {
        public String name() {
            return isRest ? REST : part.name();
        }
    }

    /** One line of the whole tree. {@code depth} is 0 for the parts of the frame itself. */
    public record Line(int depth, String name, double millis) {
    }

    private double own(GpuPart part) {
        return part.index() < ownMillis.length ? ownMillis[part.index()] : 0.0;
    }

    public double millis(GpuPart part) {
        double sum = own(part);
        for (GpuPart inner : part.parts()) {
            sum += millis(inner);
        }
        return sum;
    }

    public double frameMillis() {
        return millis(GpuPart.FRAME);
    }

    public double waitingMillis() {
        return millis(GpuPart.WAITING);
    }

    /** The parts that took time, the longest first and what is left last, or nothing if it has none. */
    public List<Share> shares(GpuPart whole) {
        List<Share> shares = new ArrayList<>();
        for (GpuPart part : whole.parts()) {
            double millis = millis(part);
            if (millis >= LEAST_MILLIS) {
                shares.add(new Share(part, false, millis));
            }
        }
        if (shares.isEmpty()) {
            return shares;
        }
        shares.sort(Comparator.comparingDouble(Share::millis).reversed());
        double rest = own(whole);
        if (rest >= LEAST_MILLIS) {
            shares.add(new Share(whole, true, rest));
        }
        return shares;
    }

    /** Everything the chart shows, each part followed by its own parts. */
    public List<Line> tree() {
        List<Line> lines = new ArrayList<>();
        addTo(lines, GpuPart.FRAME, 0);
        return lines;
    }

    private void addTo(List<Line> lines, GpuPart whole, int depth) {
        for (Share share : shares(whole)) {
            lines.add(new Line(depth, share.name(), share.millis()));
            if (!share.isRest) {
                addTo(lines, share.part, depth + 1);
            }
        }
    }
}
