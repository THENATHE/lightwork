package com.thenathe.litelights.report;

import java.util.Arrays;

/**
 * What a run of frame times comes to. A spike is a frame that took more than twice the median; {@code longestSpikes}
 * are the longest of them, longest first, in milliseconds.
 */
public record FrameStats(int frames, double seconds, double averageMillis, double medianMillis, double worstMillis,
                         int worstPercentFrames, double worstPercentMillis, double spikeMillis, int spikes, double[] longestSpikes) {
    /** Less than this says nothing about a frame rate. */
    public static final double LEAST_SECONDS = 0.5;
    private static final int SPIKES_LISTED = 5;

    public static boolean isEnough(long[] nanos) {
        return nanos.length >= 2 && Arrays.stream(nanos).sum() / 1e9 >= LEAST_SECONDS;
    }

    public static FrameStats of(long[] nanos) {
        if (nanos.length == 0) {
            throw new IllegalArgumentException("no frames");
        }
        long[] sorted = nanos.clone();
        Arrays.sort(sorted);
        int frames = sorted.length;
        double total = Arrays.stream(sorted).sum() / 1e6;
        double median = frames % 2 == 1 ? sorted[frames / 2] / 1e6 : (sorted[frames / 2 - 1] + sorted[frames / 2]) / 2e6;

        int worstFrames = (frames + 99) / 100;
        double worstTotal = 0.0;
        for (int i = frames - worstFrames; i < frames; i++) {
            worstTotal += sorted[i] / 1e6;
        }

        double spikeMillis = median * 2.0;
        int spikes = 0;
        while (spikes < frames && sorted[frames - 1 - spikes] / 1e6 > spikeMillis) {
            spikes++;
        }
        double[] longest = new double[Math.min(spikes, SPIKES_LISTED)];
        for (int i = 0; i < longest.length; i++) {
            longest[i] = sorted[frames - 1 - i] / 1e6;
        }
        return new FrameStats(frames, total / 1e3, total / frames, median, sorted[frames - 1] / 1e6,
            worstFrames, worstTotal / worstFrames, spikeMillis, spikes, longest);
    }

    public double framesPerSecond() {
        return frames / seconds;
    }
}
