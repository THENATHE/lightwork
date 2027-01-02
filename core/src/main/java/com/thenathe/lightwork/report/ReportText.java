package com.thenathe.lightwork.report;

import com.thenathe.lightwork.engine.charts.GamesChart;
import com.thenathe.lightwork.engine.charts.GpuReport;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The words of the copied report, apart from where its values come from (SettingsReport). Always English and one
 * thing a line, since it is made to be pasted to whoever works on the mod.
 */
public final class ReportText {
    /** After the value of a row that isn't at its default. */
    public static final String CHANGED_MARK = " *";
    /** A frame rate this close to its limit is taken to be held back by it. */
    private static final double AT_LIMIT = 0.97;
    /** Milliseconds. Less isn't worth a word. */
    private static final double LEAST_WAITING = 0.05;

    private ReportText() {
    }

    /** "Label (key): value", with the mark where the value isn't the default and after it what keeps the row off its page. */
    public static String row(String label, String key, String value, boolean isChanged, List<String> notes) {
        StringBuilder line = new StringBuilder(label.strip());
        if (key != null && !key.isEmpty()) {
            line.append(" (").append(key).append(')');
        }
        line.append(": ").append(value.strip().replace('\n', ' '));
        if (isChanged) {
            line.append(CHANGED_MARK);
        }
        for (String note : notes) {
            line.append(" [").append(note).append(']');
        }
        return line.toString();
    }

    /**
     * The frames of the last seconds before the report was asked for, whatever was on screen then. {@code screen}
     * says what was, and {@code lastChange} when a setting last changed (see {@link #lastChange}): the frames right
     * after a change can be long because shaders are built again, which is not what a row costs.
     */
    public static List<String> frameBlock(long[] nanos, double spanSeconds, String screen, String lastChange) {
        List<String> lines = new ArrayList<>();
        lines.add("== Frame times: the last %s seconds before this was copied ==".formatted(number(spanSeconds, 0)));
        lines.add("On screen: " + screen);
        lines.add("Last settings change: " + lastChange);
        if (!FrameStats.isEnough(nanos)) {
            double seconds = 0.0;
            for (long frame : nanos) {
                seconds += frame / 1e9;
            }
            lines.add("Too few frames to say anything: %d in %s s. A world has to be shown for half a second or more."
                .formatted(nanos.length, number(seconds, 2)));
            return lines;
        }
        FrameStats stats = FrameStats.of(nanos);
        lines.add("Frames: %d in %s s, %s a second on average".formatted(stats.frames(), number(stats.seconds(), 2), number(stats.framesPerSecond(), 1)));
        lines.add("Frame time: %s ms average, %s median, %s worst".formatted(
            number(stats.averageMillis(), 2), number(stats.medianMillis(), 2), number(stats.worstMillis(), 2)));
        lines.add("Worst 1 %% of frames: %s ms on average (%d %s)".formatted(
            number(stats.worstPercentMillis(), 2), stats.worstPercentFrames(), stats.worstPercentFrames() == 1 ? "frame" : "frames"));
        StringBuilder spikes = new StringBuilder("Spikes (over twice the median, %s ms): %d".formatted(number(stats.spikeMillis(), 2), stats.spikes()));
        if (stats.spikes() > 0) {
            spikes.append("; longest");
            for (int i = 0; i < stats.longestSpikes().length; i++) {
                spikes.append(i == 0 ? " " : ", ").append(number(stats.longestSpikes()[i], 2));
            }
            spikes.append(" ms");
        }
        lines.add(spikes.toString());
        return lines;
    }

    /**
     * When a setting last changed. {@code secondsAgo} is negative when none has since the game started, and
     * {@code screenSeconds} how long the settings screen has been open, or negative when it isn't.
     */
    public static String lastChange(double secondsAgo, double screenSeconds) {
        if (secondsAgo < 0) {
            return "none since the game started";
        }
        String ago = number(secondsAgo, 1) + " s before this was copied";
        return screenSeconds >= 0 && secondsAgo > screenSeconds ? "none since the screen opened (" + ago + ")" : ago;
    }

    /**
     * Whether the frame rate was as high as it may go, so that a figure held back by a limit isn't taken for what
     * the computer can do. {@code limit} is the game's frame rate limit or 0 for none, {@code refreshRate} the
     * display's or 0 where it isn't known.
     */
    public static String atLimit(double framesPerSecond, int limit, boolean hasVsync, double refreshRate) {
        double cap = limit > 0 ? limit : Double.MAX_VALUE;
        String name = "the frame rate limit of " + limit;
        if (hasVsync && refreshRate > 0 && refreshRate < cap) {
            cap = refreshRate;
            name = "vsync at %s Hz".formatted(number(refreshRate, 0));
        }
        if (cap == Double.MAX_VALUE) {
            return hasVsync ? "can't tell (vsync is on and the display's rate isn't known)" : "no (nothing limits it)";
        }
        return framesPerSecond >= cap * AT_LIMIT ? "YES, held back by " + name : "no (below " + name + ")";
    }

    /**
     * What the graphics card did in a frame, part by part, as the GPU breakdown on the debug screen has it.
     *
     * @param drawnAt    the sizes of the window and of the level
     * @param isMeasuredForThis whether the breakdown wasn't on the screen, so that it was measured for the report alone
     */
    public static List<String> graphicsBlock(GpuReport report, String drawnAt, boolean isMeasuredForThis) {
        List<String> lines = new ArrayList<>();
        lines.add("== Graphics card: an average frame, part by part ==");
        lines.add(drawnAt);
        if (report.frames() == 0) {
            lines.add("Nothing could be measured in the moment there was for it.");
            return lines;
        }
        String span = "%d %s in %s s".formatted(report.frames(), report.frames() == 1 ? "frame" : "frames", number(report.seconds(), 2));
        lines.add("Measured: " + span + (isMeasuredForThis ? ", for this report only, as the GPU breakdown wasn't on the screen" : ", as the GPU breakdown on the screen has it"));
        double frame = report.frameMillis();
        String waiting = report.waitingMillis() < LEAST_WAITING ? "" : " (and %s ms of waiting for the monitor)".formatted(number(report.waitingMillis(), 3));
        lines.add("Frame: " + number(frame, 3) + " ms" + waiting);
        for (GpuReport.Line line : report.tree()) {
            lines.add("%s%s: %s ms, %s %%".formatted("  ".repeat(line.depth()), line.name(), number(line.millis(), 3), number(100.0 * line.millis() / frame, 1)));
        }
        return lines;
    }

    /** @param work Lightwork's names in the game's profiler, or null if that isn't on */
    public static List<String> processorBlock(GamesChart.@Nullable OwnWork work) {
        List<String> lines = new ArrayList<>();
        lines.add("== Processor: Lightwork's work on the render thread ==");
        if (work == null) {
            lines.add("Not known, as the game's profiler chart (F3 + 1) wasn't on the screen");
        } else if (work.parts().isEmpty()) {
            lines.add("The game's profiler has nothing with Lightwork's name");
        } else {
            lines.add("An average frame, by the game's profiler: %d %s in %s s, all since its chart was opened".formatted(
                work.frames(), work.frames() == 1 ? "frame" : "frames", number(work.seconds(), 2)));
            for (GamesChart.Work part : work.parts()) {
                lines.add("%s%s: %s ms, %s %%".formatted("  ".repeat(part.depth()), part.name(), number(part.millis(), 3), number(part.percentOfFrame(), 1)));
            }
        }
        return lines;
    }

    public static String number(double value, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }
}
