package com.thenathe.vibrancyvulkanized.surface;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.vibrancyvulkanized.surface.SurfaceDrawing.Texels;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/** Textures with the layout of the block atlas that hold the {@link SurfaceTexels} of every sprite. */
final class SurfaceAtlas implements AutoCloseable {
    private static final int SURFACE_BYTES = 4;

    private final GpuTexture texture;
    private final GpuTextureView view;
    /** Null without depth. */
    private final @Nullable GpuTexture depthTexture;
    private final @Nullable GpuTextureView depthView;
    private final boolean hasReliefInHoles;

    /** What isn't on the graphics card yet, null once all of it is. */
    private @Nullable Texels waiting;
    /** Which image goes there next, the depth coming after all levels of the surfaces, and from which row on. */
    private int nextImage;
    private int nextRow;

    /** Only to be shown once {@link #upload} has it whole. */
    SurfaceAtlas(Texels texels) {
        waiting = texels;
        hasReliefInHoles = texels.hasReliefInHoles();
        texture = createTexture("Block surfaces", GpuFormat.RGBA8_UNORM, texels.width(), texels.height(), texels.levels().size());
        view = RenderSystem.getDevice().createTextureView(texture);
        depthTexture = texels.depth() == null ? null : createTexture("Block depths", GpuFormat.RGBA16_UINT, texels.width(), texels.height(), 1);
        depthView = depthTexture == null ? null : RenderSystem.getDevice().createTextureView(depthTexture);
    }

    /**
     * Shown until the real one is there: a single texel, neither shiny nor uneven, for wherever a shader looks. The shaders are
     * the ones that are needed later, so that they can be compiled in the meantime.
     */
    static SurfaceAtlas plain(boolean withDepth) {
        var surface = new byte[SURFACE_BYTES];
        Arrays.fill(surface, (byte) SurfaceTexels.MIDDLE);
        var atlas = new SurfaceAtlas(new Texels(1, 1, List.of(surface), withDepth ? new byte[SurfaceTexels.DEPTH_BYTES] : null, false));
        atlas.upload(Long.MAX_VALUE);
        return atlas;
    }

    /** How much of the graphics card's memory one for a block atlas of this size takes. */
    static long bytes(int width, int height, boolean withDepth) {
        // the smaller levels are a third of the first one
        return (long) width * height * SURFACE_BYTES * 4 / 3 + (withDepth ? (long) width * height * SurfaceTexels.DEPTH_BYTES : 0);
    }

    private static GpuTexture createTexture(String name, GpuFormat format, int width, int height, int levels) {
        return RenderSystem.getDevice().createTexture(
                name,
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                format,
                width,
                height,
                1,
                levels
        );
    }

    @Nullable GpuTextureView depthView() {
        return depthView;
    }

    /** Whether a texture with holes has relief. */
    boolean hasReliefInHoles() {
        return hasReliefInHoles;
    }

    GpuTextureView view() {
        return view;
    }

    /** Sends the next part of it to the graphics card, about as large as {@code mostBytes}. Returns whether that was the last. */
    boolean upload(long mostBytes) {
        long left = mostBytes;

        while (waiting != null && left > 0) {
            int levels = waiting.levels().size();
            boolean isDepth = nextImage == levels;
            int level = isDepth ? 0 : nextImage;
            byte[] image = isDepth ? waiting.depth() : waiting.levels().get(level);
            int width = Texels.sizeAt(waiting.width(), level);
            int height = Texels.sizeAt(waiting.height(), level);
            int rowBytes = width * (isDepth ? SurfaceTexels.DEPTH_BYTES : SURFACE_BYTES);
            int rows = (int) Math.min(Math.ceilDiv(left, rowBytes), height - nextRow);
            ByteBuffer data = MemoryUtil.memAlloc(rows * rowBytes);

            try {
                data.put(image, nextRow * rowBytes, rows * rowBytes).flip();

                if (isDepth) {
                    fill(depthTexture, data, nextRow, width, rows);
                } else {
                    RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, level, 0, 0, nextRow, width, rows);
                }
            } finally {
                MemoryUtil.memFree(data);
            }

            left -= (long) rows * rowBytes;
            nextRow += rows;

            if (nextRow == height) {
                nextRow = 0;
                nextImage++;

                if (nextImage == levels + (depthTexture == null ? 0 : 1)) {
                    waiting = null;
                }
            }
        }

        return waiting == null;
    }

    /** For texels of more than four bytes, which have to start at a multiple of their size. The game's own upload doesn't see to that. */
    private static void fill(GpuTexture texture, ByteBuffer data, int firstRow, int width, int rows) {
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice staged = encoder.transientMemory().uploadStaging(data, texture.getFormat().blockSize(), GpuBuffer.USAGE_COPY_SRC);
        encoder.copyBufferToTexture(staged, 0, 0, width, rows, texture, 0, firstRow, width, rows, 0, 0);
    }

    @Override
    public void close() {
        if (depthTexture != null) {
            depthView.close();
            depthTexture.close();
        }

        view.close();
        texture.close();
    }
}
