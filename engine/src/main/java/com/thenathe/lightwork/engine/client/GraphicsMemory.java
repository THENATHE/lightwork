package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.thenathe.lightwork.api.GraphicsMemoryUse;
import com.thenathe.lightwork.engine.mixin.vulkan.FrontendGpuDeviceAccessor;
import com.thenathe.lightwork.engine.profiler.MemoryLine;
import com.thenathe.lightwork.engine.profiler.Profiler;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaBudget;
import org.lwjgl.vulkan.EXTMemoryBudget;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryBudgetPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties2;

/**
 * What is on the graphics card, for the profiler: every buffer and texture by the label it was created with, what the pools
 * among them have filled, and what the driver says is taken and left. The sizes are worked out from the formats, so the
 * driver's own numbers are somewhat higher. Nothing is noted unless the profiler was on when the game started.
 */
public final class GraphicsMemory {
    private static final long INTERVAL_NANOS = 1_000_000_000L;
    /** The game's own, and other mods'. They have far too many labels for a line each. */
    private static final String[] OWN_LABELS = {"Lightwork", "Light shadow maps", "Light tint maps", "Light entity ",
        "Light around ", "Subtle light ", "Ambient light", "Sky light ", "Surface shading", "Surface depth", "Block surfaces", "Block depths", "Entity layer",
        "Terrain that hides other terrain"};

    private static final Map<GpuBuffer, String> BUFFERS = new IdentityHashMap<>();
    private static final Map<GpuTexture, String> TEXTURES = new IdentityHashMap<>();
    private static long lastSample;
    private static @Nullable Boolean driverKnows;

    private GraphicsMemory() {
    }

    public static synchronized void note(GpuBuffer buffer, @Nullable String label) {
        if (forgetsAll()) {
            return;
        }
        BUFFERS.put(buffer, label == null ? "" : label);
    }

    public static synchronized void note(GpuTexture texture, @Nullable String label) {
        if (forgetsAll()) {
            return;
        }
        TEXTURES.put(texture, label == null ? "" : label);
    }

    /** What is closed is only let go of when the profiler reads this, so once it has stopped nothing is held on to. */
    private static boolean forgetsAll() {
        if (!Profiler.hasStopped()) {
            return false;
        }
        BUFFERS.clear();
        TEXTURES.clear();
        return true;
    }

    /** After a frame. Hands the profiler new lines about once a second. */
    public static void frameDone() {
        long now = System.nanoTime();
        if (Profiler.isAwake() && now - lastSample >= INTERVAL_NANOS) {
            lastSample = now;
            Profiler.setMemory(read());
        }
    }

    /** All lines, on the render thread. */
    public static synchronized List<MemoryLine> read() {
        Map<String, Sum> sums = new TreeMap<>();
        BUFFERS.keySet().removeIf(GpuBuffer::isClosed);
        BUFFERS.forEach((buffer, label) -> sums.computeIfAbsent(part(label, "game.buffers"), key -> new Sum()).add(buffer.size()));
        TEXTURES.keySet().removeIf(GpuTexture::isClosed);
        TEXTURES.forEach((texture, label) -> sums.computeIfAbsent(part(label, "game.textures"), key -> new Sum()).add(bytes(texture)));
        DeviceMemory.live().forEach((user, memory) -> sums.computeIfAbsent("own memory for " + user, key -> new Sum()).add(memory));

        Map<String, Long> used = new HashMap<>();
        GraphicsMemoryUse.all().forEach((label, bytes) -> used.put(part(label, label), bytes));
        List<MemoryLine> lines = new ArrayList<>();
        sums.forEach((name, sum) -> lines.add(new MemoryLine(name, sum.count, sum.bytes, used.getOrDefault(name, sum.bytes))));
        addTotals(lines);
        return lines;
    }

    private static final class Sum {
        private int count;
        private long bytes;

        private void add(long more) {
            count++;
            bytes += more;
        }
    }

    /** The line a label belongs to, one for both halves of a target with colour and depth. A comma would break the file. */
    static String part(String label, String others) {
        for (String own : OWN_LABELS) {
            if (label.startsWith(own)) {
                return label.split(" / ")[0].replace(',', ' ');
            }
        }
        return others;
    }

    private static long bytes(GpuTexture texture) {
        return bytes(texture.getWidth(0), texture.getHeight(0), texture.getDepthOrLayers(), texture.getMipLevels(), texture.getFormat().blockSize());
    }

    static long bytes(int width, int height, int layers, int mipLevels, int texelBytes) {
        long texels = 0;
        for (int level = 0; level < mipLevels; level++) {
            texels += (long) Math.max(1, width >> level) * Math.max(1, height >> level);
        }
        return texels * layers * texelBytes;
    }

    private static void addTotals(List<MemoryLine> lines) {
        if (!(RenderSystem.getDevice() instanceof FrontendGpuDevice front)
                || !(((FrontendGpuDeviceAccessor) front).getBackend() instanceof VulkanDevice device)) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDevice card = device.vkDevice().getPhysicalDevice();
            var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
            var properties = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default();
            boolean asksDriver = driverKnows(card);
            if (asksDriver) {
                properties.pNext(budget.address());
            }
            VK11.vkGetPhysicalDeviceMemoryProperties2(card, properties);
            VmaBudget.Buffer pools = VmaBudget.calloc(VK10.VK_MAX_MEMORY_HEAPS, stack);
            Vma.vmaGetHeapBudgets(device.vma(), pools);

            long reserved = 0;
            long used = 0;
            long taken = 0;
            long left = 0;
            int blocks = 0;
            var memory = properties.memoryProperties();
            for (int heap = 0; heap < memory.memoryHeapCount(); heap++) {
                if ((memory.memoryHeaps(heap).flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) == 0) {
                    continue;
                }
                reserved += pools.get(heap).statistics().blockBytes();
                used += pools.get(heap).statistics().allocationBytes();
                blocks += pools.get(heap).statistics().blockCount();
                if (asksDriver) {
                    taken += budget.heapUsage(heap);
                    left += Math.max(0, budget.heapBudget(heap) - budget.heapUsage(heap));
                }
            }
            lines.add(new MemoryLine("total.game_allocator", blocks, reserved, used));
            if (asksDriver) {
                lines.add(new MemoryLine("total.driver_taken", 1, taken, taken));
                lines.add(new MemoryLine("total.driver_left", 1, left, left));
            }
        }
    }

    /** Whether the driver tells how much is left. That it offers the extension is enough, the device needn't have it enabled. */
    private static boolean driverKnows(VkPhysicalDevice card) {
        if (driverKnows == null) {
            driverKnows = false;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var count = stack.callocInt(1);
                VK10.vkEnumerateDeviceExtensionProperties(card, (String) null, count, null);
                var extensions = VkExtensionProperties.malloc(count.get(0));
                try {
                    VK10.vkEnumerateDeviceExtensionProperties(card, (String) null, count, extensions);
                    for (VkExtensionProperties extension : extensions) {
                        driverKnows |= extension.extensionNameString().equals(EXTMemoryBudget.VK_EXT_MEMORY_BUDGET_EXTENSION_NAME);
                    }
                } finally {
                    extensions.free();
                }
            }
        }
        return driverKnows;
    }
}
