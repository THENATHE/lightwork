package com.thenathe.vibrancyvulkanized.rt;

import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

/** The {@code TracedSun} struct of traced_sun.glsl. While it is all zero, shaders use maps. */
final class SunRecord {
    static final int BYTES = 96;

    static final int HAS_ALL_MOBS = 1;
    static final int HAS_MOBS = 2;
    static final int ONLY_EDGES = 4;

    private SunRecord() {
    }

    static void clear(long target) {
        MemoryUtil.memSet(target, 0, BYTES);
    }

    /** {@code min} and {@code max} are the corners of what is in the scene, relative to the camera. */
    static void write(long target, long scene, long sectionTable, long mobScene, long mobTable, Vector3fc cameraInScene, float size,
                      Vector3fc min, float reach, Vector3fc max, int flags, int rays) {
        MemoryUtil.memPutLong(target, scene);
        MemoryUtil.memPutLong(target + 8, sectionTable);
        MemoryUtil.memPutLong(target + 16, mobScene);
        MemoryUtil.memPutLong(target + 24, mobTable);
        cameraInScene.getToAddress(target + 32);
        MemoryUtil.memPutFloat(target + 44, size);
        min.getToAddress(target + 48);
        MemoryUtil.memPutFloat(target + 60, reach);
        max.getToAddress(target + 64);
        MemoryUtil.memPutInt(target + 76, flags);
        MemoryUtil.memPutInt(target + 80, rays);
    }
}
