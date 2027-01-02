package com.thenathe.lightwork.lighting.rt;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.engine.vulkan.DeviceCopies;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.render.LightPipelines;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The textures of mobs, which rays can't read the way the game draws with them: there are any number, and the game binds one at
 * a time. Each is copied once into a buffer that the shader finds by its address. The game doesn't allow its textures to be
 * copied from, so they are drawn into one that can be.
 */
final class MobTextures {
    /** Larger ones are only read in part, which is enough for a shadow. */
    private static final int MAX_SIZE = 2048;
    private static final int READS_PER_FRAME = 4;
    private static final int KEPT_FRAMES = 600;
    /**
     * How many pixels go over to the graphics card in one frame, a megabyte of them. A mob's texture is a few kilobytes, but
     * whatever carries or is made of blocks comes with the atlas of all blocks, which is sixteen megabytes and more.
     */
    private static final int PIXELS_PER_FRAME = 1 << 18;

    private static final RenderPassLayout LAYOUT = RenderPassLayout.simple("Lightwork lighting mob texture", GpuFormat.RGBA8_UNORM);
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Lighting.id("traced_mobs/texture"))
            .withVertexShader(Lighting.id("traced_mobs/texture"))
            .withFragmentShader(Lighting.id("traced_mobs/texture"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_BlockTex", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withCull(false)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build();

    /** A texture, whose contents get here a few frames after it was first seen. */
    static final class Entry {
        private final GpuTextureView view;
        private boolean isRequested;
        private boolean isClosed;
        private @Nullable MobTexels texels;
        /** What the shader gets, only here until all of it is on its way. */
        private int @Nullable [] colors;
        private int sent;
        private DeviceMemory.@Nullable Buffer buffer;
        private long lastUsed;

        private Entry(GpuTextureView view) {
            this.view = view;
        }

        /** Null until the shader can read them as well. */
        @Nullable MobTexels texels() {
            return isThere() ? texels : null;
        }

        long address() {
            return isThere() ? buffer.address : 0L;
        }

        private boolean isThere() {
            return buffer != null && colors == null;
        }

        private void close() {
            isClosed = true;
            if (buffer != null) {
                buffer.release();
                buffer = null;
            }
        }
    }

    private final DeviceMemory memory;
    private final Map<GpuTextureView, Entry> entries = new IdentityHashMap<>();
    private long frame;

    MobTextures(DeviceMemory memory) {
        this.memory = memory;
    }

    Entry get(GpuTextureView view) {
        Entry entry = entries.computeIfAbsent(view, Entry::new);
        entry.lastUsed = frame;
        return entry;
    }

    /** Starts reading what is new, and lets go of what hasn't been used for a while. Outside of render passes. */
    void update() {
        int reads = 0;
        for (Iterator<Entry> iterator = entries.values().iterator(); iterator.hasNext(); ) {
            Entry entry = iterator.next();
            if (entry.view.isClosed() || frame - entry.lastUsed > KEPT_FRAMES) {
                entry.close();
                iterator.remove();
            } else if (!entry.isRequested && reads < READS_PER_FRAME) {
                read(entry);
                reads++;
            }
        }
        frame++;
    }

    private static void read(Entry entry) {
        entry.isRequested = true;
        int width = Math.min(entry.view.getWidth(0), MAX_SIZE);
        int height = Math.min(entry.view.getHeight(0), MAX_SIZE);
        var device = RenderSystem.getDevice();
        GpuBuffer result = device.createBuffer(() -> "Lightwork lighting mob texture", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) width * height * Integer.BYTES);

        try (GpuTexture copy = device.createTexture("Lightwork lighting mob texture", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC,
                GpuFormat.RGBA8_UNORM, width, height, 1, 1);
                GpuTextureView target = device.createTextureView(copy)) {
            var descriptor = RenderPassDescriptor.builder(() -> "Read a mob's texture", LAYOUT);
            descriptor.withAttachment(target);
            try (RenderPass pass = device.createCommandEncoder().createRenderPass(descriptor.build())) {
                pass.setUniform("u_BlockTex", entry.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                if (!LightPipelines.use(pass, PIPELINE)) {
                    throw new IllegalStateException("the graphics driver rejected the shader " + PIPELINE.getLocation());
                }
                pass.draw(3, 1, 0, 0);
            }
            device.createCommandEncoder().copyTextureToBuffer(copy, result, 0L, 0);
        }

        RenderSystem.queueFencedTask(() -> {
            if (entry.isClosed) {
                result.close();
                return;
            }
            // going through the millions of pixels of an atlas would hold up the frame
            GpuBufferSlice.MappedView mapped = result.map(true, false);
            IntBuffer data = mapped.data().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            CompletableFuture.supplyAsync(() -> {
                int[] colors = new int[width * height];
                data.get(colors);
                return new Contents(colors, new MobTexels(width, height, colors));
            }, Util.backgroundExecutor()).whenCompleteAsync((contents, problem) -> {
                mapped.close();
                result.close();
                if (contents != null && !entry.isClosed) {
                    entry.texels = contents.texels;
                    entry.colors = contents.colors;
                }
            }, Minecraft.getInstance());
        });
    }

    private record Contents(int[] colors, MobTexels texels) {
    }

    boolean hasArrived() {
        for (Entry entry : entries.values()) {
            if (entry.colors != null) {
                return true;
            }
        }
        return false;
    }

    /** Copies what has been read to where the shader can, a large one over several frames. */
    void upload(VkCommandBuffer commands) {
        int room = PIXELS_PER_FRAME;
        for (Entry entry : entries.values()) {
            int[] colors = entry.colors;
            if (colors == null || room == 0) {
                continue;
            }
            if (entry.buffer == null) {
                entry.buffer = memory.deviceLocal((long) colors.length * Integer.BYTES, DeviceMemory.STORAGE | DeviceCopies.TARGET);
                entry.sent = 0;
            }
            int first = entry.sent;
            int count = Math.min(colors.length - first, room);
            DeviceCopies.write(commands, memory, entry.buffer, (long) first * Integer.BYTES, (long) count * Integer.BYTES,
                    target -> MemoryUtil.memIntBuffer(target, count).put(colors, first, count));
            entry.sent += count;
            room -= count;
            if (entry.sent == colors.length) {
                entry.colors = null;
            }
        }
    }

    int size() {
        return entries.size();
    }

    long bytes() {
        long bytes = 0;
        for (Entry entry : entries.values()) {
            bytes += entry.buffer == null ? 0 : entry.buffer.size;
        }
        return bytes;
    }

    void close() {
        entries.values().forEach(Entry::close);
        entries.clear();
    }
}
