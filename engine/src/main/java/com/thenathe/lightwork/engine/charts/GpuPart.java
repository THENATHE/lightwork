package com.thenathe.lightwork.engine.charts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Something the graphics card spends time on, and what it is a part of. Each is there once. Render thread only. */
public final class GpuPart {
    /** A label with something in it that changes, as a mod may have, mustn't fill the memory. */
    private static final int MOST_PARTS = 64;

    private static final List<GpuPart> ALL = new ArrayList<>();
    /** Everything between one frame's hand-over to the graphics card and the next. */
    public static final GpuPart FRAME = new GpuPart("frame", null);
    /** The card waits for the monitor to give a picture back. That isn't work, so no part of the frame. */
    public static final GpuPart WAITING = new GpuPart("waiting for the monitor", null);

    private final int index;
    private final String name;
    private final @Nullable GpuPart whole;
    private final Map<String, GpuPart> parts = new LinkedHashMap<>();

    private GpuPart(String name, @Nullable GpuPart whole) {
        this.name = name;
        this.whole = whole;
        index = ALL.size();
        ALL.add(this);
    }

    /** One by its names from the frame down, as in {@code level/terrain/solid}. */
    static GpuPart at(String path) {
        GpuPart part = FRAME;
        for (String name : path.split("/")) {
            part = part.part(name);
        }
        return part;
    }

    static List<GpuPart> all() {
        return ALL;
    }

    /** The part of it by that name, or itself once there are too many. */
    GpuPart part(String name) {
        GpuPart part = parts.get(name);
        if (part == null && parts.size() < MOST_PARTS) {
            part = new GpuPart(name, this);
            parts.put(name, part);
        }
        return part == null ? this : part;
    }

    /** Its place in lists of numbers for every part. */
    int index() {
        return index;
    }

    public String name() {
        return name;
    }

    /** Null for the frame. */
    @Nullable GpuPart whole() {
        return whole;
    }

    Iterable<GpuPart> parts() {
        return parts.values();
    }

    boolean isWithin(GpuPart other) {
        for (GpuPart part = this; part != null; part = part.whole) {
            if (part == other) {
                return true;
            }
        }
        return false;
    }

    /** With dots between the names, as the game's own chart shows where it is. */
    String path() {
        return whole == null ? name : whole.path() + "." + name;
    }

    @Override
    public String toString() {
        return path();
    }
}
