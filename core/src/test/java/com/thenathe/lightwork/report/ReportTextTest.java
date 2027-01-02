package com.thenathe.lightwork.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.engine.charts.GamesChart;
import com.thenathe.lightwork.engine.charts.GpuReport;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportTextTest {
    @Test
    void aRowIsItsNameItsKeyAndItsValue() {
        assertEquals("Soften shadow edges (shadows.edge_softening): Blur",
            ReportText.row("Soften shadow edges", "shadows.edge_softening", "Blur", false, List.of()));
    }

    @Test
    void aValueThatIsNotTheDefaultIsMarked() {
        assertEquals("Shadow refresh (shadows.refresh): Quarter *",
            ReportText.row("Shadow refresh", "shadows.refresh", "Quarter", true, List.of()));
    }

    @Test
    void whatKeepsARowOffItsPageComesLast() {
        assertEquals("Sunbeam strength (lighting.sunbeam_strength): 80 % * [off the page: Needs Sunbeams]",
            ReportText.row("Sunbeam strength", "lighting.sunbeam_strength", "80 %", true, List.of("off the page: Needs Sunbeams")));
        assertEquals("Far shadows (shadows.far): Advanced [hidden]",
            ReportText.row("Far shadows", "shadows.far", "Advanced", false, List.of("hidden")));
    }

    @Test
    void aRowStaysOnOneLineAndDoesWithoutAKeyItHasNone() {
        assertEquals("Ray tracing: Not available on this graphics card",
            ReportText.row(" Ray tracing ", "", "Not available\non this graphics card", false, List.of()));
    }

    @Test
    void theFrameBlockOfSteadyPlayWithTwoSpikes() {
        long[] frames = new long[400];
        Arrays.fill(frames, 5_000_000);
        frames[100] = 30_000_000;
        frames[300] = 12_500_000;
        assertEquals(List.of(
            "== Frame times: the last 2 seconds before this was copied ==",
            "On screen: the world",
            "Last settings change: none since the game started",
            "Frames: 400 in 2.03 s, 196.8 a second on average",
            "Frame time: 5.08 ms average, 5.00 median, 30.00 worst",
            "Worst 1 % of frames: 13.13 ms on average (4 frames)",
            "Spikes (over twice the median, 10.00 ms): 2; longest 30.00, 12.50 ms"),
            ReportText.frameBlock(frames, 2.0, "the world", ReportText.lastChange(-1.0, -1.0)));
    }

    @Test
    void steadyPlayHasNoSpikesToList() {
        long[] frames = new long[200];
        Arrays.fill(frames, 4_000_000);
        List<String> block = ReportText.frameBlock(frames, 2.0, "the world", "none");
        assertEquals("Spikes (over twice the median, 8.00 ms): 0", block.getLast());
    }

    @Test
    void tooFewFramesAreSaidToBeTooFewAndGetNoNumbers() {
        long[] frames = {5_000_000, 5_000_000, 6_000_000};
        List<String> block = ReportText.frameBlock(frames, 2.0, "the world", "none");
        assertEquals(4, block.size());
        assertTrue(block.get(3).startsWith("Too few frames to say anything: 3 in 0.02 s"), block.get(3));
        assertEquals(4, ReportText.frameBlock(new long[0], 2.0, "the world", "none").size());
    }

    @Test
    void theLastSettingsChangeTellsARebuildFromARealSpike() {
        assertEquals("none since the game started", ReportText.lastChange(-1.0, 12.0));
        assertEquals("1.4 s before this was copied", ReportText.lastChange(1.42, 30.0));
        assertEquals("none since the screen opened (45.0 s before this was copied)", ReportText.lastChange(45.0, 8.0));
        // by the key, with no screen open
        assertEquals("45.0 s before this was copied", ReportText.lastChange(45.0, -1.0));
    }

    @Test
    void aFrameRateAtItsLimitIsSaidToBeHeldBack() {
        assertEquals("YES, held back by the frame rate limit of 240", ReportText.atLimit(238.0, 240, false, 0.0));
        assertEquals("no (below the frame rate limit of 240)", ReportText.atLimit(130.0, 240, false, 0.0));
        assertEquals("YES, held back by vsync at 144 Hz", ReportText.atLimit(143.5, 240, true, 143.98));
        assertEquals("YES, held back by the frame rate limit of 120", ReportText.atLimit(119.0, 120, true, 240.0));
        assertEquals("no (nothing limits it)", ReportText.atLimit(900.0, 0, false, 60.0));
        assertEquals("can't tell (vsync is on and the display's rate isn't known)", ReportText.atLimit(60.0, 0, true, 0.0));
    }

    @Test
    void graphicsBlockWithoutAFrame() {
        List<String> lines = ReportText.graphicsBlock(new GpuReport(new double[0], 0, 0.0, 0L), "Window 1920 x 1080 pixels", true);
        assertEquals(List.of("== Graphics card: an average frame, part by part ==", "Window 1920 x 1080 pixels",
            "Nothing could be measured in the moment there was for it."), lines);
    }

    @Test
    void graphicsBlockSaysHowItWasMeasured() {
        // the first number is what the frame took outside of its parts, the second the wait for the monitor
        GpuReport report = new GpuReport(new double[] {2.5, 1.25}, 31, 0.518, 7L);
        assertEquals("Measured: 31 frames in 0.52 s, for this report only, as the GPU breakdown wasn't on the screen",
            ReportText.graphicsBlock(report, "", true).get(2));
        assertEquals("Measured: 31 frames in 0.52 s, as the GPU breakdown on the screen has it", ReportText.graphicsBlock(report, "", false).get(2));
        assertEquals("Frame: 2.500 ms (and 1.250 ms of waiting for the monitor)", ReportText.graphicsBlock(report, "", false).get(3));
    }

    @Test
    void processorBlockListsWorkUnderWhatItIsAPartOf() {
        List<GamesChart.Work> work = List.of(new GamesChart.Work(0, "root.render.Lightwork water", 0.25, 5.04), new GamesChart.Work(1, "uniforms", 0.05, 1.0));
        List<String> lines = ReportText.processorBlock(new GamesChart.OwnWork(400, 2.0, work));
        assertEquals("An average frame, by the game's profiler: 400 frames in 2.00 s, all since its chart was opened", lines.get(1));
        assertEquals("root.render.Lightwork water: 0.250 ms, 5.0 %", lines.get(2));
        assertEquals("  uniforms: 0.050 ms, 1.0 %", lines.get(3));
        assertEquals("Not known, as the game's profiler chart (F3 + 1) wasn't on the screen", ReportText.processorBlock(null).get(1));
        assertEquals("The game's profiler has nothing with Lightwork's name", ReportText.processorBlock(new GamesChart.OwnWork(400, 2.0, List.of())).get(1));
    }
}
