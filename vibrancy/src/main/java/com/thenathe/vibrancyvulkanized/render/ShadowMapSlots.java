package com.thenathe.vibrancyvulkanized.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.BitSet;
import org.jspecify.annotations.Nullable;

/** Which places in {@link ShadowMapPages} are taken. */
public final class ShadowMapSlots {
    /** Same as in {@code shadow_map_pages.glsl}. */
    public static final int PAGES = 8;

    // Together a few more than twice the most lights that can be set, which is how many of them keep their maps. Small ones
    // come first, so that a single torch doesn't take a hundred megabytes.
    private static final int[] COLUMNS = {2, 4, 4, 8, 8, 8, 8, 8};
    private static final int[] ROWS = {16, 24, 32, 32, 32, 32, 64, 80};

    /** How many other places have to be free before an empty page goes, so that one light more or less can't make it come and go. */
    private static final int SPARE = 16;

    private final BitSet[] taken = new BitSet[PAGES];
    private final int[] capacities = new int[PAGES];

    /** The place of one light, counted in lights from the corner of a page. */
    public record Slot(int page, int column, int row) {
        public int x() {
            return column * CubeShadowProjection.MAP_WIDTH;
        }

        public int y() {
            return row * CubeShadowProjection.FACE_SIZE;
        }

        public RenderPass.RenderArea area() {
            return new RenderPass.RenderArea(x(), y(), CubeShadowProjection.MAP_WIDTH, CubeShadowProjection.FACE_SIZE);
        }

        /** All of it in 14 bits, as {@code shadow_map.glsl} takes it apart. */
        public int packed() {
            return page | column << 3 | row << 7;
        }
    }

    public static int columns(int page) {
        return COLUMNS[page];
    }

    public static int rows(int page) {
        return ROWS[page];
    }

    /** A page with no more than this share of its places taken is worth emptying. */
    private static final int NEARLY_EMPTY = 8;

    /**
     * The largest page that only has a few lights left while the others have room for those and more, so that it can be closed
     * once they have moved. -1 if there is none.
     */
    public int pageToEmpty() {
        for (int page = PAGES - 1; page >= 0; page--) {
            if (taken[page] == null || taken[page].isEmpty() || taken[page].cardinality() * NEARLY_EMPTY > capacities[page]) {
                continue;
            }

            // the smaller ones only, or two pages could go on passing their lights to each other
            if (freeOutside(page, page) >= taken[page].cardinality() + SPARE) {
                return page;
            }
        }

        return -1;
    }

    /** Room in a page that is open already and smaller than {@code page}, or null. */
    public @Nullable Slot acquireBelow(int page) {
        for (int other = 0; other < page; other++) {
            if (taken[other] != null && taken[other].cardinality() < capacities[other]) {
                return take(other);
            }
        }

        return null;
    }

    /** The free places in the first {@code count} pages, without those in {@code page}. */
    private int freeOutside(int page, int count) {
        int free = 0;

        for (int other = 0; other < count; other++) {
            if (other != page && taken[other] != null) {
                free += capacities[other] - taken[other].cardinality();
            }
        }

        return free;
    }

    /** {@code maxTextureSize} is what the device can do, pages that are larger are left out. */
    public @Nullable Slot acquire(int maxTextureSize) {
        for (int page = 0; page < PAGES; page++) {
            if (taken[page] != null && taken[page].cardinality() < capacities[page]) {
                return take(page);
            }
        }

        for (int page = 0; page < PAGES; page++) {
            if (taken[page] == null && COLUMNS[page] * CubeShadowProjection.MAP_WIDTH <= maxTextureSize && ROWS[page] * CubeShadowProjection.FACE_SIZE <= maxTextureSize) {
                taken[page] = new BitSet();
                capacities[page] = COLUMNS[page] * ROWS[page];
                return take(page);
            }
        }

        return null;
    }

    private Slot take(int page) {
        int index = taken[page].nextClearBit(0);
        taken[page].set(index);
        return new Slot(page, index % COLUMNS[page], index / COLUMNS[page]);
    }

    public void release(Slot slot) {
        taken[slot.page].clear(slot.row * COLUMNS[slot.page] + slot.column);
    }

    /** Whether nothing is in a page and there is enough room without it. */
    public boolean canClose(int page) {
        if (taken[page] == null || !taken[page].isEmpty()) {
            return false;
        }

        return freeOutside(page, PAGES) >= SPARE;
    }

    /** Forgets a page and everything in it. */
    public void close(int page) {
        taken[page] = null;
        capacities[page] = 0;
    }

    public int getUsed() {
        int used = 0;

        for (BitSet page : taken) {
            used += page == null ? 0 : page.cardinality();
        }

        return used;
    }
}
