package com.thenathe.lightwork.lighting.rt;

import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

/** The {@code TracedSun} struct of traced_sun.glsl. While it is all zero, shaders use maps. */
final class SunRecord {
    static final int BYTES = 128;

    static final int HAS_ALL_MOBS = 1;
    static final int HAS_MOBS = 2;
    static final int ONLY_EDGES = 4;

    private SunRecord() {
    }

    static void clear(long target) {
        MemoryUtil.memSet(target, 0, BYTES);
    }

    /**
     * @param farScene the scene that far land has to itself, with {@code farSectionTable}, or 0
     * @param min   the corner of what is in the scene, relative to the camera, as {@code max} is
     * @param turn  how far and which way the light goes in one step of its rays, 0 while it stands still
     * @param phase how much of such a step it has gone, from 0 to 1
     */
    static void write(long target, long scene, long sectionTable, long farScene, long farSectionTable, long mobScene, long mobTable,
                      Vector3fc cameraInScene, float size,
                      Vector3fc min, float reach, Vector3fc max, int flags, int rays,
                      Vector3fc turn, float phase) {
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
        turn.getToAddress(target + 96);
        MemoryUtil.memPutFloat(target + 108, phase);
        MemoryUtil.memPutLong(target + 112, farScene);
        MemoryUtil.memPutLong(target + 120, farSectionTable);
    }
}
