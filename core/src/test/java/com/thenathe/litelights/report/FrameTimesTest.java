package com.thenathe.litelights.report;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FrameTimesTest {
    private static final long MS = 1_000_000;

    @Test
    void framesAreKeptOldestFirstAsFarBackAsAsked() {
        FrameTimes times = new FrameTimes();
        long now = 1_000 * MS;
        times.frameStarting(now, true);
        for (long frame : new long[] {4, 5, 6, 7}) {
            now += frame * MS;
            times.frameStarting(now, true);
        }
        assertArrayEquals(new long[] {4 * MS, 5 * MS, 6 * MS, 7 * MS}, times.last(1_000 * MS).nanos());
        // the newest that fit in 13 ms, and none cut short
        assertArrayEquals(new long[] {6 * MS, 7 * MS}, times.last(13 * MS).nanos());
        assertArrayEquals(new long[] {6 * MS, 7 * MS}, times.last(17 * MS).nanos());
        assertEquals(now, times.last(13 * MS).endedAt());
    }

    @Test
    void framesWithoutAWorldAndTheOnesBesideThemAreLeftOut() {
        FrameTimes times = new FrameTimes();
        times.frameStarting(0, true);
        times.frameStarting(5 * MS, true);
        // the world is left during this frame, and another is shown two frames on
        times.frameStarting(10 * MS, false);
        times.frameStarting(60 * MS, false);
        times.frameStarting(110 * MS, true);
        times.frameStarting(116 * MS, true);
        FrameTimes.Sample sample = times.last(1_000 * MS);
        assertArrayEquals(new long[] {5 * MS, 6 * MS}, sample.nanos());
        assertEquals(116 * MS, sample.endedAt());
    }

    @Test
    void theOldestFramesGiveWayOnceTheRingIsFull() {
        FrameTimes times = new FrameTimes();
        long now = 0;
        times.frameStarting(now, true);
        for (int i = 1; i <= 5_000; i++) {
            now += i;
            times.frameStarting(now, true);
        }
        long[] kept = times.last(Long.MAX_VALUE).nanos();
        assertEquals(4_096, kept.length);
        assertEquals(905, kept[0]);
        assertEquals(5_000, kept[kept.length - 1]);
    }

    @Test
    void nothingBeforeTheFirstFrame() {
        FrameTimes.Sample sample = new FrameTimes().last(1_000 * MS);
        assertEquals(0, sample.nanos().length);
        assertEquals(0, sample.endedAt());
    }
}
