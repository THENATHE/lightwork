package com.thenathe.lightwork.engine.charts;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.ProfilerPieChart;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import org.jspecify.annotations.Nullable;

/**
 * The game's own profiler chart. The keys steer it through its number keys, so they only ever go where those lead. The mouse
 * goes by what was drawn: the chart has another frame each time, and an entry isn't in all of them.
 */
public final class GamesChart implements SteeredChart {
    public static final GamesChart INSTANCE = new GamesChart();

    /** What the chart itself keeps to itself. */
    public interface Inside {
        @Nullable ProfileResults lightwork$results();

        String lightwork$path();

        void lightwork$goTo(String path);
    }

    private static final int BACK = 0;
    private static final int SPACE_BELOW_PIE = 5;
    /** The game puts it between the names of a path. */
    private static final char SEPARATOR = '\u001e';
    /** The game's name for the time in a part that nothing in it has a name for. */
    private static final String UNSPECIFIED = "unspecified";

    /** How Lightwork's names begin that stand outside of its other ones. */
    private static final String OURS = "Lightwork";

    /**
     * Something the game's profiler has a name for.
     *
     * @param depth  0 for what stands under a name of the game
     * @param millis in an average frame
     */
    public record Work(int depth, String name, double millis, double percentOfFrame) {
    }

    /** Lightwork's work since the chart was opened: the game's profiler adds up all frames until it is closed. */
    public record OwnWork(int frames, double seconds, List<Work> parts) {
    }

    private final ChartHighlight highlight = new ChartHighlight();
    private ChartPlace place = ChartPlace.NOWHERE;
    private @Nullable ProfileResults drawnResults;

    private GamesChart() {
    }

    private static ProfilerPieChart chart() {
        return Minecraft.getInstance().getDebugOverlay().getProfilerPieChart();
    }

    @Override
    public boolean isShown() {
        return Minecraft.getInstance().getDebugOverlay().showProfilerChart() && inside().lightwork$results() != null;
    }

    private static Inside inside() {
        return (Inside) chart();
    }

    @Override
    public String path() {
        return inside().lightwork$path();
    }

    @Override
    public List<String> entries() {
        ProfileResults results = inside().lightwork$results();
        List<ResultField> times = results == null ? List.of() : results.getTimes(path());
        // the first is what the chart is in
        return times.stream().skip(1).map(entry -> entry.name).toList();
    }

    @Override
    public void goInto(int entry) {
        chart().profilerPieChartKeyPress(entry + 1);
    }

    @Override
    public boolean hasInside(String entry) {
        return drawnResults != null && drawnResults.getTimes(place.path() + SEPARATOR + entry).stream().skip(1)
                .anyMatch(inner -> !inner.name.equals(UNSPECIFIED));
    }

    @Override
    public void goInto(String entry) {
        if (hasInside(entry)) {
            inside().lightwork$goTo(place.path() + SEPARATOR + entry);
        }
    }

    @Override
    public @Nullable String goBack() {
        String path = path();
        chart().profilerPieChartKeyPress(BACK);
        return path.equals(path()) ? null : path.substring(path.lastIndexOf(SEPARATOR) + 1);
    }

    @Override
    public ChartHighlight highlight() {
        return highlight;
    }

    @Override
    public ChartPlace place() {
        return place;
    }

    /**
     * Called when the game has drawn its pie and not yet the text.
     *
     * @param pieBottom the lower end of the picture that the game draws the pie into
     */
    public void drawn(GuiGraphicsExtractor graphics, List<ResultField> entries, ChartPlace.Panel panel, int pieBottom) {
        drawnResults = inside().lightwork$results();
        Pie pie = Pie.of(entries.stream().mapToDouble(entry -> entry.percentage).toArray(), 100.0);
        place = new ChartPlace(path(), graphics.pose().m00(), panel, pieBottom + SPACE_BELOW_PIE, entries.stream().map(entry -> entry.name).toList(),
                (panel.left() + panel.right()) / 2, pieBottom - PieElement.HALF_HEIGHT, pie);
        ChartControls.drawHighlight(graphics, this);
    }

    /** Lightwork's own work, or null while the game's profiler isn't on. */
    public @Nullable OwnWork ownWork() {
        ProfileResults results = inside().lightwork$results();
        return results == null ? null : ownWorkIn(results);
    }

    static OwnWork ownWorkIn(ProfileResults results) {
        List<Work> parts = new ArrayList<>();
        addOwnWork(results, "root", -1, parts);
        return new OwnWork(framesIn(results), results.getNanoDuration() / 1.0e9, parts);
    }

    /** The game counts frames as the ticks of this profiler. */
    private static int framesIn(ProfileResults results) {
        return Math.max(results.getTickDuration(), 1);
    }

    /** @param depth of what the path stands for, or -1 while that is the game's own */
    private static void addOwnWork(ProfileResults results, String path, int depth, List<Work> work) {
        List<ResultField> entries = results.getTimes(path);
        for (ResultField entry : entries.subList(1, entries.size())) {
            if (entry.name.equals(UNSPECIFIED)) {
                continue;
            }
            String inner = path + SEPARATOR + entry.name;
            boolean isOurs = depth >= 0 || entry.name.startsWith(OURS);
            if (isOurs) {
                String name = depth < 0 ? ProfileResults.demanglePath(inner) : entry.name;
                double millis = entry.globalPercentage / 100.0 * results.getNanoDuration() / 1.0e6;
                work.add(new Work(depth + 1, name, millis / framesIn(results), entry.globalPercentage));
            }
            addOwnWork(results, inner, isOurs ? depth + 1 : -1, work);
        }
    }
}
