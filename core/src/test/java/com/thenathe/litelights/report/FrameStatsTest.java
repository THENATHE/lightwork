package com.thenathe.litelights.report;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class FrameStatsTest {
    private static long[] millis(double... frames) {
        return Arrays.stream(frames).mapToLong(frame -> Math.round(frame * 1e6)).toArray();
    }

    /** 200 frames of 5 ms with two long ones among them. */
    private static long[] steadyWithTwoSpikes() {
        double[] frames = new double[200];
        Arrays.fill(frames, 5.0);
        frames[40] = 30.0;
        frames[150] = 12.0;
        return millis(frames);
    }

    @Test
    void theMedianIsTheMiddleFrameOrBetweenTheTwoMiddleOnes() {
        assertEquals(4.0, FrameStats.of(millis(9.0, 2.0, 4.0)).medianMillis(), 1e-9);
        assertEquals(5.0, FrameStats.of(millis(4.0, 100.0, 6.0, 2.0)).medianMillis(), 1e-9);
    }

    @Test
    void averageWorstAndFramesPerSecond() {
        FrameStats stats = FrameStats.of(steadyWithTwoSpikes());
        assertEquals(200, stats.frames());
        assertEquals(1.032, stats.seconds(), 1e-9);
        assertEquals(5.16, stats.averageMillis(), 1e-9);
        assertEquals(30.0, stats.worstMillis(), 1e-9);
        assertEquals(200 / 1.032, stats.framesPerSecond(), 1e-9);
    }

    @Test
    void theWorstPercentIsTheSlowestHundredthRoundedUp() {
        FrameStats stats = FrameStats.of(steadyWithTwoSpikes());
        assertEquals(2, stats.worstPercentFrames());
        assertEquals(21.0, stats.worstPercentMillis(), 1e-9);

        // 201 frames are three, and fewer than a hundred are still one
        long[] oneMore = Arrays.copyOf(steadyWithTwoSpikes(), 201);
        oneMore[200] = 5_000_000;
        assertEquals(3, FrameStats.of(oneMore).worstPercentFrames());
        assertEquals((30.0 + 12.0 + 5.0) / 3, FrameStats.of(oneMore).worstPercentMillis(), 1e-9);
        assertEquals(1, FrameStats.of(millis(5.0, 7.0)).worstPercentFrames());
    }

    @Test
    void aSpikeTakesMoreThanTwiceTheMedian() {
        FrameStats stats = FrameStats.of(steadyWithTwoSpikes());
        assertEquals(10.0, stats.spikeMillis(), 1e-9);
        assertEquals(2, stats.spikes());
        assertArrayEquals(new double[] {30.0, 12.0}, stats.longestSpikes(), 1e-9);

        // exactly twice the median is none
        assertEquals(0, FrameStats.of(millis(5.0, 5.0, 5.0, 10.0)).spikes());
    }

    @Test
    void onlyTheLongestFewSpikesAreListed() {
        double[] frames = new double[100];
        Arrays.fill(frames, 4.0);
        for (int i = 0; i < 8; i++) {
            frames[i * 10] = 20.0 + i;
        }
        FrameStats stats = FrameStats.of(millis(frames));
        assertEquals(8, stats.spikes());
        assertArrayEquals(new double[] {27.0, 26.0, 25.0, 24.0, 23.0}, stats.longestSpikes(), 1e-9);
    }

    @Test
    void lessThanHalfASecondOfFramesIsNotEnough() {
        assertFalse(FrameStats.isEnough(new long[0]));
        assertFalse(FrameStats.isEnough(millis(600.0)));
        assertFalse(FrameStats.isEnough(millis(5.0, 5.0, 5.0)));
        long[] almost = new long[99];
        Arrays.fill(almost, 5_000_000);
        assertFalse(FrameStats.isEnough(almost));
        assertTrue(FrameStats.isEnough(Arrays.copyOf(steadyWithTwoSpikes(), 100)));
    }
}
