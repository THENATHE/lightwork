package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.mixin.collection.DefaultChunkRendererAccessor;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * A fixed set of terrain draws from one region, using the game's shared quad indices. Has to be created and closed outside
 * of render passes.
 */
public final class DrawList implements AutoCloseable {
    private final int count;
    private final DrawMode mode = DrawMode.getCurrent();
    // only the one that the mode needs
    private @Nullable IntBuffer interleaved;
    private @Nullable GpuBuffer indirect;

    /** {@code commands} has the index count and the base vertex of each draw. */
    private DrawList(int[] commands, int count) {
        this.count = count;

        switch (mode) {
            case INTERLEAVED -> {
                interleaved = MemoryUtil.memAllocInt(count * 3);

                for (int i = 0; i < count; i++) {
                    interleaved.put(i * 3, 0);
                    interleaved.put(i * 3 + 1, commands[i * 2]);
                    interleaved.put(i * 3 + 2, commands[i * 2 + 1]);
                }
            }
            case INDIRECT -> indirect = createIndirect(commands, count);
        }
    }

    private static GpuBuffer createIndirect(int[] commands, int count) {
        ByteBuffer data = MemoryUtil.memAlloc(count * RenderPass.INDIRECT_INDEXED_DRAW_SIZE);

        try {
            for (int i = 0; i < count; i++) {
                putIndirect(data, commands[i * 2], commands[i * 2 + 1]);
            }

            data.flip();
            return RenderSystem.getDevice().createBuffer(() -> "Lightwork lighting terrain draws", GpuBuffer.USAGE_INDIRECT_PARAMETERS | GpuBuffer.USAGE_COPY_DST, data);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    static void putIndirect(ByteBuffer data, int indexCount, int baseVertex) {
        data.putInt(indexCount);
        data.putInt(1); // instances
        data.putInt(0); // first index
        data.putInt(baseVertex);
        data.putInt(0); // first instance
    }

    /** The region's vertex buffer and {@link QuadIndices} have to be bound. */
    public void draw(RenderPass pass) {
        switch (mode) {
            case INTERLEAVED -> QuadDraws.drawInterleaved(interleaved, pass, count);
            case INDIRECT -> drawIndirect(indirect, pass, 0, count);
        }

        Lighting.drawCallsThisFrame++;
    }

    /** Draws {@code count} of those in {@code draws}, from {@code first} on. */
    static void drawIndirect(GpuBuffer draws, RenderPass pass, int first, int count) {
        int limit = Math.max(RenderSystem.getDevice().getDeviceInfo().limits().maxDrawIndirectDrawCount(), 1);
        long size = RenderPass.INDIRECT_INDEXED_DRAW_SIZE;

        for (int start = 0; start < count; start += limit) {
            int drawCount = Math.min(limit, count - start);
            pass.drawIndexedIndirect(draws.slice((first + start) * size, drawCount * size), drawCount);
        }
    }

    @Override
    public void close() {
        MemoryUtil.memFree(interleaved);

        if (indirect != null) {
            indirect.close();
        }
    }

    /** Receives the draws Sodium generates from its own section data. There is one that all lists are made with in turn. */
    public static final class Builder extends MultiDrawBatch {
        private static final Builder INSTANCE = new Builder();

        private int[] commands = new int[512];

        private Builder() {
        }

        public static void add(long pMeshData, int facings) {
            DefaultChunkRendererAccessor.lightwork$addSharedIndexedDrawCommands(INSTANCE, pMeshData, facings);
        }

        /** Returns null when nothing was added, and starts over either way. */
        public static @Nullable DrawList build() {
            DrawList list = null;

            if (!INSTANCE.isEmpty()) {
                QuadIndices.require(INSTANCE.getMaxElementCount());
                list = new DrawList(INSTANCE.commands, INSTANCE.size);
            }

            INSTANCE.clear();
            return list;
        }

        // elementOffset only means something for indices from the region's own index buffer
        @Override
        public void put(int index, int elementCount, int baseVertex, long elementOffset) {
            if (index * 2 + 2 > commands.length) {
                commands = Arrays.copyOf(commands, commands.length * 2);
            }

            commands[index * 2] = elementCount;
            commands[index * 2 + 1] = baseVertex;
            updateMaxElementCount(elementCount);
        }

        @Override
        public void draw(DrawContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void delete() {
        }
    }
}
