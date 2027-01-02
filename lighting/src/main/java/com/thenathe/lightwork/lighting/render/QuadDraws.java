package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.lighting.Lighting;
import java.nio.IntBuffer;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws that are put together anew every time, submitted in as few calls as the device allows. For sets that stay the same
 * there is {@link DrawList}.
 */
public final class QuadDraws {
    private static final int INTS_PER_DRAW = 3;

    private static int[] commands = new int[256];
    private static int count;

    // a copy of the commands in the layout that the call takes, kept to be filled again
    private static IntBuffer interleaved = MemoryUtil.memAllocInt(0);

    private QuadDraws() {
    }

    public static boolean isEmpty() {
        return count == 0;
    }

    public static void add(int indexCount, int baseVertex) {
        if (indexCount == 0) {
            return;
        }

        if (count * 2 + 2 > commands.length) {
            commands = Arrays.copyOf(commands, commands.length * 2);
        }

        commands[count * 2] = indexCount;
        commands[count * 2 + 1] = baseVertex;
        count++;
    }

    /** Forgets everything that was added. */
    static void clear() {
        count = 0;
    }

    /** Draws everything that was added and starts over. The vertex buffer and {@link QuadIndices} have to be bound. */
    public static void draw(RenderPass pass) {
        if (count == 0) {
            return;
        }

        if (count > 1 && DrawMode.getCurrent() == DrawMode.INTERLEAVED) {
            drawInterleaved(pass);
        } else {
            // indirect draws would need a buffer on the graphics card for every selection
            for (int i = 0; i < count; i++) {
                pass.drawIndexed(commands[i * 2], 1, 0, commands[i * 2 + 1], 0);
            }
        }

        Lighting.drawCallsThisFrame++;
        count = 0;
    }

    private static void drawInterleaved(RenderPass pass) {
        if (interleaved.capacity() < count * INTS_PER_DRAW) {
            MemoryUtil.memFree(interleaved);
            interleaved = MemoryUtil.memAllocInt(commands.length / 2 * INTS_PER_DRAW);
        }

        interleaved.clear();

        for (int i = 0; i < count; i++) {
            interleaved.put(0).put(commands[i * 2]).put(commands[i * 2 + 1]);
        }

        drawInterleaved(interleaved, pass, count);
    }

    /** Draws {@code count} sets of first index, index count and base vertex from the start of {@code draws}. */
    static void drawInterleaved(IntBuffer draws, RenderPass pass, int count) {
        int most = Math.max(RenderSystem.getDevice().getDeviceInfo().limits().maxMultiDrawDirectInterleavedDrawCount(), 1);

        for (int start = 0; start < count; start += most) {
            int drawCount = Math.min(most, count - start);
            draws.limit(INTS_PER_DRAW * (start + drawCount)).position(INTS_PER_DRAW * start);
            pass.multiDrawIndexed(draws, 1, 0, drawCount);
        }

        draws.clear();
    }
}
