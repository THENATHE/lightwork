package com.thenathe.lightwork.engine.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.lightwork.api.FrameWork;
import java.nio.LongBuffer;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.util.vma.VmaAllocatorCreateInfo;
import org.lwjgl.util.vma.VmaVulkanFunctions;
import org.lwjgl.vulkan.KHRAccelerationStructure;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkBufferDeviceAddressInfo;

/**
 * Buffers with device addresses. The game's own allocator was created without support for them, so these come from a
 * second allocator on the same device.
 */
public final class DeviceMemory {
    public static final int ADDRESSABLE = VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
    public static final int STRUCTURE = KHRAccelerationStructure.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR | ADDRESSABLE;
    public static final int BUILD_INPUT = KHRAccelerationStructure.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR | ADDRESSABLE;
    public static final int STORAGE = VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | ADDRESSABLE;

    /** Small, since the ray tracing structure for a lit area is a few megabytes and the default is up to 256 MB at a time. */
    private static final long BLOCK_SIZE = 16L << 20;

    /** Every one that isn't closed. Render thread only. */
    private static final Set<DeviceMemory> OPEN = new HashSet<>();

    private final VulkanDevice device;
    private final String user;
    private final long allocator;
    private final Set<Buffer> live = new HashSet<>();
    private long liveBytes;

    /** A buffer and its address; {@code mapped} is 0 for memory only the graphics card sees. */
    public final class Buffer {
        public final long handle;
        public final long allocation;
        public final long size;
        public final long address;
        public final long mapped;

        private Buffer(long handle, long allocation, long size, long address, long mapped) {
            this.handle = handle;
            this.allocation = allocation;
            this.size = size;
            this.address = address;
            this.mapped = mapped;
        }

        /** Frees the buffer once the graphics card has finished every frame that could still use it. */
        public void release() {
            device.createCommandEncoder().queueForDestroy(() -> free(this));
        }
    }

    /** {@code user} says in errors what the memory is for, such as "ray tracing". */
    public DeviceMemory(VulkanDevice device, String user) {
        this.device = device;
        this.user = user;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var physicalDevice = device.vkDevice().getPhysicalDevice();
            VmaVulkanFunctions functions = VmaVulkanFunctions.calloc(stack).set(physicalDevice.getInstance(), device.vkDevice());
            VmaAllocatorCreateInfo info = VmaAllocatorCreateInfo.calloc(stack)
                    .flags(Vma.VMA_ALLOCATOR_CREATE_BUFFER_DEVICE_ADDRESS_BIT)
                    .instance(physicalDevice.getInstance())
                    .physicalDevice(physicalDevice)
                    .device(device.vkDevice())
                    .vulkanApiVersion(VK12.VK_API_VERSION_1_2)
                    .preferredLargeHeapBlockSize(BLOCK_SIZE)
                    .pVulkanFunctions(functions);
            PointerBuffer pointer = stack.callocPointer(1);
            check(Vma.vmaCreateAllocator(info, pointer), "create the " + user + " memory allocator");
            allocator = pointer.get(0);
        }
        OPEN.add(this);
    }

    public Buffer deviceLocal(long size, int usage) {
        return allocate(size, usage, false);
    }

    /** Written once by the processor through {@code mapped} and then read by the graphics card. */
    public Buffer upload(long size, int usage) {
        return allocate(size, usage, true);
    }

    private Buffer allocate(long size, int usage, boolean mapped) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferCreateInfo bufferInfo = VkBufferCreateInfo.calloc(stack).sType$Default()
                    .size(size).usage(usage).sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE);
            VmaAllocationCreateInfo allocationInfo = VmaAllocationCreateInfo.calloc(stack).usage(Vma.VMA_MEMORY_USAGE_AUTO);
            if (mapped) {
                allocationInfo.flags(Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT | Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT)
                        .requiredFlags(VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            }
            LongBuffer handle = stack.callocLong(1);
            PointerBuffer allocation = stack.callocPointer(1);
            VmaAllocationInfo result = VmaAllocationInfo.calloc(stack);
            check(Vma.vmaCreateBuffer(allocator, bufferInfo, allocationInfo, handle, allocation, result),
                    "allocate " + size + " bytes for " + user);
            long address = VK12.vkGetBufferDeviceAddress(device.vkDevice(),
                    VkBufferDeviceAddressInfo.calloc(stack).sType$Default().buffer(handle.get(0)));
            Buffer buffer = new Buffer(handle.get(0), allocation.get(0), size, address, mapped ? result.pMappedData() : 0L);
            live.add(buffer);
            liveBytes += size;
            FrameWork.count(FrameWork.Kind.BUFFERS_MADE, 1);
            FrameWork.count(FrameWork.Kind.BUFFER_BYTES, size);
            return buffer;
        }
    }

    private void free(Buffer buffer) {
        if (live.remove(buffer)) {
            liveBytes -= buffer.size;
            Vma.vmaDestroyBuffer(allocator, buffer.handle, buffer.allocation);
        }
    }

    public long liveBytes() {
        return liveBytes;
    }

    /** The bytes in use by what they are for. */
    public static Map<String, Long> live() {
        Map<String, Long> bytes = new TreeMap<>();
        OPEN.forEach(memory -> bytes.merge(memory.user, memory.liveBytes, Long::sum));
        return bytes;
    }

    /**
     * Only once the graphics card has finished every frame that used the buffers. Releases still queued with the game do
     * nothing afterwards.
     */
    public void close() {
        OPEN.remove(this);
        for (Buffer buffer : Set.copyOf(live)) {
            free(buffer);
        }
        Vma.vmaDestroyAllocator(allocator);
    }

    public static void check(int result, String action) {
        if (result < 0) {
            throw new IllegalStateException("Could not " + action + ": Vulkan error " + result);
        }
    }

    /** Alignments are powers of two. A mask and not a division, as device addresses can have the top bit set and so be negative. */
    public static long align(long value, long alignment) {
        return (value + alignment - 1) & -alignment;
    }
}
