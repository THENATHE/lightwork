package com.thenathe.lightwork.lighting.rt;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.render.EntityBatch;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.rt.MobStructures.Placement;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * Mobs, block entities and everything else in {@link EntityGeometry} as rays see it. Only exists while entity shadows come
 * from rays. The models are read each frame as they are made for drawing, so that whatever is worn, held or posed by another mod is in
 * it, and what {@link EntityGeometry} leaves out isn't.
 *
 * <p>Building has a time of its own from a {@link RayPace}. What doesn't fit keeps the pose it had, and lights that reach a mob
 * that was never built use shadow maps for one more frame.
 */
public final class MobScene implements AutoCloseable {
    /** For tests: the most triangles that are built in a frame, whatever the graphics card manages. */
    private static final int MOST_TRIANGLES = Integer.getInteger("lightwork.lighting.rt.mostMobTriangles", Integer.MAX_VALUE);

    /** Numbers of the last frame. {@code triangles} is of what was built, {@code bytes} of everything on the graphics card. */
    public record Counts(int mobs, int kept, int built, int triangles, int waiting, int lights, int textures, long bytes) {
        public static final Counts NONE = new Counts(0, 0, 0, 0, 0, 0, 0, 0);
    }

    private final VulkanDevice device;
    private final DeviceMemory memory;
    private final MobModels models = new MobModels();
    private final MobStructures structures;
    private final MobTextures textures;
    private final RayPace pace = new RayPace();
    private final RayTimer timer = new RayTimer(pace);
    private @Nullable ClientLevel level;

    /** What was read in this frame. */
    private final Map<EntityGeometry.Entry, MobModel> modelsByEntry = new IdentityHashMap<>();
    /** Those with something in them that couldn't be read, such as another mod's vertex format. */
    private final Set<EntityGeometry.Entry> unreadable = new ReferenceOpenHashSet<>();
    private @Nullable Throwable readProblem;

    private final Set<RaytracedLight> lit = new ReferenceOpenHashSet<>();
    private boolean isSunlit;
    private boolean coversSun;
    private boolean hasMobsInSun;
    private final MobMasks masks = new MobMasks();
    private Counts counts = Counts.NONE;

    private final float[] corners = new float[12];
    private final float[] uvs = new float[8];

    MobScene(VulkanDevice device, DeviceMemory memory, AccelerationStructures terrain) {
        this.device = device;
        this.memory = memory;
        structures = new MobStructures(device, memory, terrain);
        textures = new MobTextures(memory);
    }

    /** Whether the sun or moon needs the mobs as well, from the next frame on. */
    void setSunlit(boolean isSunlit) {
        this.isSunlit = isSunlit;
    }

    /** An {@link EntityGeometry.ModelReader}. {@code reach} tells whether any light could reach a box. */
    void read(Collection<EntityBatch> batches, Vec3 camera, Predicate<AABB> reach) {
        // this is in the middle of what the shadow maps need as well
        try {
            beginRead();
            for (EntityBatch batch : batches) {
                for (int part = 0; part < batch.size(); part++) {
                    EntityGeometry.Entry entry = batch.entry(part);
                    int mask = entry.castsInBlockLight() && reach.test(entry.bounds) ? AccelerationStructures.MASK_ENTITIES : 0;
                    if (isSunlit && isInSun(entry, camera)) {
                        mask |= AccelerationStructures.MASK_SUN_ENTITIES;
                    }
                    if (mask != 0) {
                        read(batch, part, camera, mask);
                    }
                }
            }
        } catch (Throwable problem) {
            readProblem = problem;
        }
    }

    /** The same that the sun's own map has in it. */
    private static boolean isInSun(EntityGeometry.Entry entry, Vec3 camera) {
        double distance = LightingSettings.skyLightEntityShadowDistance;
        return entry.castsInSkyLight() && entry.bounds.distanceToSqr(camera) <= distance * distance;
    }

