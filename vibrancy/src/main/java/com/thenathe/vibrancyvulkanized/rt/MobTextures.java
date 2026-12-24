package com.thenathe.vibrancyvulkanized.rt;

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
import com.thenathe.headroom.vulkan.DeviceCopies;
import com.thenathe.headroom.vulkan.DeviceMemory;
import com.thenathe.vibrancyvulkanized.render.LightPipelines;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.typho.vibrancy.Vibrancy;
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

    private static final RenderPassLayout LAYOUT = RenderPassLayout.simple("Vibrancy mob texture", GpuFormat.RGBA8_UNORM);
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Vibrancy.id("traced_mobs/texture"))
            .withVertexShader(Vibrancy.id("traced_mobs/texture"))
            .withFragmentShader(Vibrancy.id("traced_mobs/texture"))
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
        /** What the shader gets, only here until it is on its way. */
        private int @Nullable [] colors;
        private DeviceMemory.@Nullable Buffer buffer;
        private long lastUsed;

        private Entry(GpuTextureView view) {
            this.view = view;
        }

        /** Null until the shader can read them as well. */
        @Nullable MobTexels texels() {
            return buffer == null ? null : texels;
        }

        long address() {
            return buffer == null ? 0L : buffer.address;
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
        GpuBuffer result = device.createBuffer(() -> "Vibrancy mob texture", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) width * height * Integer.BYTES);

        try (GpuTexture copy = device.createTexture("Vibrancy mob texture", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC,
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
            if (!entry.isClosed) {
                int[] colors = new int[width * height];
                try (GpuBufferSlice.MappedView mapped = result.map(true, false)) {
                    ByteBuffer data = mapped.data().order(ByteOrder.LITTLE_ENDIAN);
                    data.asIntBuffer().get(colors);
                }
                entry.texels = new MobTexels(width, height, colors);
                entry.colors = colors;
            }
            result.close();
        });
    }

    boolean hasArrived() {
        for (Entry entry : entries.values()) {
            if (entry.colors != null) {
                return true;
            }
        }
        return false;
    }

    /** Copies what has been read to where the shader can. */
    void upload(VkCommandBuffer commands) {
        for (Entry entry : entries.values()) {
            int[] colors = entry.colors;
            if (colors != null) {
                entry.buffer = memory.deviceLocal((long) colors.length * Integer.BYTES, DeviceMemory.STORAGE | DeviceCopies.TARGET);
                DeviceCopies.write(commands, memory, entry.buffer, target -> MemoryUtil.memIntBuffer(target, colors.length).put(colors));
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
