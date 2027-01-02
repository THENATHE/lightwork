package com.thenathe.lightwork.gui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.config.AlwaysOn;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.config.Pages;
import com.thenathe.lightwork.engine.charts.GamesChart;
import com.thenathe.lightwork.engine.charts.GpuBreakdown;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import com.thenathe.lightwork.render.compat.SodiumSupport;
import com.thenathe.lightwork.render.feature.upscale.WorldScale;
import com.thenathe.lightwork.report.FrameStats;
import com.thenathe.lightwork.report.FrameTimes;
import com.thenathe.lightwork.report.ReportText;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The text that "Copy this page", "Copy all" and the key "Copy Lightwork report" put on the clipboard: the rows of
 * one page or of all, how long frames took in the two seconds before, what the game ran with, and for all pages
 * what the graphics card did in a frame. It names nothing of the player, the world, a server or the computer's folders.
 */
public final class SettingsReport {
    private static final double SPAN_SECONDS = 2.0;
    /** The most a copy waits for the graphics card's part, for when few frames come in. */
    private static final long LONGEST_WAIT_NANOS = 1_500_000_000L;
    /** When a setting last changed ({@code System.nanoTime}), and whether one has. */
    private static long changedAt;
    private static boolean hasChanged;
    /** A report that is done but for the graphics card's part. */
    private static @Nullable Unfinished unfinished;

    private record Unfinished(String text, long doneUntil, Runnable whenCopied) {
    }

    private SettingsReport() {
    }

    /** From the registry of settings, whenever one of them changes. */
    static void settingChanged() {
        changedAt = System.nanoTime();
        hasChanged = true;
    }

    /** One page as it is open in the settings screen, which has been open since {@code screenOpenedAt}. */
    public static String ofPage(Component name, PageModel model, long screenOpenedAt) {
        List<String> lines = new ArrayList<>();
        lines.add("Lightwork report: the page " + name.getString());
        lines.add("");
        addPage(lines, name, model, true);
        return finish(lines, screenOpenedAt);
    }

    /** With what is known of the graphics card right now. {@code screenOpenedAt} is 0 when the settings screen isn't open: the key was pressed. */
    public static String ofAllPages(long screenOpenedAt) {
        return rowsOfAllPages(screenOpenedAt) + workOfAFrame();
    }

    /**
     * Copies the report of all pages. While nobody looks at the GPU breakdown it isn't measured, so the copy can come
     * half a second later; the frame times in it are still those before the press.
     */
    public static void copyAll(long screenOpenedAt, Runnable whenCopied) {
        String text = rowsOfAllPages(screenOpenedAt);
        prepare();
        unfinished = new Unfinished(text, System.nanoTime() + LONGEST_WAIT_NANOS, whenCopied);
        finishCopy();
    }

    /** Called when "Copy all" is about to be pressed, so that there is something to copy by then. */
    static void prepare() {
        if (canMeasure()) {
            GpuBreakdown.prepare();
        }
    }

    /** Called once a tick. */
    static void finishCopy() {
        Unfinished report = unfinished;
        if (report != null && (!canMeasure() || GpuBreakdown.isReady() || System.nanoTime() - report.doneUntil > 0)) {
            unfinished = null;
            copy(report.text + workOfAFrame());
            report.whenCopied.run();
        }
    }

    private static boolean canMeasure() {
        return Minecraft.getInstance().level != null && GpuBreakdown.problem() == null;
    }

    /** The graphics card's part and the processor's. */
    private static String workOfAFrame() {
        List<String> lines = new ArrayList<>();
        lines.add("");
        if (Minecraft.getInstance().level == null) {
            lines.add("No world is loaded, so there is nothing to say about the work of a frame.");
        } else {
            if (GpuBreakdown.problem() == null) {
                Window window = Minecraft.getInstance().getWindow();
                String drawnAt = "Window %d x %d pixels, render scale %s".formatted(window.getWidth(), window.getHeight(), renderScale());
                lines.addAll(ReportText.graphicsBlock(GpuBreakdown.report(), drawnAt, !GpuBreakdown.isShown()));
            } else {
                lines.add("The graphics card's work can't be measured: " + GpuBreakdown.problem());
            }
            lines.add("");
            lines.addAll(ReportText.processorBlock(GamesChart.INSTANCE.ownWork()));
        }
        return String.join("\n", lines) + "\n";
    }

    private static String rowsOfAllPages(long screenOpenedAt) {
        BuiltInPages.register();
        List<String> lines = new ArrayList<>();
        lines.add("Lightwork report: all pages");
        for (Pages.PageInfo info : Pages.all()) {
            lines.add("");
            addPage(lines, Component.translatable(info.labelKey()), PageModel.build(info.id()), false);
        }
        lines.add("");
        addWithoutRow(lines, EngineCore.get().rows());
        return finish(lines, screenOpenedAt);
    }

