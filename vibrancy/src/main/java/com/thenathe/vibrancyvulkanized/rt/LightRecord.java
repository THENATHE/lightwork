package com.thenathe.vibrancyvulkanized.rt;

import org.lwjgl.system.MemoryUtil;

/** The {@code TracedLight} struct of ray_query_term.glsl. */
final class LightRecord {
    static final int BYTES = 48;

    private LightRecord() {
    }

    /**
     * The position is relative to the origin of the acceleration structure. {@code size} is the radius of the lamp, and only
     * matters with more than one ray, or with one that is shared. The addresses of mobs are 0 for a light that has none in its scene, {@code mobMask} is
     * which of them it meets.
     */
    static void write(long target, float x, float y, float z, long sectionTable, float size, int rays, long mobScene, long mobTable, int mobMask) {
        MemoryUtil.memPutFloat(target, x);
        MemoryUtil.memPutFloat(target + 4, y);
        MemoryUtil.memPutFloat(target + 8, z);
        MemoryUtil.memPutFloat(target + 12, size);
        MemoryUtil.memPutLong(target + 16, sectionTable);
        MemoryUtil.memPutLong(target + 24, mobScene);
        MemoryUtil.memPutLong(target + 32, mobTable);
        MemoryUtil.memPutInt(target + 40, rays);
        MemoryUtil.memPutInt(target + 44, mobMask);
    }
}
