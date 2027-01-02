package com.thenathe.lightwork.engine.charts;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.profiling.ResultField;
import org.jspecify.annotations.Nullable;

/**
 * The frame's time on the graphics card on the debug screen: a pie and a list like those of the game's profiler, beside it.
 * It has milliseconds where the game's shows a share of the part it is in, as that is what a frame is counted in and the pie
 * shows the other.
 */
public final class GpuChart implements SteeredChart {
    public static final GpuChart INSTANCE = new GpuChart();

    private static final DecimalFormat MILLIS = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat SHARE = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.ROOT));
    /** The measures of the game's chart. */
    private static final int HALF_WIDTH = 130;
    private static final int MARGIN = 5;
    private static final int LINE_HEIGHT = ChartPlace.LINE_HEIGHT;
    private static final int BACKGROUND = 0x90505050;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;
    private static final int DARK = 0x70;
    private static final int SHARE_COLUMN = 45;
    private static final int INDENT = 10;
    /** The game's chart and the space around it. */
    private static final int GAMES_CHART_WIDTH = 2 * (HALF_WIDTH + MARGIN) + 5;
    /** Less than this isn't worth a line. */
    private static final double LEAST_WAITING = 0.05;

    private final ChartHighlight highlight = new ChartHighlight();
    private ChartPlace place = ChartPlace.NOWHERE;
    private boolean isWanted = true;
    private GpuPart whole = GpuPart.FRAME;

    private GpuChart() {
    }

    /** Whether the breakdown is looked at. Otherwise nothing is measured but for a report ({@link GpuBreakdown}). */
    static boolean isMeasuring() {
        return ChartRows.GPU_BREAKDOWN.isActive() && INSTANCE.isShown();
    }

    /** With the debug screen, until the player hides it there. */
    @Override
    public boolean isShown() {
        Minecraft minecraft = Minecraft.getInstance();
        return isWanted && ChartRows.GPU_BREAKDOWN.isActive() && minecraft.level != null && minecraft.debugEntries.isOverlayVisible()
                && minecraft.getDebugOverlay().showDebugScreen();
    }

    /** As the game's own charts do it: with the debug screen closed, the key opens both. */
    public void toggle() {
        Minecraft minecraft = Minecraft.getInstance();
        isWanted = !minecraft.debugEntries.isOverlayVisible() || !isWanted;
        if (isWanted) {
            minecraft.debugEntries.setOverlayVisible(true);
        }
    }

    public GpuReport report() {
        return GpuTimes.report();
    }

    /** With dots between the names. */
    @Override
    public String path() {
        return whole.path();
    }

    @Override
    public List<String> entries() {
        return report().shares(whole).stream().map(GpuReport.Share::name).toList();
    }

    @Override
    public void goInto(int entry) {
        List<GpuReport.Share> shares = report().shares(whole);
        if (entry >= shares.size() || shares.get(entry).isRest()) {
            return;
        }
        goInto(shares.get(entry).name());
    }

    @Override
    public boolean hasInside(String entry) {
        return partWithInside(entry) != null;
    }

    @Override
    public void goInto(String entry) {
        GpuPart part = partWithInside(entry);
        if (part != null) {
            whole = part;
        }
    }

    /** The part of that name, or null for one without parts, which has nothing to show. */
    private @Nullable GpuPart partWithInside(String name) {
        for (GpuPart part : whole.parts()) {
            if (part.name().equals(name)) {
                return report().shares(part).isEmpty() ? null : part;
            }
        }
        return null;
    }

    @Override
    public @Nullable String goBack() {
        if (whole.whole() == null) {
            return null;
        }
        String left = whole.name();
        whole = whole.whole();
        return left;
    }

    @Override
    public ChartHighlight highlight() {
        return highlight;
    }

    @Override
    public ChartPlace place() {
        return place;
    }

    /** The digits do what they do in the game's chart. */
    public void press(int digit) {
        if (digit == 0) {
            goBack();
        } else {
            goInto(digit - 1);
        }
    }

    /** @param bottomOffset what the charts along the lower edge take up */
    public void extract(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight, int bottomOffset, boolean isBesideGamesChart) {
        GpuReport report = report();
        List<GpuReport.Share> shares = report.shares(whole);
        double frame = report.frameMillis();
        double waiting = report.waitingMillis();
        boolean showsWaiting = whole == GpuPart.FRAME && waiting >= LEAST_WAITING;

        int right = Math.max(screenWidth - 10 - (isBesideGamesChart ? GAMES_CHART_WIDTH : 0), 2 * HALF_WIDTH + MARGIN);
        int left = right - 2 * HALF_WIDTH;
        int bottom = screenHeight - bottomOffset - MARGIN;
        int linesTop = bottom - (shares.size() + (showsWaiting ? 1 : 0)) * LINE_HEIGHT;
        int centerY = linesTop - PieElement.HALF_HEIGHT - MARGIN;
        String total = frame == 0.0 ? "measuring" : MILLIS.format(report.millis(whole)) + " ms";
        List<String> title = titleLines(font, right - left - SHARE_COLUMN - font.width(total) - MARGIN);
        int top = centerY - PieElement.HALF_HEIGHT - (title.size() - 1) * LINE_HEIGHT;

        ChartPlace.Panel panel = new ChartPlace.Panel(left - MARGIN, top - MARGIN, right + MARGIN, bottom + MARGIN);
        graphics.fill(panel.left(), panel.top(), panel.right(), panel.bottom(), BACKGROUND);
        Pie pie = Pie.of(shares.stream().mapToDouble(GpuReport.Share::millis).toArray(), shares.stream().mapToDouble(GpuReport.Share::millis).sum());
        PieElement.add(graphics, left + HALF_WIDTH, centerY, pie, shares.stream().map(share -> color(share.name())).toList());
        place = new ChartPlace(path(), graphics.pose().m00(), panel, linesTop, lineNames(shares, showsWaiting), left + HALF_WIDTH, centerY, pie);
        ChartControls.drawHighlight(graphics, this);

        for (int line = 0; line < title.size(); line++) {
            graphics.text(font, title.get(line), left + (line == 0 ? 0 : INDENT), top + line * LINE_HEIGHT, WHITE);
        }
        if (frame > 0.0) {
            drawAtRight(graphics, font, SHARE.format(100.0 * report.millis(whole) / frame) + "%", right, top, WHITE);
        }
        drawAtRight(graphics, font, total, right - SHARE_COLUMN, top, WHITE);

        for (int index = 0; index < shares.size(); index++) {
            GpuReport.Share share = shares.get(index);
            int y = linesTop + index * LINE_HEIGHT;
            int color = color(share.name());
            graphics.text(font, (share.isRest() ? "[?] " : "[" + (index + 1) + "] ") + share.name(), left, y, color);
            drawAtRight(graphics, font, MILLIS.format(share.millis()) + " ms", right - SHARE_COLUMN, y, color);
            drawAtRight(graphics, font, SHARE.format(100.0 * share.millis() / frame) + "%", right, y, color);
        }
        if (showsWaiting) {
            int y = bottom - LINE_HEIGHT;
            graphics.text(font, "not counted: " + GpuPart.WAITING.name(), left, y, GREY);
            drawAtRight(graphics, font, MILLIS.format(waiting) + " ms", right, y, GREY);
        }
    }

    /** With the line about waiting, which is in the list and leads nowhere. */
    private static List<String> lineNames(List<GpuReport.Share> shares, boolean showsWaiting) {
        List<String> names = new ArrayList<>(shares.stream().map(GpuReport.Share::name).toList());
        if (showsWaiting) {
            names.add(GpuPart.WAITING.name());
        }
        return names;
    }

    private static void drawAtRight(GuiGraphicsExtractor graphics, Font font, String text, int right, int y, int color) {
        graphics.text(font, text, right - font.width(text), y, color);
    }

    /** The colour that the game's chart gives an entry of this name, but none that is too dark to read. */
    static int color(String name) {
        if (name.equals(GpuReport.REST)) {
            return GREY;
        }
        int color = new ResultField(name, 0.0, 0.0, 0L).getColor();
        return ARGB.red(ARGB.greyscale(color)) < DARK ? ARGB.average(color, WHITE) : color;
    }

    /** Where the chart is, with a new line before each name that doesn't fit any more. */
    private List<String> titleLines(Font font, int width) {
        List<String> lines = new ArrayList<>();
        String line = whole.whole() == null ? "GPU " : "[0] GPU ";
        String separator = "";
        for (String name : whole.path().split("\\.")) {
            if (!separator.isEmpty() && font.width(line + separator + name) > width) {
                lines.add(line);
                line = "";
            }
            line += separator + name;
            separator = ".";
        }
        lines.add(line);
        return lines;
    }
}