    private void beginRead() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != level) {
            // the same numbers are other entities there
            level = current;
            models.clear(MobScene::release);
        }
        models.begin();
        modelsByEntry.clear();
        unreadable.clear();
    }

    private void read(EntityBatch batch, int part, Vec3 camera, int mask) {
        EntityGeometry.Entry entry = batch.entry(part);
        VertexFormat format = batch.key.format();
        VertexFormatElement position = format.getElement("Position");
        VertexFormatElement uv = format.getElement("UV0");
        VertexFormatElement color = format.getElement("Color");
        if (position == null || position.format() != GpuFormat.RGB32_FLOAT || uv == null || uv.format() != GpuFormat.RG32_FLOAT
                || color != null && color.format() != GpuFormat.RGBA8_UNORM) {
            unreadable.add(entry);
            return;
        }

        Vec3 center = entry.bounds.getCenter();
        Object key = entry.entityId == EntityGeometry.NO_ENTITY ? BlockPos.containing(center) : (Object) entry.entityId;
        MobModel model = models.add(key, center);
        model.mask |= mask;
        model.entityId = entry.entityId;
        modelsByEntry.put(entry, model);

        MobTextures.Entry texture = textures.get(batch.key.texture());
        float offsetX = (float) (camera.x - center.x);
        float offsetY = (float) (camera.y - center.y);
        float offsetZ = (float) (camera.z - center.z);
        int stride = format.getVertexSize();
        batch.read(part, vertices -> {
            int start = vertices.position();
            for (int quad = 0; quad < vertices.remaining() / stride / 4; quad++) {
                int first = start + quad * 4 * stride;
                for (int corner = 0; corner < 4; corner++) {
                    int vertex = first + corner * stride;
                    corners[corner * 3] = vertices.getFloat(vertex + position.offset()) + offsetX;
                    corners[corner * 3 + 1] = vertices.getFloat(vertex + position.offset() + 4) + offsetY;
                    corners[corner * 3 + 2] = vertices.getFloat(vertex + position.offset() + 8) + offsetZ;
                    uvs[corner * 2] = vertices.getFloat(vertex + uv.offset());
                    uvs[corner * 2 + 1] = vertices.getFloat(vertex + uv.offset() + 4);
                }
                addQuad(model.pose, batch, texture, color == null ? -1 : readColor(vertices, first + color.offset()));
            }
        });
    }

    /** Red in the lowest byte, whichever way round the buffer is. */
    private static int readColor(ByteBuffer vertices, int offset) {
        return ARGB.color(vertices.get(offset + 3) & 0xFF, vertices.get(offset + 2) & 0xFF, vertices.get(offset + 1) & 0xFF, vertices.get(offset) & 0xFF);
    }

    private void addQuad(MobPose pose, EntityBatch batch, MobTextures.Entry texture, int color) {
        MobTexels texels = texture.texels();
        boolean castsTint = batch.key.castsTint();
        if (texels == null) {
            // Known in a few frames. Until then a cutout stops light, and what would tint it is left out.
            if (!castsTint) {
                pose.addSolid(corners);
            }
            return;
        }

        float alpha = (color >>> 24) / 255.0F;
        if (texels.greatestAlpha(uvs) * alpha < EntityGeometry.CUTOUT) {
            return;
        }
        if (texels.leastAlpha(uvs) * alpha >= batch.getShadowCutoff()) {
            pose.addSolid(corners);
        } else {
            pose.addOther(corners, uvs, color, texture.address(), texels.width, texels.height, castsTint ? MobPose.KIND_TINT : MobPose.KIND_CUTOUT);
        }
    }

    /**
     * Builds what is new or has moved, and decides which of the {@code lights} get their entity shadows from here. Those are
     * nearest first, {@code isTraced} tells which of them rays are ready for.
     */
    void update(List<RaytracedLight> lights, Predicate<RaytracedLight> isTraced, BlockPos origin, LightFrame frame) {
        if (readProblem != null) {
            Throwable problem = readProblem;
            readProblem = null;
            throw new IllegalStateException("the models could not be read: " + problem, problem);
        }
        if (EntityGeometry.getEntries().isEmpty()) {
            // nobody was there to read
            beginRead();
        }

        textures.update();
        Vec3 camera = new Vec3(frame.camera.x, frame.camera.y, frame.camera.z);
        int mostTriangles = Math.min(pace.rays(Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks() / 20.0F, RayPace.Effort.CALM), MOST_TRIANGLES);
        List<MobModel> outdated = models.chooseOutdated(camera, mostTriangles);
        int triangles = 0;
        for (MobModel model : outdated) {
            triangles += model.pose.triangles();
        }

        VkCommandBuffer commands = null;
        var encoder = device.createCommandEncoder();
        if (!outdated.isEmpty() || textures.hasArrived()) {
            if (!outdated.isEmpty()) {
                timer.start();
            }
            commands = encoder.allocateAndBeginTransientCommandBuffer();
            textures.upload(commands);
            structures.build(commands, outdated);
            outdated.forEach(models::onBuilt);
        }

        masks.clear();
        for (RaytracedLight light : lights) {
            if (!light.hiddenEntities().isEmpty()) {
                masks.hide(light, light.hiddenEntities(), reachedBy(light));
            }
        }
        List<Placement> placements = new ArrayList<>();
        for (MobModel model : models.present()) {
            Placement placement = MobStructures.place(model, origin.getX(), origin.getY(), origin.getZ(), masks.ofMob(model.entityId, model.mask));
            if (placement != null) {
                placements.add(placement);
            }
        }
        if (structures.needsScene(placements, !outdated.isEmpty())) {
            if (commands == null) {
                commands = encoder.allocateAndBeginTransientCommandBuffer();
            }
            structures.buildScene(commands, placements);
        }
        if (commands != null) {
            DeviceMemory.check(VK12.vkEndCommandBuffer(commands), "end the commands for mobs");
            GpuSections.push("hardware scene, mobs");
            encoder.execute(commands);
            GpuSections.pop();
        }
        if (!outdated.isEmpty()) {
            timer.stop(triangles);
        }

        models.forgetOld(MobScene::release);
        chooseLights(lights, isTraced);
        coversSun = isSunlit && hasAllInSun(camera);
        hasMobsInSun = placements.stream().anyMatch(placement -> (placement.mask() & AccelerationStructures.MASK_SUN_ENTITIES) != 0);
        long bytes = structures.bytes() + textures.bytes() + models.bytes();
        counts = new Counts(placements.size(), models.size(), outdated.size(), triangles, models.waiting(), lit.size(), textures.size(), bytes);
    }

    private static void release(MobModel model) {
        if (model.structure != null) {
            model.structure.release();
            model.structure = null;
        }
    }

    /** The same lights that would get entity shadow maps, as far as all that is near them is here. */
    private void chooseLights(List<RaytracedLight> lights, Predicate<RaytracedLight> isTraced) {
        lit.clear();
        double distance = LightingSettings.entityShadowDistance;
        for (RaytracedLight light : lights) {
            if (lit.size() >= LightingSettings.maxEntityShadowLights || light.distanceSquared > distance * distance) {
                break;
            }
            if (isTraced.test(light) && masks.canHide(light, light.hiddenEntities()) && hasAllAround(light)) {
                lit.add(light);
            }
        }
    }

    private static IntSet reachedBy(RaytracedLight light) {
        IntSet reached = new IntOpenHashSet();
        for (EntityGeometry.Entry entry : EntityGeometry.getEntries()) {
            if (entry.isReachedBy(light)) {
                reached.add(entry.entityId);
            }
        }
        return reached;
    }

    private boolean hasAllAround(RaytracedLight light) {
        boolean isReached = false;
        for (EntityGeometry.Entry entry : EntityGeometry.getEntries()) {
            if (!entry.hasDraws() || !entry.castsInBlockLight() || light.isHidden(entry.entityId) || !entry.isReachedBy(light)) {
                continue;
            }
            if (!isReady(entry)) {
                // without maps, all others would go without a shadow until this one is there
                if (RayTracing.replacesMaps()) {
                    continue;
                }
                return false;
            }
            isReached = true;
        }
        return isReached;
    }

    private boolean hasAllInSun(Vec3 camera) {
        for (EntityGeometry.Entry entry : EntityGeometry.getEntries()) {
            if (entry.hasDraws() && isInSun(entry, camera) && !isReady(entry)) {
                return false;
            }
        }
        return true;
    }

    private boolean isReady(EntityGeometry.Entry entry) {
        MobModel model = modelsByEntry.get(entry);
        return model != null && model.isReady() && !unreadable.contains(entry);
    }

    /** Whether rays have the shadows of all entities in the sun in this frame, even if there are none. */
    boolean coversSun() {
        return coversSun;
    }

    /** Without any, there may be no scene to send rays through. */
    boolean hasMobsInSun() {
        return hasMobsInSun;
    }

    /** Whether rays have the shadows of all entities near a light in this frame. */
    boolean covers(RaytracedLight light) {
        return lit.contains(light);
    }

    /** What rays towards a light have to look for, so that they don't meet what it leaves out. */
    int maskFor(RaytracedLight light) {
        return masks.ofLight(light);
    }

    long sceneAddress() {
        return structures.sceneAddress();
    }

    long tableAddress() {
        return structures.tableAddress();
    }

    Counts counts() {
        return counts;
    }

    String describe() {
        return "mobs=" + counts.mobs + "/" + counts.kept + " built=" + counts.built + " (" + counts.triangles + " triangles) waiting=" + counts.waiting
                + " lights=" + counts.lights + " textures=" + counts.textures + " " + counts.bytes / 1024 + " KB";
    }

    @Override
    public void close() {
        models.clear(MobScene::release);
        structures.close();
        textures.close();
        timer.close();
        lit.clear();
        modelsByEntry.clear();
        unreadable.clear();
    }
}
