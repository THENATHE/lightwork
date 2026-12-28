package com.thenathe.litelights.render.feature.farterrain.land;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryUtil;

/**
 * One frame's draws, per quad page, in the form {@code multiDrawIndexed} takes: first index, index
 * count and base vertex. Every draw starts at the first of the game's own quad indices (four
 * vertices and six indices a quad) and names its first quad by the base vertex, so the indices
 * need only reach as far as the longest draw. Reused every frame; the buffers grow and are never
 * made again per frame. Tiles are added nearest first, so each page's draws are in that order, and
 * the pages are drawn by their nearest tile ({@link #order}): what lies behind is then mostly
 * hidden already and costs no shading. Render thread only.
 */
final class FarDrawList implements AutoCloseable {
    static final int VERTICES_PER_QUAD = 4;
    static final int INDICES_PER_QUAD = 6;
    static final int INTS_PER_DRAW = 3;

    static final class PageDraws {
        IntBuffer commands = MemoryUtil.memAllocInt(256 * INTS_PER_DRAW);
        int draws;
        long quads;

        void add(int firstQuad, int quadCount) {
            if (draws * INTS_PER_DRAW == commands.capacity()) {
                commands = MemoryUtil.memRealloc(commands, draws * INTS_PER_DRAW * 2);
            }
            commands.put(draws * INTS_PER_DRAW, 0);
            commands.put(draws * INTS_PER_DRAW + 1, quadCount * INDICES_PER_QUAD);
            commands.put(draws * INTS_PER_DRAW + 2, firstQuad * VERTICES_PER_QUAD);
            draws++;
            quads += quadCount;
        }

        void free() {
            MemoryUtil.memFree(commands);
        }
    }

    private final List<PageDraws> pages = new ArrayList<>();
    private final IntArrayList order = new IntArrayList();
    private int longestDraw;

    void clear() {
        order.clear();
        longestDraw = 0;
        for (PageDraws page : pages) {
            page.draws = 0;
            page.quads = 0;
        }
    }

    void add(int page, int firstQuad, int quadCount) {
        while (pages.size() <= page) {
            pages.add(new PageDraws());
        }
        PageDraws draws = pages.get(page);
        if (draws.draws == 0) {
            order.add(page);
        }
        draws.add(firstQuad, quadCount);
        longestDraw = Math.max(longestDraw, quadCount);
    }

    /** The pages with draws, by index, the one with the nearest tile first. */
    IntList order() {
        return order;
    }

    PageDraws page(int index) {
        return pages.get(index);
    }

    /** How many indices the longest draw reads. */
    int mostIndices() {
        return longestDraw * INDICES_PER_QUAD;
    }

    int draws() {
        int total = 0;
        for (PageDraws page : pages) {
            total += page.draws;
        }
        return total;
    }

    long quads() {
        long total = 0;
        for (PageDraws page : pages) {
            total += page.quads;
        }
        return total;
    }

    boolean isEmpty() {
        return draws() == 0;
    }

    @Override
    public void close() {
        for (PageDraws page : pages) {
            page.free();
        }
        pages.clear();
        order.clear();
    }
}
