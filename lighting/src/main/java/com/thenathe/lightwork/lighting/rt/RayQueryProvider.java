package com.thenathe.lightwork.lighting.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.EntityShadowMethod;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.render.BlockLightRenderer;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.LightShadowProvider;
import com.thenathe.lightwork.lighting.render.PushConstants;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Terrain shadows from a ray per pixel and light, through the structure in a {@link TracedScene}. With
 * {@link EntityShadowMethod#RAY_TRACED} the shadows of mobs near the closest lights as well, through a {@link MobScene}.
 * Where a grid ray goes first, that is all its rays are for, and the structure has no terrain in it.
 *
 * <p>The game can't bind acceleration structures or storage buffers, so the shader gets their addresses as push constants.
 */
final class RayQueryProvider implements LightShadowProvider {
    // same as in ray_query_term.glsl
    static final int FLAG_ONLY_EDGES = 8;
    private static final int FLAG_MOBS = 16;
    private static final int FLAG_CASTS_ONLY = 128;

    private final TracedScene scene;
    private final SunRays sun;
    private final ShaftLamps shaftLamps;
    private DeviceMemory.@Nullable Buffer lightTable;
    private final Map<RaytracedLight, Long> lightAddresses = new IdentityHashMap<>();
    /** How often each had moved when it was uploaded. */
    private final Map<RaytracedLight, Integer> movesByLight = new IdentityHashMap<>();
    private int generation;
    /** Null unless mobs are ray traced. */
    private @Nullable MobScene mobs;
    private final BindGroupLayout bindGroupLayout = BindGroupLayout.builder()
            .withUniform("u_TransmissionTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    RayQueryProvider(TracedScene scene) {
        this.scene = scene;
        this.generation = scene.generation();
        sun = new SunRays(scene);
        shaftLamps = new ShaftLamps(scene);
    }

    @Override
    public String getShaderDefine() {
        return "RAY_QUERY";
    }

    @Override
    public String getFragmentShader() {
        return "dynamic_light/render_ray_query";
    }

    @Override
    public BindGroupLayout getBindGroupLayout() {
        return bindGroupLayout;
    }

    @Override
    public boolean hasShadowData() {
        return true;
    }

    @Override
    public ShadowMethod method() {
        return ShadowMethod.RAYS;
    }

    @Override
    public @Nullable String unavailableReason() {
        return RayTracing.unavailableReason();
    }

    @Override
    public void update(List<RaytracedLight> lights, List<RaytracedLight> visible, LightFrame frame) {
        boolean haveChanged = scene.update(lights, lampsMeetBlocks() || sun.meetsBlocks(), sun.isPlaced(), sun.farReach(), frame);
        if (scene.generation() != generation) {
            generation = scene.generation();
            lightAddresses.clear();
        }
        updateMobs(visible, frame);
        // where the scene of mobs is can be different in every frame
        List<RaytracedLight> chosen = scene.chosenLights();
        if (haveChanged || mobs != null || hasMoved(chosen)) {
            uploadLights(chosen, scene.origin());
        }
        updateSun(frame);
        shaftLamps.update(visible, this::isReady, mobs, frame);
    }

    /** A failure costs only the sun's rays, whose shadows then come from maps again. */
    private void updateSun(LightFrame frame) {
        try {
            sun.update(mobs, frame);
        } catch (Throwable problem) {
            RayTracing.failSun(problem);
        }
    }

    /**
     * Whether a ray to a lamp can meet a block in this frame, which then has to be in the scene. With a grid ray first it
     * can't: only the mob whose box that one met is left to ask about. The rays of the light shafts have no grid ray before them.
     */
    private boolean lampsMeetBlocks() {
        boolean isGridFirst = LightingSettings.raysOnlyAtShadowEdges && GridRays.inUse() && !RayTracing.replacesMaps();
        return !isGridFirst || shaftLamps.isPlaced();
    }

    boolean hasMobs() {
        return mobs != null;
    }

    SunRays sun() {
        return sun;
    }

    ShaftLamps shaftLamps() {
        return shaftLamps;
    }

    /** With {@link #FLAG_ONLY_EDGES} there is a grid ray first, and a hardware ray only where the box of a mob is in its way. */
    static int flags(boolean hasMobs) {
        return (hasMobs ? FLAG_MOBS : 0) | (LightingSettings.raysOnlyAtShadowEdges ? FLAG_ONLY_EDGES : 0);
    }

    /**
     * For a lamp that adds no light. The block grid always answers for blocks, as many such lights are in the middle of
     * a hollow block, whose inner sides a hardware ray would meet.
     */
    static int flagsCastingOnly(boolean hasMobs) {
        return FLAG_CASTS_ONLY | FLAG_ONLY_EDGES | (hasMobs ? FLAG_MOBS : 0);
    }

    private boolean hasMoved(List<RaytracedLight> lights) {
        for (RaytracedLight light : lights) {
            if (movesByLight.getOrDefault(light, 0) != light.getMoves()) {
                return true;
            }
        }
        return false;
    }

    /** Follows the setting. A failure costs only the rays for mobs, whose shadows then come from shadow maps again. */
    private void updateMobs(List<RaytracedLight> visible, LightFrame frame) {
        if (!RayTracing.wantsMobs()) {
            closeMobs();
            return;
        }
        try {
            if (mobs != null) {
                mobs.setSunlit(sun.isPlaced());
            } else {
                MobScene created = scene.createMobs();
                mobs = created;
                EntityGeometry.readWith((batches, camera) -> created.read(batches, camera, BlockLightRenderer::reaches));
                // what is drawn in this frame was read before there was anyone to read it
                return;
            }
            mobs.update(visible, scene::isReady, scene.origin(), frame);
        } catch (Throwable problem) {
            RayTracing.failMobs(problem);
            closeMobs();
        }
    }

    private void closeMobs() {
        if (mobs != null) {
            EntityGeometry.readWith(null);
            MobScene old = mobs;
            mobs = null;
            old.close();
        }
    }

    MobScene.@Nullable Counts mobCounts() {
        return mobs == null ? null : mobs.counts();
    }

    String describeMobs() {
        return mobs == null ? "" : " " + mobs.describe();
    }

    /** The {@code TracedLight} structs of ray_query_term.glsl. */
    private void uploadLights(List<RaytracedLight> lights, BlockPos origin) {
        releaseLightTable();
        lightAddresses.clear();
        movesByLight.clear();
        if (lights.isEmpty()) {
            return;
        }

        DeviceMemory.Buffer table = scene.memory.upload((long) lights.size() * LightRecord.BYTES, DeviceMemory.STORAGE);
        lightTable = table;
        for (int i = 0; i < lights.size(); i++) {
            RaytracedLight light = lights.get(i);
            long offset = (long) i * LightRecord.BYTES;
            LightRecord.write(table.mapped + offset, (float) (light.x - origin.getX()), (float) (light.y - origin.getY()),
                    (float) (light.z - origin.getZ()), scene.structures.sectionTableAddress(),
                    mobs == null ? 0L : mobs.sceneAddress(), mobs == null ? 0L : mobs.tableAddress(),
                    mobs == null ? AccelerationStructures.MASK_ENTITIES : mobs.maskFor(light));
            movesByLight.put(light, light.getMoves());
            lightAddresses.put(light, table.address + offset);
        }
    }

    /** Null as long as there are no lamps. */
    @Nullable LampTable lampTable() {
        DeviceMemory.Buffer table = lightTable;
        if (table == null || scene.structures.sceneAddress() == 0L) {
            return null;
        }
        Map<RaytracedLight, Integer> numbers = new IdentityHashMap<>();
        lightAddresses.forEach((light, address) -> numbers.put(light, (int) ((address - table.address) / LightRecord.BYTES)));
        return new LampTable(scene.structures.sceneAddress(), table.address, numbers);
    }

    private void releaseLightTable() {
        if (lightTable != null) {
            lightTable.release();
            lightTable = null;
        }
    }

    @Override
    public boolean isReady(RaytracedLight light) {
        return scene.isReady(light) && lightAddresses.containsKey(light);
    }

    @Override
    public boolean hasEntityShadows(RaytracedLight light) {
        return mobs != null && mobs.covers(light) && isReady(light);
    }

    @Override
    public int bind(RenderPass pass, RaytracedLight light) {
        pass.setUniform("u_TransmissionTex",
                Minecraft.getInstance().getTextureManager().getTexture(Lighting.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        return flags(hasEntityShadows(light));
    }

    @Override
    public void writeShadowData(PushConstants constants, RaytracedLight light) {
        constants.longs(scene.structures.sceneAddress(), lightAddresses.get(light));
    }

    /** Sections keep track of their own changes. */
    @Override
    public void invalidate(RaytracedLight light) {
    }

    @Override
    public void release(RaytracedLight light) {
    }

    /** The structure stays, global illumination may still need it. */
    @Override
    public void close() {
        closeMobs();
        sun.close();
        shaftLamps.close();
        lightAddresses.clear();
        releaseLightTable();
    }
}
