package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.typho.vibrancy.util.ShadowMap;
import org.jspecify.annotations.Nullable;

/**
 * The shadow maps of many lights in a few textures, so that a shader can have all of them at hand. There is a fixed number of
 * textures, each of a size of its own, and one is only created once those before it are full. None ever has to grow, which
 * would mean drawing everything in it again.
 */
public final class ShadowMapPages implements AutoCloseable {
    private final boolean hasColor;
    private final String name;
    private final ShadowMapSlots slots = new ShadowMapSlots();
    private final @Nullable ShadowMap[] pages = new ShadowMap[ShadowMapSlots.PAGES];

    public ShadowMapPages(boolean hasColor, String name) {
        this.hasColor = hasColor;
        this.name = name;
    }

    /** Room for the six views of a light, with whatever was in it before. Null if every page is full. */
    public ShadowMapSlots.@Nullable Slot acquire() {
        ShadowMapSlots.Slot slot = slots.acquire(RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSize());

        if (slot != null && pages[slot.page()] == null) {
            int columns = ShadowMapSlots.columns(slot.page());
            int rows = ShadowMapSlots.rows(slot.page());
            pages[slot.page()] = new ShadowMap(columns * CubeShadowProjection.MAP_WIDTH, rows * CubeShadowProjection.FACE_SIZE, hasColor, name);
        }

        return slot;
    }

    public void release(ShadowMapSlots.Slot slot) {
        slots.release(slot);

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

    /** Clears one slot and draws into it. Viewports are relative to the page. */
    public void update(ShadowMapSlots.Slot slot, Supplier<String> label, Consumer<RenderPass> draw) {
        page(slot).update(label, slot.area(), draw);
    }

    public int getUsed() {
        return slots.getUsed();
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
