package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.headroom.vulkan.DeviceMemory;
import java.util.HashSet;
import java.util.Set;
import org.lwjgl.system.MemoryUtil;

/**
 * One storage buffer with many small pieces that come and go one by one. A piece never moves. When the buffer is full a
 * larger one takes its place, filled from what the pieces keep in the game's memory, as reading back from the graphics
 * card's is slow.
 *
 * <p>Pieces are written while the card may still read others, so the room of a removed one is only used again when the card
 * is done with the frames that could know it.
 */
final class SharedWords {
    /** {@code first} is counted in units, like everything that takes room here. */
    record Piece(int first, int units, int[] words) {
        // each is itself, whatever is in it
        @Override
        public boolean equals(Object other) {
            return this == other;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final int unitWords;
    private final long spareBytes;
    private final long mostBytes;
    private final SubAllocator allocator;
    private final Set<Piece> pieces = new HashSet<>();
    private DeviceMemory.Buffer buffer;

    /** {@code spareBytes} are left unused at the end, so that a view of that size fits behind the start of every piece. */
    SharedWords(VulkanDevice device, DeviceMemory memory, int unitWords, int capacity, long spareBytes, long mostBytes) {
        this.device = device;
        this.memory = memory;
        this.unitWords = unitWords;
        this.spareBytes = spareBytes;
        this.mostBytes = mostBytes;
        this.allocator = new SubAllocator(capacity);
        this.buffer = makeBuffer(capacity);
    }

    private DeviceMemory.Buffer makeBuffer(int capacity) {
        long bytes = bytes(capacity) + spareBytes;
        if (bytes > mostBytes) {
            throw new IllegalStateException("The terrain needs a buffer of " + bytes + " bytes, and the graphics card allows " + mostBytes);
        }
        return memory.upload(bytes, DeviceMemory.STORAGE);
    }

    private long bytes(long units) {
        return units * unitWords * Integer.BYTES;
    }

    Piece add(int[] words) {
        int units = (words.length + unitWords - 1) / unitWords;
        int first = allocator.allocate(units);
        if (first == SubAllocator.NONE) {
            grow(units);
            first = allocator.allocate(units);
        }
        Piece piece = new Piece(first, units, words);
        pieces.add(piece);
        write(piece);
        return piece;
    }

    private void grow(int needed) {
        int capacity = Math.max(allocator.capacity() * 2, allocator.capacity() + needed);
        DeviceMemory.Buffer larger = makeBuffer(capacity);
        // the frames that know the old one can still read it
        buffer.release();
        buffer = larger;
        allocator.grow(capacity);
        pieces.forEach(this::write);
    }

    /** After the words of a piece were changed in ways that make no difference to frames that are still being drawn. */
    void write(Piece piece) {
        MemoryUtil.memIntBuffer(buffer.mapped + offset(piece), piece.words().length).put(piece.words());
    }

    void remove(Piece piece) {
        if (pieces.remove(piece)) {
            device.createCommandEncoder().queueForDestroy(() -> allocator.free(piece.first(), piece.units()));
        }
    }

    /** In bytes, from the start of the buffer. */
    long offset(Piece piece) {
        return bytes(piece.first());
    }

    DeviceMemory.Buffer buffer() {
        return buffer;
    }

    int pieceCount() {
        return pieces.size();
    }
}
