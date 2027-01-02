package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.thenathe.lightwork.lighting.storage.SubtleLightRegion;
import com.thenathe.lightwork.lighting.storage.SubtleLightSection;
import java.nio.ByteBuffer;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Tells the shader where in its page the light grid of each section is, so that a region can be drawn at once. Numbered like
 * Sodium's own table of section times: by the region's id, then by the section's place in the region.
 */
public final class SubtleLightTiles {
    private static final int REGION_BYTES = RenderRegion.REGION_SIZE * Integer.BYTES;

    private static final ByteBuffer data = MemoryUtil.memAlloc(REGION_BYTES);
    private static @Nullable GpuBuffer buffer;
    /** Goes up when the buffer is replaced, and what was written to the old one is gone. */
    private static int version;

    private SubtleLightTiles() {
    }

    public static @Nullable GpuBuffer getBuffer() {
        return buffer;
    }

    /** Has to be called for the regions of a frame before any of them is written. */
    public static void require(int mostRegionId) {
        long size = (mostRegionId + 1L) * REGION_BYTES;

        if (buffer == null || buffer.size() < size) {
            close();
            buffer = RenderSystem.getDevice().createBuffer(
                    () -> "Subtle light tiles",
                    GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST,
                    Math.max(size * 2, 32L * REGION_BYTES));
            version++;
        }
    }

    /** Does nothing if the region's tiles are where they were. */
    public static void write(SubtleLightRegion region, int id) {
        if (!region.needsWriting(id, version)) {
            return;
        }

        data.clear();

        for (int i = 0; i < RenderRegion.REGION_SIZE; i++) {
            SubtleLightSection section = region.get(i);
            SubtleLightAtlas.Tile tile = section == null ? null : section.getTile();
            // sections without one are never drawn
            data.putInt(tile == null ? 0 : tile.getX() | tile.getY() << 16);
        }

        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice((long) id * REGION_BYTES, REGION_BYTES), data.flip());
    }

    public static void close() {
        if (buffer != null) {
            buffer.close();
            buffer = null;
        }
    }
}
