package com.thenathe.lightwork.engine.charts;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.StandDown;

/** What there is around the game's debug charts: one for the graphics card, other ways to steer them, and drawing them for less. */
public final class ChartRows {
    /** Its hooks are there while it is off, each a look at one field, so that it can be turned on in play. */
    public static final Optimization GPU_BREAKDOWN = Optimization.onOff("profiler.gpu_breakdown", false)
            .in(OptimizationGroup.TOOLS)
            .mixins("charts.PassStampsMixin", "charts.GroupStampsMixin", "charts.FrameStampsMixin", "charts.LevelStampsMixin", "charts.ScreenStampsMixin",
                    "charts.GpuChartMixin", "charts.GpuChartKeyMixin")
            .readyWhileOff()
            .build();
    /** Arrow keys, and the mouse whenever there is a cursor. */
    public static final Optimization CHART_CONTROLS = Optimization.onOff("profiler.chart_controls", true)
            .in(OptimizationGroup.TOOLS)
            .mixins("charts.SteeredPieMixin", "charts.ChartHelpMixin", "charts.ChartMouseMixin", "charts.FreeCursorMixin")
            .readyWhileOff()
            .build();
    /** BetterF3 draws a debug screen of its own. */
    public static final Optimization LIGHTER_CHARTS = Optimization.onOff("profiler.lighter_charts", true)
            .in(OptimizationGroup.TOOLS)
            .givesWay(StandDown.to("betterf3", "BetterF3"))
            .mixins("charts.DebugPictureMixin", "charts.PictureTargetMixin", "charts.PictureFrameMixin", "charts.ChartBarsMixin", "charts.TickBarsMixin",
                    "charts.ChartTimesMixin", "charts.ProfilerPathsMixin")
            .readyWhileOff()
            .build();
    /** Lightwork's own work under its own names in the game's profiler chart. */
    public static final Optimization WORK_NAMES = Optimization.onOff("profiler.work_names", true)
            .in(OptimizationGroup.TOOLS)
            .build();

    private ChartRows() {
    }

    public static void register(EngineCore core) {
        core.register(GPU_BREAKDOWN, CHART_CONTROLS, LIGHTER_CHARTS, WORK_NAMES);
    }

    /** Called once the graphics device is known. */
    public static void useBackend(boolean isVulkan) {
        if (!isVulkan) {
            GPU_BREAKDOWN.setUnavailable("only on Vulkan");
            LIGHTER_CHARTS.setUnavailable("only on Vulkan");
        }
    }
}
