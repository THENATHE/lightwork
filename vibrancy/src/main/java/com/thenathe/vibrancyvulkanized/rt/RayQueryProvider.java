package com.thenathe.vibrancyvulkanized.rt;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.headroom.vulkan.DeviceMemory;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.vibrancyvulkanized.EntityShadowMethod;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.render.BlockLightRenderer;
import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import com.thenathe.vibrancyvulkanized.render.LightShadowProvider;
import com.thenathe.vibrancyvulkanized.render.PushConstants;
import com.thenathe.vibrancyvulkanized.render.ShadowMapProvider;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.RaytracedLight;
import org.jspecify.annotations.Nullable;

/**
 * Terrain shadows from one or more rays per pixel and light, through the structure in a {@link TracedScene}. With
 * {@link EntityShadowMethod#RAY_TRACED} the shadows of mobs near the closest lights as well, through a {@link MobScene}.
 *
 * <p>The game can't bind acceleration structures or storage buffers, so the shader gets their addresses as push constants.
 */
final class RayQueryProvider implements LightShadowProvider {
    // same as in ray_query_term.glsl
    private static final int FLAG_ONLY_EDGES = 8;
    private static final int FLAG_MOBS = 16;
    private static final int FLAG_SOFT = 32;
    private static final int FLAG_SHARED = 64;

    /** How large a lamp is, in blocks, for a single ray where shadows are softer with distance. The flame of a torch is about as wide. */
    private static final float SMALL_LAMP = 0.07F;

    private final TracedScene scene;
    private final ShadowMapProvider maps;
    private final SunRays sun;
    private final ShaftLamps shaftLamps;
    private DeviceMemory.@Nullable Buffer lightTable;
    private final Map<RaytracedLight, Long> lightAddresses = new IdentityHashMap<>();
    /** How often each had moved when it was uploaded. */
    private final Map<RaytracedLight, Integer> movesByLight = new IdentityHashMap<>();
    private int generation;
    /** Null unless mobs are ray traced. */
    private @Nullable MobScene mobs;
    private int raysPerShadow = VibrancySettings.raysPerShadow;
    private float lightSize = wantedLightSize();
    private final BindGroupLayout bindGroupLayout = BindGroupLayout.builder()
            .withUniform("u_TransmissionTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    RayQueryProvider(TracedScene scene, ShadowMapProvider maps) {
        this.scene = scene;
        this.maps = maps;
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
        return "raytraced_light/render_ray_query";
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
        boolean haveChanged = scene.update(lights, sun.isPlaced(), sun.farReach(), frame);
        if (scene.generation() != generation) {
            generation = scene.generation();
            lightAddresses.clear();
        }
        updateMobs(visible, frame);
        boolean isShapeNew = raysPerShadow != VibrancySettings.raysPerShadow || lightSize != wantedLightSize();
        raysPerShadow = VibrancySettings.raysPerShadow;
        lightSize = wantedLightSize();
        // where the scene of mobs is can be different in every frame
        TracedTerrain terrain = scene.terrain();
        List<RaytracedLight> chosen = terrain == null ? List.of() : terrain.chosenLights();
        if (haveChanged || isShapeNew || mobs != null || hasMoved(chosen)) {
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

    /** The setting for the size is for more than one ray. */
    private static float wantedLightSize() {
        return VibrancySettings.raysPerShadow > 1 ? VibrancySettings.shadowLightSize : SMALL_LAMP;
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

    static int flags(boolean hasMobs, boolean isSoft, boolean isShared) {
        return (hasMobs ? FLAG_MOBS : 0) | (isSoft ? FLAG_SOFT : 0) | (isShared ? FLAG_SHARED : 0);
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
        TracedTerrain terrain = scene.terrain();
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
            mobs.update(visible, light -> terrain != null && terrain.isReady(light), scene.origin(), frame);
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
                    (float) (light.z - origin.getZ()), scene.structures.sectionTableAddress(), lightSize, raysPerShadow,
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
        TracedTerrain terrain = scene.terrain();
        return terrain != null && terrain.isReady(light) && lightAddresses.containsKey(light);
    }

    @Override
    public boolean hasEntityShadows(RaytracedLight light) {
        return mobs != null && mobs.covers(light) && isReady(light);
    }

    @Override
    public int bind(RenderPass pass, RaytracedLight light) {
        pass.setUniform("u_TransmissionTex",
                Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        int flags = maps.bindDepths(pass, light);
        if (hasEntityShadows(light)) {
            flags |= FLAG_MOBS;
        }
        if (raysPerShadow > 1) {
            flags |= FLAG_SOFT;
        }
        if (VibrancySettings.smoothRays) {
            flags |= FLAG_SHARED;
        }
        // a map that is waiting to be redrawn could be wrong about what changed
        return VibrancySettings.raysOnlyAtShadowEdges && !maps.isDirty(light) ? flags | FLAG_ONLY_EDGES : flags;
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
