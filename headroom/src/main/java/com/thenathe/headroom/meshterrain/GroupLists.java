package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.vulkan.DeviceMemory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;

/**
 * Where the graphics card reads the lists of {@link FaceGroups}. A list is written once and stays where it is. When there is
 * no room for another, a buffer is added, so none is ever copied.
 *
 * <p>The card can still read a list that is no longer wanted, so its room is only used again when the card is done with the
 * frames that knew it.
 */
final class GroupLists {
    /** What a shader sees at once. A region with more is left to Sodium. */
    static final int LONGEST_BYTES = 1 << 18;
    static final int LONGEST = LONGEST_BYTES / Integer.BYTES;
    private static final int PAGE_BYTES = 1 << 20;

    /** One buffer. What a shader sees also has to fit behind the last list, so there is as much more at its end. */
    private static final class Page {
        final DeviceMemory.Buffer buffer;
        final SubAllocator room;
        final long descriptorSet;

        Page(DeviceMemory.Buffer buffer, SubAllocator room, long descriptorSet) {
            this.buffer = buffer;
            this.room = room;
            this.descriptorSet = descriptorSet;
        }
    }

    /** One list, with {@code count} groups. */
    final class GroupList {
        private final Page page;
        private final int first;
        private final int units;
        private final int count;

        private GroupList(Page page, int first, int units, int count) {
            this.page = page;
            this.first = first;
            this.units = units;
            this.count = count;
        }

        int count() {
            return count;
        }

        long descriptorSet() {
            return page.descriptorSet;
        }

        /** In bytes, from the start of what {@link #descriptorSet} has. */
        int offset() {
            return first * unitBytes;
        }

        /** Once, when no further frame will draw it. */
        void release() {
            listCount--;
            device.createCommandEncoder().queueForDestroy(() -> page.room.free(first, units));
        }
    }

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final ToLongFunction<DeviceMemory.Buffer> makeDescriptorSet;
    private final int unitBytes;
    private final List<Page> pages = new ArrayList<>();
    private int listCount;

    /**
     * @param alignment that the card needs for where a list begins, a power of two
     * @param makeDescriptorSet for a new buffer, 0 if there can't be another
     */
    GroupLists(VulkanDevice device, DeviceMemory memory, int alignment, ToLongFunction<DeviceMemory.Buffer> makeDescriptorSet) {
        this.device = device;
        this.memory = memory;
        this.unitBytes = Math.max(alignment, 64);
        this.makeDescriptorSet = makeDescriptorSet;
    }

    /** Null if there is no room and no more can be had. There has to be at least one group, and no more than {@link #LONGEST}. */
    @Nullable GroupList add(FaceGroups groups) {
        int units = (groups.count() * Integer.BYTES + unitBytes - 1) / unitBytes;
        for (Page page : pages) {
            int first = page.room.allocate(units);
            if (first != SubAllocator.NONE) {
                return write(page, first, units, groups);
            }
        }
        DeviceMemory.Buffer buffer = memory.upload(PAGE_BYTES + LONGEST_BYTES, DeviceMemory.STORAGE);
        long descriptorSet = makeDescriptorSet.applyAsLong(buffer);
        if (descriptorSet == 0) {
            buffer.release();
            return null;
        }
        Page page = new Page(buffer, new SubAllocator(PAGE_BYTES / unitBytes), descriptorSet);
        pages.add(page);
        return write(page, page.room.allocate(units), units, groups);
    }

    private GroupList write(Page page, int first, int units, FaceGroups groups) {
        listCount++;
        GroupList list = new GroupList(page, first, units, groups.count());
        groups.write(page.buffer.mapped + list.offset());
        return list;
    }

    int listCount() {
        return listCount;
    }
}
