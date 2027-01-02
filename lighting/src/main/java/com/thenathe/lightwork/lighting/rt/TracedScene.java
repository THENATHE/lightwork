package com.thenathe.lightwork.lighting.rt;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The world as rays see it, shared by the shadows of {@link RayQueryProvider} and by global illumination. The structure
 * covers the nearest lights, whether they are on screen or not, so that turning around doesn't change it. With
 * {@link #hasSurfaces}, {@link #hasLooks} or a ray traced sun it also covers what is around the camera.
 *
 * <p>Where a grid ray answers for every block, hardware rays only go to mobs, which have a scene of their own. Nothing of the
 * terrain is meshed or kept then: the structure is there with nothing in it, and every light is ready as it is.
 */
public final class TracedScene implements AutoCloseable {
    /** How far the camera can get from the origin, in blocks, before everything is placed again. Keeps floats precise. */
    private static final int MAX_ORIGIN_DISTANCE = 64;
    /**
     * How long the terrain stays once no ray asks about blocks any more. Some ask from one frame to the next, as the light
     * shafts do, and would have it built over and over.
     */
    private static final long KEEP_TERRAIN = TimeUnit.SECONDS.toNanos(10);

    /** Asks a tracer for the light on entities, and is told whether any light has changed. */
    @FunctionalInterface
    public interface EntityLighting {
        void light(SurfaceTracer tracer, boolean isLightChanging);
    }

    private final VulkanDevice device;
    private final boolean hasSurfaces;
    private final boolean hasLooks;
    final DeviceMemory memory;
    final AccelerationStructures structures;
    /** Always there while {@link #surfaces} are. */
    private @Nullable SurfaceTracer tracer;
    private @Nullable TracedSurfaces surfaces;
    private @Nullable TracedTerrain terrain;
    private boolean wantsTerrain;
    private long lastNeeded;
    /** Whether the structure was built with nothing in it, because nothing is wanted in it. */
    private boolean isEmpty;
    /** The lights of a structure without terrain, which are all ready. */
    private List<RaytracedLight> lightsWithoutTerrain = List.of();
    private final Set<RaytracedLight> readyWithoutTerrain = Collections.newSetFromMap(new IdentityHashMap<>());
    private BlockPos origin = BlockPos.ZERO;
    private boolean hasOrigin;
    private int generation;

    TracedScene(VulkanDevice device, boolean hasSurfaces, boolean hasLooks) {
        this.device = device;
        this.hasSurfaces = hasSurfaces;
        this.hasLooks = hasLooks;
        memory = new DeviceMemory(device, "ray tracing");
        structures = new AccelerationStructures(device, memory);
    }

    /** Beside the terrain in here, and with the same memory. Has to be closed before this. */
    MobScene createMobs() {
        return new MobScene(device, memory, structures);
    }

    boolean hasSurfaces() {
        return hasSurfaces;
    }

    /** Whether rays can tell what they meet looks like, which reflections need. */
    boolean hasLooks() {
        return hasLooks;
    }

    @Nullable TracedTerrain terrain() {
        return terrain;
    }

    /** Whether the structure is there without any terrain, as no ray asks about blocks. Rays to mobs go on as ever. */
    boolean isWithoutTerrain() {
        return isEmpty;
    }

    /** The lights that rays can be sent to once they are ready, nearest first. */
    List<RaytracedLight> chosenLights() {
        if (isEmpty) {
            return lightsWithoutTerrain;
        }
        return terrain == null ? List.of() : terrain.chosenLights();
    }

    /** Whether all that a ray to this light can meet is in the structure. */
    boolean isReady(RaytracedLight light) {
        if (isEmpty) {
            return readyWithoutTerrain.contains(light);
        }
        return terrain != null && terrain.isReady(light);
    }

    BlockPos origin() {
        return origin;
    }

    /** Changes when nothing of the old terrain can be traced against any more. */
    int generation() {
        return generation;
    }

    /**
     * Brings the structure up to date. Returns whether lights have to be looked at again. {@code isSunlit} is for rays to the sun
     * or moon, which need what is around the camera, or all that is in the open up to {@code sunReach} blocks away if that isn't 0.
     * {@code meetsBlocks} says whether any ray of this frame asks the structure about blocks. Without that, and without surfaces
     * or looks, there is no terrain in it.
     */
    boolean update(List<RaytracedLight> lights, boolean meetsBlocks, boolean isSunlit, int sunReach, LightFrame frame) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null) {
            return false;
        }
        if (terrain != null && terrain.isOutdated(client)) {
            closeTerrain();
        }

        long now = System.nanoTime();
        if (hasSurfaces || hasLooks || meetsBlocks) {
            wantsTerrain = true;
            lastNeeded = now;
        } else if (now - lastNeeded > KEEP_TERRAIN) {
            wantsTerrain = false;
        }
        SectionPos cameraSection = SectionPos.of(BlockPos.containing(frame.camera.x, frame.camera.y, frame.camera.z));
        if (!wantsTerrain) {
            return updateWithoutTerrain(lights, cameraSection);
        }
        // lights that were ready without terrain have to wait for theirs now
        boolean lightsChanged = isEmpty;
        isEmpty = false;
        lightsWithoutTerrain = List.of();
        readyWithoutTerrain.clear();

        if (hasSurfaces && surfaces == null) {
            if (tracer == null) {
                tracer = new SurfaceTracer(memory);
            }
            surfaces = new TracedSurfaces(memory);
        }
        if (terrain == null) {
            terrain = new TracedTerrain(client, level, structures, surfaces, hasLooks ? memory : null);
        }

        lightsChanged |= terrain.select(lights, cameraSection, isSunlit, sunReach);
        if (!hasOrigin || origin.distManhattan(cameraSection.origin()) > MAX_ORIGIN_DISTANCE) {
            hasOrigin = true;
            origin = cameraSection.origin();
            terrain.originChanged();
            lightsChanged = true;
        }

        boolean hasWork = terrain.update();
        boolean needsRecording = hasWork && terrain.needsRecording();
        if (surfaces != null && surfaces.needsRecording() || needsRecording) {
            var encoder = device.createCommandEncoder();
            VkCommandBuffer commands = encoder.allocateAndBeginTransientCommandBuffer();
            if (needsRecording) {
                terrain.record(commands, origin);
            }
            if (surfaces != null) {
                surfaces.record(commands, level);
            }
            DeviceMemory.check(VK12.vkEndCommandBuffer(commands), "end the ray tracing commands");
            GpuSections.push("hardware scene, blocks");
            encoder.execute(commands);
            GpuSections.pop();
        }

        if (hasWork || lightsChanged) {
            terrain.updateReadiness();
            return true;
        }
        return false;
    }

    /**
     * Drops the terrain if there is any, and keeps the lights, none of which has to wait for anything. Returns whether they
     * have to be looked at again.
     */
    private boolean updateWithoutTerrain(List<RaytracedLight> lights, SectionPos cameraSection) {
        boolean hasChanged = false;
        if (!hasOrigin || origin.distManhattan(cameraSection.origin()) > MAX_ORIGIN_DISTANCE) {
            hasOrigin = true;
            origin = cameraSection.origin();
            hasChanged = true;
        }
        if (!isEmpty) {
            closeTerrain();
            // the old sections would still be traced against otherwise
            var encoder = device.createCommandEncoder();
            VkCommandBuffer commands = encoder.allocateAndBeginTransientCommandBuffer();
            structures.buildEmptyScene(commands);
            DeviceMemory.check(VK12.vkEndCommandBuffer(commands), "end the ray tracing commands");
            GpuSections.push("hardware scene, blocks");
            encoder.execute(commands);
            GpuSections.pop();
            isEmpty = true;
            hasChanged = true;
        }
        if (!areSame(lights, lightsWithoutTerrain)) {
            lightsWithoutTerrain = lights;
            readyWithoutTerrain.clear();
            readyWithoutTerrain.addAll(lights);
            hasChanged = true;
        }
        return hasChanged;
    }

    private static boolean areSame(List<RaytracedLight> lights, List<RaytracedLight> others) {
        if (lights.size() != others.size()) {
            return false;
        }
        for (int i = 0; i < lights.size(); i++) {
            if (lights.get(i) != others.get(i)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Sends the rays of this frame for global illumination, after {@link #update}. {@code isVisible} tells which sections
     * were on screen lately.
     */
    public void updateSurfaces(BlockPos camera, LightSources sources, LongPredicate isVisible, EntityLighting entityLighting) {
        if (surfaces == null || tracer == null) {
            return;
        }
        tracer.setOrigin(origin);
        if (terrain == null) {
            return;
        }
        surfaces.schedule(terrain, camera, sources, isVisible, tracer);
        entityLighting.light(tracer, surfaces.raysLastFrame() > 0);
        tracer.draw(structures, sources, surfaces.tableAddress());
    }

    /** The light on surfaces. Null as long as there is none. */
    public @Nullable GpuTextureView getSurfaceLight() {
        return surfaces == null || tracer == null ? null : tracer.view();
    }

    public @Nullable GpuTextureView getEntityLight() {
        return tracer == null ? null : tracer.entityView();
    }

    /** The address of the table that finds the light on surfaces. */
    public long getSurfaceTable() {
        return surfaces == null ? 0L : surfaces.tableAddress();
    }

    void blockChanged(BlockPos pos) {
        if (terrain != null) {
            terrain.blockChanged(pos);
        }
    }

    void lightChanged(long section) {
        if (surfaces != null) {
            surfaces.lightChanged(section);
        }
        if (terrain != null) {
            terrain.lightChanged(section);
        }
    }

    void chunkLoaded(int chunkX, int chunkZ) {
        if (terrain != null) {
            terrain.chunkLoaded(chunkX, chunkZ);
        }
    }

    boolean isSettled() {
        return isEmpty || terrain != null && terrain.isSettled() && (surfaces == null || surfaces.isSettled());
    }

    String describe() {
        String ofTerrain = isEmpty ? "lights=" + lightsWithoutTerrain.size() + " no terrain, as no ray asks about blocks"
                : terrain == null ? "no terrain" : terrain.describe();
        String description = ofTerrain + " total=" + memory.liveBytes() / 1024 + " KB";
        if (surfaces == null || tracer == null) {
            return description;
        }
        return description + " " + surfaces.describe() + " textures=" + tracer.bytes() / 1024 + " KB pace="
                + "%.1f ns and %.2f ms".formatted(tracer.pace().nanosecondsPerRay(), tracer.pace().fixedNanoseconds() / 1.0e6);
    }

    /** The structure still has the old sections in it until it is built again, and nothing may trace against that. */
    private void closeTerrain() {
        if (terrain != null) {
            terrain.close();
            terrain = null;
        }
        if (surfaces != null) {
            surfaces.close();
            surfaces = null;
        }
        generation++;
    }

    /** Frames that are still being drawn can use all of it, so the game frees it together with their other resources. */
    @Override
    public void close() {
        closeTerrain();
        if (tracer != null) {
            tracer.close();
            tracer = null;
        }
        device.createCommandEncoder().queueForDestroy(() -> {
            structures.close();
            memory.close();
        });
    }
}