    /** Puts the text on the clipboard. */
    public static void copy(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    /**
     * A row that also stands on another page is listed where it is at home, unless its page is the only one asked
     * for. A section or a sub-heading with no rows to list is left out.
     */
    private static void addPage(List<String> lines, Component name, PageModel model, boolean withMirrors) {
        lines.add("== " + name.getString() + " ==");
        for (PageModel.Section section : model.sections()) {
            String caption = section.caption() == null ? null : "[" + section.caption().getString() + "]";
            String heading = null;
            for (PageModel.Entry entry : section.entries()) {
                if (entry instanceof PageModel.Subheading subheading) {
                    heading = "> " + subheading.caption().getString();
                } else if (entry instanceof PageModel.Setting setting && (withMirrors || !setting.value().isMirror())) {
                    if (caption != null) {
                        lines.add(caption);
                        caption = null;
                    }
                    if (heading != null) {
                        lines.add(heading);
                        heading = null;
                    }
                    lines.add(row(setting.value()));
                }
            }
        }
    }

    /** What no page has a row for, by name only where it doesn't run. */
    static void addWithoutRow(List<String> lines, List<Optimization> optimizations) {
        List<Optimization> alwaysOn = optimizations.stream().filter(Optimization::isAlwaysOn).toList();
        lines.add("== Without a row ==");
        lines.add("%d of %d that are always on are running".formatted(alwaysOn.stream().filter(Optimization::isActive).count(), alwaysOn.size()));
        for (Optimization optimization : optimizations) {
            boolean isSwitchedOff = optimization.row() != null && !optimization.row().isActive();
            if (!optimization.hasRow() && !optimization.isActive() && !isSwitchedOff) {
                lines.add(optimization.id() + ": " + optimization.status().describe());
            }
        }
        for (AlwaysOn part : AlwaysOn.values()) {
            if (!part.isOn()) {
                lines.add(part.id() + ": turned off with " + AlwaysOn.OFF_PROPERTY);
            }
        }
    }

    private static String row(RowValue value) {
        String shown = value.kind() == RowValue.Kind.TEXT ? value.text() : ShownValue.of(value).full().getString();
        return ReportText.row(value.label().getString(), value.id(), shown, value.tracked() && value.changed(), notes(value));
    }

    /** Why a row isn't on its page, or can't be used there. */
    private static List<String> notes(RowValue value) {
        if (!value.shown()) {
            return List.of("hidden");
        }
        if (value.needsMissingMod()) {
            return List.of("hidden: its mod isn't installed");
        }
        if (value.locked()) {
            return List.of("off the page: " + value.lockedTag().getString());
        }
        if (!value.active() || !value.editable()) {
            return List.of("can't be changed now");
        }
        return List.of();
    }

    private static String finish(List<String> lines, long screenOpenedAt) {
        lines.add("");
        lines.add("*: not the default");
        lines.add("");
        FrameTimes.Sample played = FrameTimes.get().last((long) (SPAN_SECONDS * 1e9));
        long now = System.nanoTime();
        boolean isInScreen = screenOpenedAt != 0;
        String lastChange = ReportText.lastChange(hasChanged ? (now - changedAt) / 1e9 : -1.0, isInScreen ? (now - screenOpenedAt) / 1e9 : -1.0);
        lines.addAll(ReportText.frameBlock(played.nanos(), SPAN_SECONDS, isInScreen ? "Lightwork's settings screen over the world" : "the world", lastChange));
        lines.add("");
        addContext(lines, played.nanos());
        return String.join("\n", lines) + "\n";
    }

    private static void addContext(List<String> lines, long[] played) {
        Minecraft minecraft = Minecraft.getInstance();
        Options options = minecraft.options;
        Window window = minecraft.getWindow();
        lines.add("== What it ran with ==");
        lines.add("Lightwork: " + FabricLoader.getInstance().getModContainer(LightworkClient.MOD_ID)
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
        lines.add("Window: %d x %d pixels".formatted(window.getWidth(), window.getHeight()));
        lines.add("Render scale: " + renderScale());
        lines.add("Render distance: %d chunks (%d in effect), simulation distance %d".formatted(
            options.renderDistance().get(), options.getEffectiveRenderDistance(), options.simulationDistance().get()));

        int limit = options.framerateLimit().get() < Options.UNLIMITED_FRAMERATE_CUTOFF ? options.framerateLimit().get() : 0;
        boolean hasVsync = options.enableVsync().get();
        double refreshRate = window.findBestMonitor() == null ? 0.0 : window.findBestMonitor().currentMode().getRefreshRate();
        lines.add("Frame rate limit: %s, vsync %s%s".formatted(limit == 0 ? "none" : String.valueOf(limit), hasVsync ? "on" : "off",
            refreshRate > 0 ? ", display at %s Hz".formatted(ReportText.number(refreshRate, 0)) : ""));
        if (FrameStats.isEnough(played)) {
            lines.add("Frame rate at its limit: " + ReportText.atLimit(FrameStats.of(played).framesPerSecond(), limit, hasVsync, refreshRate));
        }

        lines.add("Lighting mode: " + ShownValue.of(RowValue.of(LightworkOptions.LIGHTING_MODE)).full().getString());
        if (SafeStart.isOn()) {
            lines.add("Safe start: yes, so the lighting mode is Vanilla whatever is set");
        }
        lines.add("Sodium: " + SodiumSupport.version().map(version -> "yes, " + version.getFriendlyString()).orElse("no"));
        DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
        lines.add("Graphics: %s, %s (%s), driver %s".formatted(device.backendName(), device.name(), device.vendorName(), device.driverInfo()));
    }

    private static String renderScale() {
        // what the last level was drawn at, which a row that has just changed may not say yet
        WorldScale.Drawn drawn = WorldScale.get().lastLevel();
        if (drawn == null) {
            return "100 % (no upscaling)";
        }
        String upscaling = ShownValue.of(RowValue.of(LightworkOptions.UPSCALING)).full().getString();
        if (drawn.width() == drawn.windowWidth() && drawn.height() == drawn.windowHeight()) {
            return "100 %%, anti-aliased by %s".formatted(upscaling);
        }
        return "%d %% of the window a side (%d by %d), upscaled with %s".formatted(Math.round(100.0f * drawn.width() / drawn.windowWidth()),
            drawn.width(), drawn.height(), upscaling);
    }
}
