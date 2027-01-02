package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.mixin.collection.DefaultChunkRendererAccessor;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Terrain draws that are collected anew every frame, those of many regions one after the other, using the game's shared quad
 * indices. For sets that stay the same there is {@link DrawList}. Between {@link #clear} and {@link #upload} there can't be a
 * render pass.
 */
public final class FrameDraws extends MultiDrawBatch {
    private static final int INTS_PER_DRAW = 3;

    // first index, index count and base vertex of each draw
    private IntBuffer commands = MemoryUtil.memAllocInt(512 * INTS_PER_DRAW);
    private DrawMode mode = DrawMode.getCurrent();
    /** The same for the graphics card to read, if the mode needs that. */
    private @Nullable GpuBuffer indirect;

    public void add(long pMeshData, int facings) {
        DefaultChunkRendererAccessor.lightwork$addSharedIndexedDrawCommands(this, pMeshData, facings);
    }

    // elementOffset only means something for indices from the region's own index buffer
    @Override
    public void put(int index, int elementCount, int baseVertex, long elementOffset) {
        int start = index * INTS_PER_DRAW;

        if (start + INTS_PER_DRAW > commands.capacity()) {
            commands = MemoryUtil.memRealloc(commands, commands.capacity() * 2);
        }

        // straight to its memory, as there are thousands of these in a frame
        long command = MemoryUtil.memAddress(commands, start);
        MemoryUtil.memPutInt(command, 0);
        MemoryUtil.memPutInt(command + Integer.BYTES, elementCount);
        MemoryUtil.memPutInt(command + 2 * Integer.BYTES, baseVertex);
        updateMaxElementCount(elementCount);
    }

    /** Once everything was added, and before {@link QuadIndices#upload}. */
    public void upload() {
        mode = DrawMode.getCurrent();

        if (isEmpty()) {
            return;
        }

        QuadIndices.require(getMaxElementCount());

        if (mode == DrawMode.INDIRECT) {
            uploadIndirect();
        }
    }

    private void uploadIndirect() {
        int bytes = size * RenderPass.INDIRECT_INDEXED_DRAW_SIZE;

        if (indirect == null || indirect.size() < bytes) {
            closeIndirect();
            int capacity = bytes * 2;
            indirect = RenderSystem.getDevice().createBuffer(() -> "Lightwork lighting terrain draws of a frame", GpuBuffer.USAGE_INDIRECT_PARAMETERS | GpuBuffer.USAGE_COPY_DST, capacity);
        }

        ByteBuffer data = MemoryUtil.memAlloc(bytes);

        try {
            for (int i = 0; i < size; i++) {
                DrawList.putIndirect(data, commands.get(i * INTS_PER_DRAW + 1), commands.get(i * INTS_PER_DRAW + 2));
            }

            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(indirect.slice(0, bytes), data.flip());
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** {@code count} draws from {@code first} on. The region's vertex buffer and {@link QuadIndices} have to be bound. */
    public void draw(RenderPass pass, int first, int count) {
        if (count == 0) {
            return;
        }

        switch (mode) {
            case INTERLEAVED -> QuadDraws.drawInterleaved(commands.slice(first * INTS_PER_DRAW, count * INTS_PER_DRAW), pass, count);
            case INDIRECT -> DrawList.drawIndirect(indirect, pass, first, count);
        }

        Lighting.drawCallsThisFrame++;
    }

    @Override
    public void draw(DrawContext context) {
        throw new UnsupportedOperationException();
    }

    private void closeIndirect() {
        if (indirect != null) {
            indirect.close();
            indirect = null;
        }
    }

    @Override
    public void delete() {
        clear();
        closeIndirect();
    }
}
