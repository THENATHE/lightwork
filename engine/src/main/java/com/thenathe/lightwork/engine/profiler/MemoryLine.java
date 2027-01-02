package com.thenathe.lightwork.engine.profiler;

import java.util.Locale;

/**
 * What one part has on the graphics card. {@code usedBytes} is how much of it is filled, the same as {@code reservedBytes}
 * for anything that isn't handed out in pieces.
 */
public record MemoryLine(String name, int count, long reservedBytes, long usedBytes) {
    String row(double seconds) {
        return String.format(Locale.ROOT, "%.1f,memory,%s,%d,,,%.2f,%.2f", seconds, name, count, reservedBytes / 1048576.0, usedBytes / 1048576.0);
    }
}
