package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import org.jspecify.annotations.Nullable;

/**
 * Steers the debug charts without the number keys, which change the hotbar as well. In play that is by the keys of
 * {@link ChartKeys}, and only while a chart is shown; the mouse wheel stays the hotbar's. Whenever there is a mouse cursor,
 * with a screen open or by {@link FreeCursor}, the charts take the mouse where they are drawn, which is on top of the screen: a
 * click on an entry or on its slice goes into it, one beside them or with the right button goes back, and the wheel moves the
 * highlight. What is highlighted is what a click goes into.
 */
public final class ChartControls {
    /** In the order in which they are drawn. In a small window the last covers the first. */
    private static final List<SteeredChart> CHARTS = List.of(GamesChart.INSTANCE, GpuChart.INSTANCE);

    private static SteeredChart lastSteered = GamesChart.INSTANCE;
    private static List<SteeredChart> shownBefore = List.of();
    private static double lastMouseX;
    private static double lastMouseY;
    /** Whether the mouse has pointed at something since the wheel or a key picked an entry. */
    private static boolean isPointing;
    /** The chart whose highlight goes by the mouse. */
    private static @Nullable SteeredChart pointedAt;
    /** Buttons whose press went to a chart, so that nobody else hears of the release. */
    private static final Set<Integer> heldButtons = new HashSet<>();

    private ChartControls() {
    }

    /** Called once from the client entrypoint. */
    public static void register() {
        ChartKeys.register();
        ClientTickEvents.END_CLIENT_TICK.register(ChartControls::readKeys);
    }

    private static List<SteeredChart> shown() {
        return ChartRows.CHART_CONTROLS.isActive() ? CHARTS.stream().filter(SteeredChart::isShown).toList() : List.of();
    }

    /** For the debug screen's help. Nothing while there is nothing to steer. */
    public static List<String> help() {
        List<SteeredChart> shown = shown();
        List<String> lines = new ArrayList<>();
        if (!shown.isEmpty()) {
            lines.add(ChartKeys.steeringHelp(shown.size() > 1));
        }
        if (!shown.isEmpty() && Minecraft.getInstance().gui.screen() == null || FreeCursor.isFree()) {
            lines.add(ChartKeys.cursorHelp());
        }
        return lines;
    }

    private static void readKeys(Minecraft client) {
        List<SteeredChart> shown = client.gui.screen() == null ? shown() : List.of();
        if (client.gui.screen() == null) {
            chooseSteered(shown);
        }
        // presses without a chart are dropped, so that none waits for the next one
        whenPressed(ChartKeys.OTHER_CHART, shown, () -> goToOther(shown));
        whenPressed(ChartKeys.NEXT, shown, () -> step(lastSteered, 1));
        whenPressed(ChartKeys.PREVIOUS, shown, () -> step(lastSteered, -1));
        whenPressed(ChartKeys.GO_INTO, shown, () -> goIntoPicked(lastSteered));
        whenPressed(ChartKeys.GO_BACK, shown, () -> goBack(lastSteered));
        while (ChartKeys.FREE_CURSOR.consumeClick()) {
            FreeCursor.toggle();
        }
        FreeCursor.endIfOver();
    }

    /** The keys go to the chart that was opened last, and to the game's if both were at once. */
    private static void chooseSteered(List<SteeredChart> shown) {
        for (SteeredChart chart : shown.reversed()) {
            if (!shownBefore.contains(chart)) {
                steer(chart);
            }
        }
        if (!shown.isEmpty() && !shown.contains(lastSteered)) {
            lastSteered = shown.getFirst();
        }
        shownBefore = shown;
    }

    private static void whenPressed(KeyMapping key, List<SteeredChart> shown, Runnable action) {
        while (key.consumeClick()) {
            if (!shown.isEmpty()) {
                isPointing = false;
                action.run();
            }
        }
    }

    private static void goToOther(List<SteeredChart> shown) {
        if (shown.size() < 2) {
            return;
        }
        steer(shown.get((shown.indexOf(lastSteered) + 1) % shown.size()));
        step(lastSteered, 1);
    }

    /** Only the chart that is steered has a highlight. */
    private static void steer(SteeredChart chart) {
        if (chart != lastSteered) {
            lastSteered.highlight().pick(null);
            lastSteered = chart;
        }
    }

    private static void step(SteeredChart chart, int steps) {
        chart.highlight().step(chart.entries(), steps);
    }

