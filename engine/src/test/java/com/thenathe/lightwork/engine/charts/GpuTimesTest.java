package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GpuTimesTest {
    private static final GpuPart LEVEL = GpuPart.at("level");
    private static final GpuPart SOLID = GpuPart.at("level/terrain/solid");
    private static final GpuPart GUI = GpuPart.at("gui");
    private static final long SECOND = 1_000_000_000L;

    @BeforeEach
    void forget() {
        GpuTimes.forget();
    }

    /** Level from 0 with terrain in it, then the GUI, then the wait for the monitor. */
    private static void addFrame(long clock, long terrain) {
        GpuPart[] parts = {GpuPart.FRAME, LEVEL, SOLID, LEVEL, GUI, GpuPart.WAITING, GpuPart.FRAME, GpuPart.FRAME};
        long[] times = {0L, 100L, 300L, 300L + terrain, 1300L + terrain, 1500L + terrain, 5500L + terrain, 5600L + terrain};
        GpuTimes.add(parts, times, 1000.0, clock, clock);
    }

    @Test
    void partsAddUpToTheFrame() {
        addFrame(0L, 1000L);
        GpuReport report = GpuTimes.report();
        assertEquals(1.0, report.millis(SOLID), 1.0e-9);
        assertEquals(2.2, report.millis(LEVEL), 1.0e-9);
        assertEquals(0.2, report.millis(GUI), 1.0e-9);
        assertEquals(2.6, report.frameMillis(), 1.0e-9);
        assertEquals(report.frameMillis(), report.shares(GpuPart.FRAME).stream().mapToDouble(GpuReport.Share::millis).sum(), 1.0e-9);
        assertEquals(report.millis(LEVEL), report.shares(LEVEL).stream().mapToDouble(GpuReport.Share::millis).sum(), 1.0e-9);
    }

    @Test
    void waitingForTheMonitorIsNoPartOfTheFrame() {
        addFrame(0L, 1000L);
        assertEquals(4.0, GpuTimes.report().waitingMillis(), 1.0e-9);
    }

    @Test
    void longestComesFirstAndWhatIsLeftLast() {
        addFrame(0L, 100L);
        List<GpuReport.Share> shares = GpuTimes.report().shares(LEVEL);
        assertEquals(List.of("terrain", GpuReport.REST), shares.stream().map(GpuReport.Share::name).toList());
        assertTrue(shares.getLast().isRest());
        assertEquals(1.2, shares.getLast().millis(), 1.0e-9);
        assertTrue(GpuTimes.report().shares(SOLID).isEmpty());
    }

    @Test
    void averagesTheLastSecondAndIsNewTwiceInIt() {
        addFrame(0L, 1000L);
        GpuReport first = GpuTimes.report();
        addFrame(SECOND / 10, 3000L);
        assertSame(first, GpuTimes.report());
        addFrame(SECOND * 7 / 10, 5000L);
        assertEquals(3.0, GpuTimes.report().millis(SOLID), 1.0e-9);
        assertEquals(3, GpuTimes.report().frames());
        addFrame(SECOND * 8 / 10, 9000L);
        addFrame(SECOND * 14 / 10, 9000L);
        // the first frame's half second is over
        assertEquals(6.5, GpuTimes.report().millis(SOLID), 1.0e-9);
    }

    @Test
    void theTreeHasEveryPartBelowWhatItIsAPartOf() {
        addFrame(0L, 1000L);
        List<GpuReport.Line> tree = GpuTimes.report().tree();
        assertEquals(List.of("0 level", "1 terrain", "2 solid", "1 other", "0 gui", "0 other"), tree.stream().map(line -> line.depth() + " " + line.name()).toList());
        assertEquals(2.6, tree.stream().filter(line -> line.depth() == 0).mapToDouble(GpuReport.Line::millis).sum(), 1.0e-9);
        assertTrue(GpuReport.NOTHING.tree().isEmpty());
    }

    @Test
    void saysHowLongItsFramesTook() {
        addFrame(0L, 1000L);
        assertEquals(0.0, GpuTimes.report().seconds());
        addFrame(SECOND / 10, 1000L);
        addFrame(SECOND * 6 / 10, 1000L);
        assertEquals(0.6, GpuTimes.report().seconds(), 1.0e-9);
        addFrame(SECOND * 7 / 10, 1000L);
        addFrame(SECOND * 12 / 10, 1000L);
        assertEquals(1.1, GpuTimes.report().seconds(), 1.0e-9);
    }
}
