package com.thenathe.litelights.render.shadow;

import com.thenathe.litelights.render.post.GpuTimer;
import com.thenathe.litelights.render.timing.AbTiming;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CPU and GPU time spent drawing sun shadow map redraws, for benchmarks. Off unless the game runs
 * with {@code -Dlitelights.casterTimings=true} or the A/B timing switches it on, so normal play
 * pays nothing. GPU results are read a few frames late, when the GPU has finished them.
 */
public final class RedrawTimings {
    private static volatile boolean enabled = Boolean.getBoolean("litelights.casterTimings");

    private static final GpuTimer TIMER = new GpuTimer(1);
    private static final GpuTimer.Results ADD_GPU = (section, millis, frame) -> addGpu(millis, frame);
    private static long cpuStartNanos;
    private static boolean started;

    private static long frames;
    private static long sections;
    private static long draws;
    private static long quads;
    private static double cpuMillis;
    private static double gpuMillis;
    private static long gpuSamples;

    private RedrawTimings() {
    }

    static void begin() {
        if (!enabled) {
            return;
        }
        TIMER.nextFrame(ADD_GPU);
        TIMER.begin(0);
        started = true;
        cpuStartNanos = System.nanoTime();
    }

    /** @param drawCount calls to the graphics driver that drew something, each with one section or many */
    static void end(int sectionCount, int drawCount, long quadCount) {
        if (!enabled || !started) {
            return;
        }
        double millis = (System.nanoTime() - cpuStartNanos) / 1.0e6;
        synchronized (RedrawTimings.class) {
            cpuMillis += millis;
            frames++;
            sections += sectionCount;
            draws += drawCount;
            quads += quadCount;
        }
        TIMER.end(0);
        started = false;
        AbTiming.markRedrawFrame();
        AbTiming.addCpu("redraw.cpu", millis);
    }

    private static synchronized void addGpu(double millis, long frame) {
        gpuMillis += millis;
        gpuSamples++;
        AbTiming.addGpu("redraw.gpu", frame, millis);
    }

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    public static synchronized void reset() {
        frames = 0;
        sections = 0;
        draws = 0;
        quads = 0;
        cpuMillis = 0.0;
        gpuMillis = 0.0;
        gpuSamples = 0;
    }

    /** Totals since the last reset: frames that drew part of a redraw, sections, draw calls and quads drawn, CPU and GPU time. */
    public static synchronized Map<String, Object> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", enabled);
        result.put("redrawFrames", frames);
        result.put("sectionsDrawn", sections);
        result.put("drawCalls", draws);
        result.put("quadsDrawn", quads);
        result.put("cpuMs", cpuMillis);
        result.put("gpuMs", gpuMillis);
        result.put("gpuFramesRead", gpuSamples);
        return result;
    }
}
