package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.storage.SubtleLightSection;
import com.thenathe.lightwork.lighting.storage.SubtleLights;
import java.nio.ByteBuffer;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;

/**
 * How bright subtle lights make each block of a section, laid out like a tile of the {@link SubtleLightAtlas}. Filled by a
 * worker, and only by one at a time.
 */
public final class SubtleLightGrid {
    static final int SIZE = SubtleLightSection.SIZE;
    static final int LAYERS_PER_ROW = 6;
    static final int WIDTH = SIZE * LAYERS_PER_ROW;
    static final int HEIGHT = SIZE * (SIZE / LAYERS_PER_ROW);

    /** Those that nobody uses. As many are made as are worked on at once. */
    private static final Queue<SubtleLightGrid> spare = new ConcurrentLinkedQueue<>();

    private final ByteBuffer data = MemoryUtil.memCalloc(WIDTH * HEIGHT * 4);
    private boolean isEmpty = true;

    private SubtleLightGrid() {
    }

    /** With nothing in it. Give it back with {@link #release}. */
    public static SubtleLightGrid acquire() {
        SubtleLightGrid grid = spare.poll();

        if (grid == null) {
            return new SubtleLightGrid();
        }

        if (!grid.isEmpty) {
            MemoryUtil.memSet(grid.data, 0);
            grid.isEmpty = true;
        }

        return grid;
    }

    public void release() {
        spare.add(this);
    }

    public boolean isEmpty() {
        return isEmpty;
    }

    ByteBuffer getData() {
        return data;
    }

    /** Adds the lights of a section, {@code offset} being how many sections further it is than the one of this grid. */
    public void add(SubtleLights lights, int offsetX, int offsetY, int offsetZ) {
        for (int index = 0; index < lights.size(); index++) {
            // the grid starts one block before its section
            int x = lights.x(index) + offsetX * 16 + 1;
            int y = lights.y(index) + offsetY * 16 + 1;
            int z = lights.z(index) + offsetZ * 16 + 1;

            // lights reach one block further than their own
            if (x >= -1 && x <= SIZE && y >= -1 && y <= SIZE && z >= -1 && z <= SIZE) {
                add(x, y, z, lights.info(index));
            }
        }
    }

    private void add(int x, int y, int z, BlockLightType.Subtle.Info light) {
        for (int index = 0; index < SubtleLightFalloff.BLOCKS; index++) {
            int blockX = x + SubtleLightFalloff.offsetX(index);
            int blockY = y + SubtleLightFalloff.offsetY(index);
            int blockZ = z + SubtleLightFalloff.offsetZ(index);

            if (isInside(blockX) && isInside(blockY) && isInside(blockZ)) {
                brighten(indexOf(blockX, blockY, blockZ), light, light.strengthAt(index));
            }
        }
    }

    private static boolean isInside(int coordinate) {
        return coordinate >= 0 && coordinate < SIZE;
    }

    private static int indexOf(int x, int y, int z) {
        int texelX = z % LAYERS_PER_ROW * SIZE + x;
        int texelY = z / LAYERS_PER_ROW * SIZE + y;
        return (texelX + texelY * WIDTH) * 4;
    }

    private void brighten(int index, BlockLightType.Subtle.Info light, float strength) {
        brighten(index, ARGB.red(light.color()) * strength);
        brighten(index + 1, ARGB.green(light.color()) * strength);
        brighten(index + 2, ARGB.blue(light.color()) * strength);
        brighten(index + 3, light.flicker() * 255);
        isEmpty = false;
    }

    // the brightest light counts, so that a floor full of them isn't many times as bright as a single one
    private void brighten(int index, float value) {
        data.put(index, (byte) Math.max(data.get(index) & 0xFF, Math.round(value)));
    }

    /** What is at a block, from -1 to 16 on each axis: red, green, blue and flicker from the lowest bits on. */
    public int get(int x, int y, int z) {
        int index = indexOf(x + 1, y + 1, z + 1);
        return data.get(index) & 0xFF | (data.get(index + 1) & 0xFF) << 8 | (data.get(index + 2) & 0xFF) << 16 | (data.get(index + 3) & 0xFF) << 24;
    }
}
