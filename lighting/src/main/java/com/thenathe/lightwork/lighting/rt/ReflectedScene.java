package com.thenathe.lightwork.lighting.rt;

import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.render.LightFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * What the world's shaders need to send rays from what mirrors, in a record of its own for each frame. As with
 * {@link SunRays} shaders are given its address before the level is drawn, and it is filled in once the scene of the frame is
 * known. While it is empty they look on the screen only.
 */
final class ReflectedScene implements AutoCloseable {
    /** The {@code TracedReflections} struct of traced_reflections.glsl. */
    private static final int BYTES = 64;

    private final TracedScene scene;
    private DeviceMemory.@Nullable Buffer record;
    private float reach;
    private boolean isPlaced;

    private @Nullable TracedTerrain coveredTerrain;
    private long coveredVersion;
    private @Nullable SectionPos coveredCenter;
    private @Nullable SunCoverage coverage;

    ReflectedScene(TracedScene scene) {
        this.scene = scene;
    }

    /** Before the level is drawn. Returns the address of the record. */
    long place(float reach) {
        this.reach = reach;
        release();
        DeviceMemory.Buffer created = scene.memory.upload(BYTES, DeviceMemory.STORAGE);
        MemoryUtil.memSet(created.mapped, 0, BYTES);
        record = created;
        isPlaced = true;
        return created.address;
    }

    /** Fills in the record, once nothing about the scene changes any more in this frame. */
    void update(LightFrame frame) {
        TracedTerrain terrain = scene.terrain();
        if (!isPlaced || record == null || terrain == null || scene.structures.sceneAddress() == 0L) {
            isPlaced = false;
            return;
        }
        isPlaced = false;
        updateCoverage(terrain, SectionPos.of(BlockPos.containing(frame.camera.x, frame.camera.y, frame.camera.z)));
        if (coverage == null) {
            return;
        }

        BlockPos origin = scene.origin();
        long target = record.mapped;
        MemoryUtil.memPutLong(target, scene.structures.sceneAddress());
        MemoryUtil.memPutLong(target + 8, scene.structures.sectionTableAddress());
        relative(frame, origin.getX(), origin.getY(), origin.getZ()).negate().getToAddress(target + 16);
        relative(frame, coverage.minX() * 16, coverage.minY() * 16, coverage.minZ() * 16).getToAddress(target + 32);
        relative(frame, coverage.maxX() * 16 + 16, coverage.maxY() * 16 + 16, coverage.maxZ() * 16 + 16).getToAddress(target + 48);
        MemoryUtil.memPutFloat(target + 28, reach);
    }

    private void updateCoverage(TracedTerrain terrain, SectionPos center) {
        if (terrain == coveredTerrain && terrain.buildVersion() == coveredVersion && center.equals(coveredCenter) && coverage != null) {
            return;
        }
        coverage = SunCoverage.around(center, terrain::isBuiltWithLooks);
        coveredTerrain = terrain;
        coveredVersion = terrain.buildVersion();
        coveredCenter = center;
    }

    /** Relative to the camera. */
    private static Vector3f relative(LightFrame frame, double x, double y, double z) {
        return new Vector3f((float) (x - frame.camera.x), (float) (y - frame.camera.y), (float) (z - frame.camera.z));
    }

    String describe() {
        if (coverage == null) {
            return " reflections=nothing yet";
        }
        return " reflections=%dx%dx%d sections".formatted(coverage.maxX() - coverage.minX() + 1, coverage.maxY() - coverage.minY() + 1,
                coverage.maxZ() - coverage.minZ() + 1);
    }

    private void release() {
        if (record != null) {
            record.release();
            record = null;
        }
    }

    @Override
    public void close() {
        release();
        coverage = null;
        isPlaced = false;
    }
}
