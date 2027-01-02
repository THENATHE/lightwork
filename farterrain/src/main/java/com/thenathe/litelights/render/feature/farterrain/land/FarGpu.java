package com.thenathe.litelights.render.feature.farterrain.land;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.TlsfAllocator;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.thenathe.litelights.api.GraphicsMemoryUse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Far terrain's video memory: the quads in pages of {@link #PAGE_BYTES} (each a texel buffer, split
 * with Minecraft's own TLSF allocator), the node table (each tile mesh's origin and level, which
 * its quads point at) and the appearance table (each appearance's sprite in the block atlas).
 * Nothing exists until the first mesh arrives. A freed range or node is handed out again only
 * {@link #REUSE_DELAY_FRAMES} frames later, so no frame still on the GPU reads it while it is
 * rewritten. A page left empty for {@link #EMPTY_PAGE_NANOS} gives its memory back, and a page
 * nearly empty is emptied by moving its meshes to the others ({@link #pageToEmpty}). Render thread
 * only.
 */
final class FarGpu implements AutoCloseable {
    /** 2 million quads a page: well inside every driver's texel buffer limit. */
    static final long PAGE_BYTES = 32L << 20;
    static final int NODE_CAPACITY = 1 << 16;
    static final int APPEARANCE_CAPACITY = 1 << 16;
    private static final int REUSE_DELAY_FRAMES = 4;
    /** An empty page is kept this long, as land coming and going would open it again. */
    private static final long EMPTY_PAGE_NANOS = 10_000_000_000L;
    /** A page holding less than this share of itself is emptied, if the others have room for it twice over. */
    private static final int NEARLY_EMPTY = 4;

    private static final String QUADS_LABEL = "LiteLights far terrain quads";

    static final class Page extends TlsfAllocator.Heap {
        final GpuBuffer buffer;
        final TlsfAllocator allocator;
        final int index;
        /** The bytes handed out and not free again yet, and since when there have been none. */
        long usedBytes;
        long emptySince;

        Page(GpuBuffer buffer, int index) {
            super(buffer.size());
            this.buffer = buffer;
            this.allocator = new TlsfAllocator(this);
            this.index = index;
        }
    }

    /** Where one mesh's quads are. */
    record Slot(Page page, TlsfAllocator.Allocation allocation, int quads, int node) {
        int firstQuad() {
            return (int) (allocation.getOffsetFromHeap() / FarQuad.BYTES);
        }
    }

    /** A range to free, and its node, or -1 when its mesh was only moved and keeps the node. */
    private record PendingFree(Slot slot, int node, long freeAtFrame) {
    }

    /** By {@link Page#index}, which the draws are kept by; null where a page gave its memory back. */
    private final List<@Nullable Page> pages = new ArrayList<>();
    private final ArrayDeque<Integer> freeNodes = new ArrayDeque<>();
    private final ArrayDeque<PendingFree> pendingFrees = new ArrayDeque<>();
    private final NodeTable nodeTable = new NodeTable(NODE_CAPACITY);
    private @Nullable GpuBuffer nodes;
    private @Nullable GpuBuffer appearanceTable;
    private int nextNode;
    private long frame;
    private long usedBytes;
    private int appearanceRevision = -1;
    private int atlasGeneration = -1;
    private int appearanceCount;
    private final LongSupplier used = this::usedBytes;
    private final FrameWork frameWork;

    FarGpu(FrameWork frameWork) {
        this.frameWork = frameWork;
        GraphicsMemoryUse.report(QUADS_LABEL, used);
    }

    /** Room for a mesh of this many quads within the budget, or null if there is none. */
    @Nullable Slot allocate(int quads, long budgetBytes) {
        int node = takeNode();
        if (node < 0) {
            return null;
        }
        Slot slot = allocateIn(null, quads, node);
        if (slot == null && openPage((long) quads * FarQuad.BYTES, budgetBytes)) {
            slot = allocateIn(null, quads, node);
        }
        if (slot == null) {
            freeNodes.addFirst(node);
        }
        return slot;
    }

    /** Room in the first page that has it, so the last ones empty first; none in {@code except}. */
    private @Nullable Slot allocateIn(@Nullable Page except, int quads, int node) {
        long bytes = (long) quads * FarQuad.BYTES;
        for (Page page : pages) {
            if (page == null || page == except) {
                continue;
            }
            TlsfAllocator.Allocation allocation = page.allocator.allocate(bytes, FarQuad.BYTES);
            if (allocation != null) {
                page.usedBytes += bytes;
                usedBytes += bytes;
                return new Slot(page, allocation, quads, node);
            }
        }
        return null;
    }

    /** A page more, if the budget has room: it counts the pages alone, or the two tables would cost a whole page. */
    private boolean openPage(long meshBytes, long budgetBytes) {
        long pageBytes = Math.max(PAGE_BYTES, meshBytes + meshBytes / 4 + 4096);
        if (pageBytes() + pageBytes > budgetBytes) {
            return false;
        }
        long started = frameWork.begin();
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> QUADS_LABEL,
            GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, pageBytes);
        frameWork.note(FrameWork.Part.PAGE_OPENED, started);
        int index = pages.indexOf(null);
        if (index < 0) {
            index = pages.size();
            pages.add(null);
        }
        pages.set(index, new Page(buffer, index));
        return true;
    }

    /**
     * The page to empty so its memory can be given back: the one holding least, if that is under
     * a quarter of it and the other pages have twice as much room. Null when there is none.
     */
    @Nullable Page pageToEmpty() {
        Page least = null;
        long room = 0;
        for (Page page : pages) {
            if (page == null) {
                continue;
            }
            room += page.buffer.size() - page.usedBytes;
            if (page.usedBytes > 0 && (least == null || page.usedBytes < least.usedBytes)) {
                least = page;
            }
        }
        if (least == null || least.usedBytes * NEARLY_EMPTY > least.buffer.size()) {
            return null;
        }
        long roomElsewhere = room - (least.buffer.size() - least.usedBytes);
        return roomElsewhere >= least.usedBytes * 2 ? least : null;
    }

    /** Moves a mesh to another page, keeping its node; null when none has room. The old range is freed a few frames later. */
    @Nullable Slot move(Slot from) {
        Slot to = allocateIn(from.page(), from.quads(), from.node());
        if (to == null) {
            return null;
        }
        long bytes = (long) from.quads() * FarQuad.BYTES;
        RenderSystem.getDevice().createCommandEncoder().copyToBuffer(from.page().buffer.slice(from.allocation().getOffsetFromHeap(), bytes),
            to.page().buffer.slice(to.allocation().getOffsetFromHeap(), bytes));
        usedBytes -= bytes;
        pendingFrees.add(new PendingFree(from, -1, frame + REUSE_DELAY_FRAMES));
        return to;
    }

    /** Gives back the pages empty for {@link #EMPTY_PAGE_NANOS}. */
    void closeEmptyPages(long now) {
        for (int index = 0; index < pages.size(); index++) {
            Page page = pages.get(index);
            if (page == null) {
                continue;
            }
            if (page.usedBytes != 0) {
                page.emptySince = 0;
            } else if (page.emptySince == 0) {
                page.emptySince = now;
            } else if (now - page.emptySince >= EMPTY_PAGE_NANOS) {
                page.buffer.close();
                pages.set(index, null);
            }
        }
    }

    private int takeNode() {
        if (!freeNodes.isEmpty()) {
            return freeNodes.pollFirst();
        }
        return nextNode < NODE_CAPACITY ? nextNode++ : -1;
    }

    /** Writes a mesh's quads, pointed at its node, and the node: the tile's origin in blocks and its level. */
    void upload(Slot slot, int[] quads, int originX, int originY, int originZ, int level) {
        for (int offset = 0; offset < quads.length; offset += FarQuad.INTS) {
            FarQuad.setNode(quads, offset, slot.node());
        }
        int bytes = quads.length * 4;
        ByteBuffer data = MemoryUtil.memAlloc(bytes).order(ByteOrder.nativeOrder());
        try {
            data.asIntBuffer().put(quads);
            data.limit(bytes);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(slot.page().buffer.slice(slot.allocation().getOffsetFromHeap(), bytes), data);
        } finally {
            MemoryUtil.memFree(data);
        }
        writeNode(slot.node(), originX, originY, originZ, level);
    }

    /**
     * Writes a node: the tile's origin in blocks, and in {@code w} its level (bits 0 to 3), its fade
     * (bits 4 and 5: 0 none, 1 in, 2 out) and when the fade began (from bit 6, in hundredths of a
     * second since the world opened). The GPU has it after {@link #endFrame}.
     */
    void writeNode(int node, int originX, int originY, int originZ, int w) {
        nodeTable.write(node, originX, originY, originZ, w);
    }

    private void sendNodes() {
        ByteBuffer changed = nodeTable.changed();
        if (changed != null) {
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(nodes().slice(nodeTable.changedAt(), changed.remaining()), changed);
            nodeTable.sent();
        }
    }

    GpuBuffer nodes() {
        if (nodes == null) {
            nodes = RenderSystem.getDevice().createBuffer(() -> "LiteLights far terrain nodes",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, (long) NODE_CAPACITY * NodeTable.NODE_BYTES);
        }
        return nodes;
    }

    /**
     * The appearance table, per id the sprite's corner and size in atlas texels and its flags. Those
     * added since are written after the others, and all of them once the atlas was stitched again.
     */
    GpuBuffer appearances(FarAppearances appearances, TextureAtlas atlas, int atlasGeneration) {
        if (appearanceTable == null) {
            appearanceTable = RenderSystem.getDevice().createBuffer(() -> "LiteLights far terrain appearances",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, (long) APPEARANCE_CAPACITY * 16);
        }
        int revision = appearances.revision();
        if (revision != appearanceRevision || atlasGeneration != this.atlasGeneration) {
            List<FarAppearances.Appearance> all = appearances.snapshot();
            int count = Math.min(all.size(), APPEARANCE_CAPACITY);
            int first = atlasGeneration == this.atlasGeneration ? Math.min(appearanceCount, count - 1) : 0;
            int atlasWidth = atlas.getTexture().texture().getWidth(0);
            int atlasHeight = atlas.getTexture().texture().getHeight(0);
            ByteBuffer table = MemoryUtil.memAlloc((count - first) * 16).order(ByteOrder.nativeOrder());
            try {
                for (int id = first; id < count; id++) {
                    FarAppearances.Appearance appearance = all.get(id);
                    if (appearance == null) {
                        table.putInt(0).putInt(1 | 1 << 16).putInt(0).putInt(0);
                        continue;
                    }
                    TextureAtlasSprite sprite = atlas.getSprite(appearance.sprite());
                    int width = Math.max(1, sprite.contents().width());
                    int height = Math.max(1, sprite.contents().height());
                    // The atlas pads every sprite, and getX()/getY() give the padded slot; the sprite
                    // itself starts where its UV does, as the near terrain and the material texture
                    // (MaterialAtlas) see it.
                    int x = Math.round(sprite.getU0() * atlasWidth);
                    int y = Math.round(sprite.getV0() * atlasHeight);
                    table.putInt(x | y << 16).putInt(width | height << 16).putInt(appearance.flags()).putInt(0);
                }
                table.flip();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(appearanceTable.slice((long) first * 16, (long) (count - first) * 16), table);
            } finally {
                MemoryUtil.memFree(table);
            }
            appearanceRevision = revision;
            this.atlasGeneration = atlasGeneration;
            appearanceCount = count;
        }
        return appearanceTable;
    }

    /** Gives a mesh's range and node back; reused a few frames later. */
    void release(Slot slot) {
        usedBytes -= (long) slot.quads() * FarQuad.BYTES;
        pendingFrees.add(new PendingFree(slot, slot.node(), frame + REUSE_DELAY_FRAMES));
    }

    /** After everything this frame writes, and before it is drawn. */
    void endFrame() {
        sendNodes();
        frame++;
        while (!pendingFrees.isEmpty() && pendingFrees.peekFirst().freeAtFrame() <= frame) {
            PendingFree free = pendingFrees.pollFirst();
            Slot slot = free.slot();
            slot.page().allocator.free(slot.allocation());
            slot.page().usedBytes -= (long) slot.quads() * FarQuad.BYTES;
            if (free.node() >= 0) {
                freeNodes.add(free.node());
            }
        }
    }

    List<@Nullable Page> pages() {
        return pages;
    }

    int openPages() {
        int open = 0;
        for (Page page : pages) {
            open += page != null ? 1 : 0;
        }
        return open;
    }

    long usedBytes() {
        return usedBytes;
    }

    /** The memory the pages hold, which is what the Video memory row limits. */
    private long pageBytes() {
        long bytes = 0;
        for (Page page : pages) {
            bytes += page != null ? page.buffer.size() : 0;
        }
        return bytes;
    }

    long reservedBytes() {
        long bytes = pageBytes();
        if (nodes != null) {
            bytes += nodes.size();
        }
        if (appearanceTable != null) {
            bytes += appearanceTable.size();
        }
        return bytes;
    }

    int appearanceCount() {
        return appearanceCount;
    }

    boolean exists() {
        return openPages() > 0 || nodes != null || appearanceTable != null;
    }

    @Override
    public void close() {
        GraphicsMemoryUse.forget(QUADS_LABEL, used);
        for (Page page : pages) {
            if (page != null) {
                page.buffer.close();
            }
        }
        pages.clear();
        nodeTable.close();
        if (nodes != null) {
            nodes.close();
            nodes = null;
        }
        if (appearanceTable != null) {
            appearanceTable.close();
            appearanceTable = null;
        }
        freeNodes.clear();
        pendingFrees.clear();
        nextNode = 0;
        usedBytes = 0;
        appearanceRevision = -1;
        atlasGeneration = -1;
    }
}
