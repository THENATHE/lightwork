package com.thenathe.litelights.render.feature.farterrain.land;

import java.nio.ByteBuffer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * What the shader reads of each tile mesh, kept here as well and sent in one piece per frame ({@link #changed}). Choosing
 * the tiles again can set hundreds of them fading in one frame, and a write of its own for each had the GPU wait as often.
 */
final class NodeTable implements AutoCloseable {
    static final int NODE_BYTES = 16;

    private final int capacity;
    private @Nullable ByteBuffer nodes;
    /** The nodes written since they were last sent, from the first to the one after the last. */
    private int firstChanged;
    private int endOfChanged;

    NodeTable(int capacity) {
        this.capacity = capacity;
    }

    void write(int node, int originX, int originY, int originZ, int w) {
        if (nodes == null) {
            nodes = MemoryUtil.memCalloc(capacity * NODE_BYTES);
        }
        int at = node * NODE_BYTES;
        nodes.putInt(at, originX).putInt(at + 4, originY).putInt(at + 8, originZ).putInt(at + 12, w);
        firstChanged = endOfChanged == 0 ? node : Math.min(firstChanged, node);
        endOfChanged = Math.max(endOfChanged, node + 1);
    }

    /** From the first changed node to the last, or null if there is none. Its bytes stand at {@link #changedAt} in the whole table. */
    @Nullable ByteBuffer changed() {
        return nodes == null || endOfChanged == 0 ? null
            : MemoryUtil.memSlice(nodes, firstChanged * NODE_BYTES, (endOfChanged - firstChanged) * NODE_BYTES);
    }

    long changedAt() {
        return (long) firstChanged * NODE_BYTES;
    }

    void sent() {
        firstChanged = 0;
        endOfChanged = 0;
    }

    @Override
    public void close() {
        if (nodes != null) {
            MemoryUtil.memFree(nodes);
            nodes = null;
        }
        sent();
    }
}
