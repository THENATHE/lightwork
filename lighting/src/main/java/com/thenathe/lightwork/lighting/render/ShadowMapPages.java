package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thenathe.lightwork.api.GraphicsMemoryUse;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import org.jspecify.annotations.Nullable;

/**
 * The shadow maps of many lights in a few textures, so that a shader can have all of them at hand. There is a fixed number of
 * textures, each of a size of its own, and one is only created once those before it are full. None ever has to grow, which
 * would mean drawing everything in it again.
 */
public final class ShadowMapPages implements AutoCloseable {
    /** How long the last page stays without a light in any of them. */
    private static final long UNUSED_NANOS = 10_000_000_000L;

    private final boolean hasColor;
    private final String name;
    private final ShadowMapSlots slots = new ShadowMapSlots();
    private long unusedSince = System.nanoTime();
    private final @Nullable ShadowMap[] pages = new ShadowMap[ShadowMapSlots.PAGES];

    public ShadowMapPages(boolean hasColor, String name) {
        this.hasColor = hasColor;
        this.name = name;
        GraphicsMemoryUse.report(name, this::usedBytes);
    }

    /** Room for the six views of a light, with whatever was in it before. Null if every page is full. */
    public ShadowMapSlots.@Nullable Slot acquire() {
        ShadowMapSlots.Slot slot = slots.acquire(RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSize());

        if (slot != null && pages[slot.page()] == null) {
            int columns = ShadowMapSlots.columns(slot.page());
            int rows = ShadowMapSlots.rows(slot.page());
            pages[slot.page()] = new ShadowMap(columns * CubeShadowProjection.MAP_WIDTH, rows * CubeShadowProjection.FACE_SIZE, hasColor, true, name);
        }

        return slot;
    }

    public void release(ShadowMapSlots.Slot slot) {
        slots.release(slot);
        closeEmptyPages();
    }

    /** See {@link ShadowMapSlots#pageToEmpty}. */
    public int pageToEmpty() {
        return slots.pageToEmpty();
    }

    /** Room for a light that leaves {@code page}, in one of the smaller ones. */
    public ShadowMapSlots.@Nullable Slot acquireBelow(int page) {
        return slots.acquireBelow(page);
    }

    /** Once in a while, as a page can also be left empty without a light being released after it. */
    public void closeUnused(long nanos) {
        closeEmptyPages();

        if (getUsed() != 0) {
            unusedSince = nanos;
        } else if (nanos - unusedSince >= UNUSED_NANOS) {
            close();
        }
    }

    private void closeEmptyPages() {
        for (int page = 0; page < pages.length; page++) {
            if (pages[page] != null && slots.canClose(page)) {
                closePage(page);
            }
        }
    }

    /** The texture that a slot is in. */
    public ShadowMap page(ShadowMapSlots.Slot slot) {
        return pages[slot.page()];
    }

    /** What to bind for a page, whether there is one or not. */
    public ShadowMap pageOrEmpty(int page) {
        ShadowMap map = pages[page];
        return map == null ? ShadowMap.getEmpty() : map;
    }

    public boolean hasColor() {
        return hasColor;
    }

    public int getUsed() {
        return slots.getUsed();
    }

    /** What the maps in use take of the pages, for the profiler. */
    private long usedBytes() {
        long texels = (long) getUsed() * CubeShadowProjection.MAP_WIDTH * CubeShadowProjection.FACE_SIZE;
        // two bytes of depth, and four of colour
        return texels * (hasColor ? 6 : 2);
    }

    private void closePage(int page) {
        pages[page].close();
        pages[page] = null;
        slots.close(page);
    }

    @Override
    public void close() {
        for (int page = 0; page < pages.length; page++) {
            if (pages[page] != null) {
                closePage(page);
            }
        }
    }
}
