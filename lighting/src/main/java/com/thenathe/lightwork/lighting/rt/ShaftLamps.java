package com.thenathe.lightwork.lighting.rt;

import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * The nearest ray traced lamps, as the light shafts read them ({@code lightwork:post/light_shafts}). A table of its own for
 * each frame, as lamps flicker and are placed relative to the camera.
 */
final class ShaftLamps implements AutoCloseable {
    /** The {@code ShaftLamps} struct, and one {@code ShaftLamp} in it. */
    static final int HEADER_BYTES = 48;
    static final int LAMP_BYTES = 32;
    // same as in light_shafts.fsh
    static final int MOST = 64;
    /** Blocks over which lamps fade out towards the first one that has no place in the table. */
    private static final double RANK_FADE = 6.0;
    /** The air around a lamp in the hand would light up all over the screen, so lamps this close to the camera have no shaft. */
    private static final double NEAREST = 1.0;
    private static final double NEAR_FADE = 2.0;

    private final TracedScene scene;
    private DeviceMemory.@Nullable Buffer table;
    private boolean isPlaced;

    ShaftLamps(TracedScene scene) {
        this.scene = scene;
    }

    /** Before the level is drawn, in every frame that wants them. */
    void place() {
        isPlaced = true;
    }

    /** Whether the frame that is being prepared wants them. Their rays find the blocks in their way themselves. */
    boolean isPlaced() {
        return isPlaced;
    }

    /** {@code visible} is sorted by distance. */
    void update(List<RaytracedLight> visible, Predicate<RaytracedLight> isReady, @Nullable MobScene mobs, LightFrame frame) {
        release();
        if (!isPlaced) {
            return;
        }
        isPlaced = false;

        List<RaytracedLight> lamps = new ArrayList<>();
        double end = Double.MAX_VALUE;
        for (RaytracedLight light : visible) {
            Float share = light.getTracedShare();
            if (light.castsOnly() || share == null || share <= 0.0F || !isReady.test(light)) {
                continue;
            }
            if (lamps.size() == MOST) {
                end = Math.sqrt(light.distanceSquared);
                break;
            }
            lamps.add(light);
        }
        if (lamps.isEmpty() || scene.structures.sceneAddress() == 0L) {
            return;
        }

        DeviceMemory.Buffer created = scene.memory.upload(HEADER_BYTES + (long) lamps.size() * LAMP_BYTES, DeviceMemory.STORAGE);
        table = created;
        BlockPos origin = scene.origin();
        writeHeader(created.mapped, scene.structures.sceneAddress(), scene.structures.sectionTableAddress(),
                mobs == null ? 0L : mobs.sceneAddress(), mobs == null ? 0L : mobs.tableAddress(),
                new Vector3f((float) (frame.camera.x - origin.getX()), (float) (frame.camera.y - origin.getY()), (float) (frame.camera.z - origin.getZ())),
                lamps.size());
        for (int i = 0; i < lamps.size(); i++) {
            RaytracedLight light = lamps.get(i);
            boolean hasMobs = mobs != null && mobs.covers(light);
            writeLamp(created.mapped + HEADER_BYTES + (long) i * LAMP_BYTES,
                    new Vector3f((float) (light.x - frame.camera.x), (float) (light.y - frame.camera.y), (float) (light.z - frame.camera.z)),
                    light.info.radius(), light.tracedColor(frame).mul(fade(Math.sqrt(light.distanceSquared), end)),
                    hasMobs ? mobs.maskFor(light) : 0);
        }
    }

    static float fade(double distance, double end) {
        return (float) (Math.clamp((distance - NEAREST) / NEAR_FADE, 0.0, 1.0) * Math.clamp((end - distance) / RANK_FADE, 0.0, 1.0));
    }

    static void writeHeader(long target, long scene, long sectionTable, long mobScene, long mobTable, Vector3fc cameraInScene, int count) {
        MemoryUtil.memPutLong(target, scene);
        MemoryUtil.memPutLong(target + 8, sectionTable);
        MemoryUtil.memPutLong(target + 16, mobScene);
        MemoryUtil.memPutLong(target + 24, mobTable);
        cameraInScene.getToAddress(target + 32);
        MemoryUtil.memPutInt(target + 44, count);
    }

    static void writeLamp(long target, Vector3fc position, float radius, Vector3fc color, int mobMask) {
        position.getToAddress(target);
        MemoryUtil.memPutFloat(target + 12, radius);
        color.getToAddress(target + 16);
        MemoryUtil.memPutInt(target + 28, mobMask);
    }

    /** 0 while there are none. */
    long address() {
        return table == null ? 0L : table.address;
    }

    private void release() {
        if (table != null) {
            table.release();
            table = null;
        }
    }

    @Override
    public void close() {
        release();
        isPlaced = false;
    }
}