    private static void goIntoPicked(SteeredChart chart) {
        int picked = chart.highlight().indexIn(chart.entries());
        if (picked < 0) {
            step(chart, 1);
        } else {
            goInto(chart, picked);
        }
    }

    /** The first entry is picked inside, so that the same key leads on along the longest. */
    private static void goInto(SteeredChart chart, int entry) {
        List<String> before = chart.entries();
        chart.goInto(entry);
        List<String> entries = chart.entries();
        if (!entries.equals(before)) {
            chart.highlight().pick(entries.isEmpty() ? null : entries.getFirst());
        }
    }

    /** What it came out of is picked, so that going on from there is one press away. */
    private static void goBack(SteeredChart chart) {
        String left = chart.goBack();
        if (left != null) {
            chart.highlight().pick(left);
        }
    }

    /** Whether there is a cursor that can point at the charts. */
    private static boolean hasCursor() {
        Screen screen = Minecraft.getInstance().gui.screen();
        // that screen is the only one that hides the debug screen
        return screen == null ? FreeCursor.isFree() : !(screen instanceof DebugOptionsScreen);
    }

    private static @Nullable SteeredChart chartAtMouse() {
        for (SteeredChart chart : hasCursor() ? shown().reversed() : List.<SteeredChart>of()) {
            if (chart.place().isOver(lastMouseX, lastMouseY)) {
                return chart;
            }
        }
        return null;
    }

    private static void readMouse() {
        Minecraft client = Minecraft.getInstance();
        double x = client.mouseHandler.getScaledXPos(client.getWindow());
        double y = client.mouseHandler.getScaledYPos(client.getWindow());
        isPointing |= x != lastMouseX || y != lastMouseY;
        lastMouseX = x;
        lastMouseY = y;
    }

    /**
     * Called when a button is pressed, before the game or the screen hears of it.
     *
     * @return whether they never do. That is so over a chart, and anywhere while the cursor is free, where the game would take
     *         the mouse back and hit what is in front of the player
     */
    public static boolean press(int button) {
        readMouse();
        SteeredChart chart = chartAtMouse();
        if (chart != null) {
            click(chart, button);
        }
        boolean isTaken = chart != null || FreeCursor.isFree();
        if (isTaken) {
            heldButtons.add(button);
        } else {
            heldButtons.remove(button);
        }
        return isTaken;
    }

    /** Whether the release belongs to a press that {@link #press} took. */
    public static boolean release(int button) {
        return heldButtons.remove(button);
    }

    private static void click(SteeredChart chart, int button) {
        steer(chart);
        String entry = chart.place().entryAt(lastMouseX, lastMouseY);
        if (!chart.place().path().equals(chart.path())) {
            // it went somewhere else since it was drawn, so nobody has seen yet what is there now
            return;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT || button == InputConstants.MOUSE_BUTTON_LEFT && entry == null) {
            chart.goBack();
        } else if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            String picked = chart.highlight().name();
            chart.goInto(isPointing || picked == null ? entry : picked);
        }
        isPointing = true;
    }

    /** Called when the wheel turns. Returns whether that was over a chart, and so nobody else's. */
    public static boolean scroll(double amount) {
        readMouse();
        SteeredChart chart = chartAtMouse();
        if (chart == null) {
            return false;
        }
        if (amount != 0.0) {
            steer(chart);
            step(chart, amount > 0.0 ? -1 : 1);
            isPointing = false;
        }
        return true;
    }

    /** Called where a chart is drawn, below its text. */
    static void drawHighlight(GuiGraphicsExtractor graphics, SteeredChart chart) {
        if (ChartRows.CHART_CONTROLS.isActive()) {
            pickPointedAt(chart);
            chart.highlight().draw(graphics, chart.place());
        }
    }

    /** The highlight of the mouse stays with the mouse, whatever becomes of the entries below it. */
    private static void pickPointedAt(SteeredChart chart) {
        readMouse();
        if (chartAtMouse() == chart) {
            if (isPointing) {
                steer(chart);
                String entry = chart.place().entryAt(lastMouseX, lastMouseY);
                chart.highlight().pick(entry != null && chart.hasInside(entry) ? entry : null);
                pointedAt = chart;
            }
        } else if (pointedAt == chart) {
            chart.highlight().pick(null);
            pointedAt = null;
        }
    }
}
