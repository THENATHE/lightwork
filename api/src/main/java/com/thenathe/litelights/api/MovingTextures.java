package com.thenathe.litelights.api;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/**
 * Which textures of the block atlas are on faces that the terrain shaders move: plants and leaves in the wind, and swinging
 * lanterns, chains and hanging signs. Whoever leaves out faces before the shaders have placed them must not go by where
 * these are in the chunk mesh.
 *
 * <p>It is only known once the blocks were sorted, a moment after a world was joined or resources were loaded.
 */
public final class MovingTextures {
    public static final byte STILL = 0;
    /** Moves by less than half a block. */
    public static final byte SWAYS = 1;
    /** On something that hangs and turns as a whole, so the end of a long chain moves by several blocks. */
    public static final byte HANGS = 2;

    /** One value for each cell of a grid over the atlas. No texture shares a cell with another. */
    public record Grid(int width, int height, byte[] values) {
        /** {@code u} and {@code v} from 0 to 1. Best asked in the middle of a face, as an edge can also belong to the next texture. */
        public byte at(float u, float v) {
            int x = Math.clamp((int) (u * width), 0, width - 1);
            int y = Math.clamp((int) (v * height), 0, height - 1);
            return values[x + y * width];
        }

        public boolean isSame(Grid other) {
            return width == other.width && height == other.height && Arrays.equals(values, other.values);
        }
    }

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile @Nullable Grid grid;

    private MovingTextures() {
    }

    /** Null while it isn't known. */
    public static @Nullable Grid grid() {
        return grid;
    }

    /** From the render thread, null as soon as the atlas changes. */
    public static void set(@Nullable Grid newGrid) {
        grid = newGrid;
        LISTENERS.forEach(Runnable::run);
    }

    /** Runs on the render thread after {@link #grid} changed. */
    public static void onChange(Runnable listener) {
        LISTENERS.add(listener);
    }
}
