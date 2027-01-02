package com.thenathe.lightwork.engine.entity;

import net.minecraft.client.renderer.texture.DynamicAtlasTree;
import net.minecraft.client.renderer.texture.DynamicAtlasTreeSlot;
import org.jspecify.annotations.Nullable;

/** Which parts of a square sheet are taken. Every texture has {@value #EDGE} pixel around it for a copy of its edge. */
final class SheetLayout {
    static final int EDGE = 1;
    static final int SMALLEST = 1024;
    static final int LARGEST = 4096;
    /** A texture that is larger than this would push out many others. */
    static final int LARGEST_TEXTURE = 1024;

    /** In pixels, without the edge. */
    record Place(int x, int y, int width, int height) {
        TextureArea areaOn(int size) {
            return new TextureArea((float) x / size, (float) width / size, (float) y / size, (float) height / size);
        }
    }

    private final int size;
    private final DynamicAtlasTree free;
    private boolean isFull;

    SheetLayout(int size) {
        this.size = size;
        free = new DynamicAtlasTree(0, 0, size, size);
    }

    int size() {
        return size;
    }

    /** Whether something didn't fit. */
    boolean isFull() {
        return isFull;
    }

    static boolean isSmallEnough(int width, int height) {
        return Math.max(width, height) <= LARGEST_TEXTURE;
    }

    @Nullable Place add(int width, int height) {
        DynamicAtlasTreeSlot slot = free.insert(width + 2 * EDGE, height + 2 * EDGE, 0);
        if (slot == null) {
            isFull = true;
            return null;
        }
        return new Place(slot.x() + EDGE, slot.y() + EDGE, width, height);
    }

    /** What to start over with when this is full. The largest stays as it is, and what doesn't fit keeps its own texture. */
    int nextSize() {
        return isFull ? Math.min(size * 2, LARGEST) : size;
    }
}
