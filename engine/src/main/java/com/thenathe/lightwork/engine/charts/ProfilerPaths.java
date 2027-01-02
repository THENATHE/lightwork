package com.thenathe.lightwork.engine.charts;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.HashMap;
import java.util.Map;

/**
 * The paths of a profiler by what they are put together from. The game puts each together again whenever a section begins,
 * hundreds of times a frame, and as they are new every time looks through all of their letters to find the time that belongs
 * to them. One for each profiler, and so for one thread.
 */
public final class ProfilerPaths {
    /** A section with something in its name that changes mustn't fill the memory. */
    private static final int MOST_PATHS = 4096;
    /** The game puts it between the names of a path. */
    private static final char SEPARATOR = '\u001e';
    private static final Counter KEPT = Counter.of("profiler.lighter_charts.paths_kept");

    private final Map<String, Map<String, String>> paths = new HashMap<>();
    private int count;

    /** @param around the path that the section is in, empty for the first */
    public String of(String around, String name) {
        Map<String, String> inside = paths.get(around);
        String path = inside == null ? null : inside.get(name);
        if (path != null) {
            KEPT.add();
            return path;
        }
        if (++count > MOST_PATHS) {
            paths.clear();
            count = 1;
        }
        path = around.isEmpty() ? name : around + SEPARATOR + name;
        paths.computeIfAbsent(around, key -> new HashMap<>()).put(name, path);
        return path;
    }
}
