package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Holds the light grids of many sections in ordinary 2D textures, with how much the light flickers in the alpha channel, as
 * the game's rendering API has no 3D ones. A tile is one grid with its layers laid out in rows of {@link SubtleLightGrid#LAYERS_PER_ROW}.
 */
public final class SubtleLightAtlas {
    private static final int TILE_WIDTH = SubtleLightGrid.WIDTH;
    private static final int TILE_HEIGHT = SubtleLightGrid.HEIGHT;
    // large enough for all 256 sections of one of Sodium's regions
    private static final int PAGE_WIDTH = 1024;
    private static final int PAGE_HEIGHT = 2048;
    private static final int COLUMNS = PAGE_WIDTH / TILE_WIDTH;
    private static final int TILES_PER_PAGE = COLUMNS * (PAGE_HEIGHT / TILE_HEIGHT);

    private static final List<Page> pages = new ArrayList<>();
    private static int pagesMade;

    private SubtleLightAtlas() {
    }

    public static int getPageCount() {
        return pages.size();
    }

    /** On the page {@code preferred} if there is room left. */
    public static Tile allocate(@Nullable Page preferred) {
        Page page = preferred != null && !preferred.isClosed && !preferred.free.isEmpty() ? preferred : findPage();
        return new Tile(page, page.free.removeFirst());
    }

    /** The one with the most room, so that what comes next has a good chance to fit beside it. */
    private static Page findPage() {
        Page emptiest = null;

        for (Page page : pages) {
            if (emptiest == null || page.free.size() > emptiest.free.size()) {
                emptiest = page;
            }
        }

        if (emptiest != null && !emptiest.free.isEmpty()) {
            return emptiest;
        }

        Page page = new Page();
        pages.add(page);
        return page;
    }

    public static void free(Tile tile) {
        tile.page.free.addFirst(tile.index);

        if (tile.page.free.size() == TILES_PER_PAGE) {
            pages.remove(tile.page);
            tile.page.close();
        }
    }

    public static void close() {
        pages.forEach(Page::close);
        pages.clear();
    }

    public static final class Page implements AutoCloseable {
        /** Goes up with every page, to sort by. */
        public final int number = pagesMade++;
        private final GpuTexture texture = RenderSystem.getDevice().createTexture(
                "Subtle light atlas",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.RGBA8_UNORM,
                PAGE_WIDTH,
                PAGE_HEIGHT,
                1,
                1);
        private final GpuTextureView view = RenderSystem.getDevice().createTextureView(texture);
        /** The numbers of the tiles that nothing uses. */
        private final ArrayDeque<Integer> free = new ArrayDeque<>(TILES_PER_PAGE);
        private boolean isClosed;

        private Page() {
            for (int index = 0; index < TILES_PER_PAGE; index++) {
                free.add(index);
            }
        }

        public GpuTextureView getView() {
            return view;
        }

        private void write(ByteBuffer data, Tile tile) {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, 0, 0, tile.getX(), tile.getY(), TILE_WIDTH, TILE_HEIGHT);
        }

        @Override
        public void close() {
            isClosed = true;
            view.close();
            texture.close();
        }
    }

    public static final class Tile {
        public final Page page;
        private final int index;

        private Tile(Page page, int index) {
            this.page = page;
            this.index = index;
        }

        public int getX() {
            return index % COLUMNS * TILE_WIDTH;
        }

        public int getY() {
            return index / COLUMNS * TILE_HEIGHT;
        }

        public void write(SubtleLightGrid grid) {
            page.write(grid.getData(), this);
        }
    }
}
