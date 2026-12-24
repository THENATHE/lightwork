package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.RaytracedLight;
import net.typho.vibrancy.util.ShadowMap;
import org.jspecify.annotations.Nullable;

/**
 * Renders the terrain around every light into six 90 degree views. Each light has a map of solid blocks, and one of
 * translucent blocks with their colour if there are any.
 */
public final class ShadowMapProvider implements LightShadowProvider {
    // 1 is taken by entity shadows
    private static final int FLAG_TRANSLUCENT = 2;
    /** The bits above all flags are a {@link ShadowMapSlots.Slot}. */
    private static final int PLACE_SHIFT = 6;
    /** How far from the camera, in blocks, animated textures are kept up to date. */
    private static final int ANIMATION_DISTANCE = 32;
    /** Lights beyond those that can be drawn whose maps are kept, so that a small step or turn needs no new ones. */
    private static final int SPARE_LIGHTS = 64;

    private static final List<TerrainRenderPass> TRANSLUCENT_PASSES = List.of(DefaultTerrainRenderPasses.TRANSLUCENT);

    private static final class Maps {
        ShadowMapSlots.@Nullable Slot solid;
        ShadowMapSlots.@Nullable Slot translucent;
        boolean solidDirty = true;
        boolean translucentDirty = true;
        long lastAnimated = Long.MIN_VALUE;

        boolean isDirty() {
            return solidDirty || translucentDirty;
        }
    }

    private record FaceDraws(RenderRegion region, int face, DrawList list) {
    }

    private final Map<RaytracedLight, Maps> mapsByLight = new IdentityHashMap<>();
    private final ShadowMapPages solidPages = new ShadowMapPages(false, "Light shadow maps");
    private final ShadowMapPages translucentPages = new ShadowMapPages(true, "Light tint maps");
    private final BindGroupLayout bindGroupLayout = BindGroupLayout.builder()
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentColorTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    private int solidChanges;
    private boolean ignoreBudget;
    private int updatedMaps;

    // lights next to each other in the list are mostly in the same textures, and every change is another descriptor set
    private @Nullable ShadowMap boundSolid;
    private @Nullable ShadowMap boundTranslucent;
    private @Nullable ShadowMap boundColor;

    public int getUpdatedMaps() {
        return updatedMaps;
    }

    @Override
    public String getShaderDefine() {
        return "SHADOW_MAPS";
    }

    @Override
    public BindGroupLayout getBindGroupLayout() {
        return bindGroupLayout;
    }

    @Override
    public ShadowMethod method() {
        return ShadowMethod.REALTIME_MAP;
    }

    @Override
    public @Nullable String unavailableReason() {
        return null;
    }

    @Override
    public void update(List<RaytracedLight> lights, List<RaytracedLight> visible, LightFrame frame) {
        ShadowMap.getEmpty(); // has to exist before the render pass that binds it
        updatedMaps = 0;

        int kept = Math.min(lights.size(), HiddenLight.isLeftOut() ? VibrancySettings.maxRaytracedLights + SPARE_LIGHTS : VibrancySettings.maxRaytracedLights * 2);

        if (kept < lights.size()) {
            Set<RaytracedLight> onScreen = Collections.newSetFromMap(new IdentityHashMap<>());
            onScreen.addAll(visible);

            for (RaytracedLight light : lights.subList(kept, lights.size())) {
                if (!onScreen.contains(light)) {
                    release(light);
                    light.setNeedsMapAtOnce(HiddenLight.isLeftOut());
                }
            }
        }

        // the visible ones first, the rest gets what is left so that turning around doesn't show unlit places
        int budget = VibrancySettings.shadowMapUpdatesPerFrame;

        if (ignoreBudget) {
            budget = Math.max(visible.size(), budget);
            ignoreBudget = false;
        }

        int left = updateDirty(visible, visible.size(), budget);
        updateDirty(lights, kept, left);
        updateAnimated(visible, frame);
    }

    /** Goes through the first {@code count} lights and returns what is left of the {@code budget}. */
    private int updateDirty(List<RaytracedLight> lights, int count, int budget) {
        int left = budget;

        for (int index = 0; index < count && left > 0; index++) {
            RaytracedLight light = lights.get(index);
            Maps maps = mapsByLight.get(light);

            if (maps == null) {
                maps = new Maps();
                mapsByLight.put(light, maps);
            }

            if (maps.isDirty()) {
                updateStatic(light, maps);
                left--;
            }
        }

        return left;
    }

    /** For a light that moved, right away and whatever else there is to do in this frame. */
    public void redraw(RaytracedLight light) {
        Maps maps = mapsByLight.computeIfAbsent(light, unknown -> new Maps());
        maps.solidDirty = true;
        maps.translucentDirty = true;
        updateStatic(light, maps);
    }

    private void updateAnimated(List<RaytracedLight> visible, LightFrame frame) {
        int budget = VibrancySettings.animatedShadowMapUpdatesPerFrame;

        for (RaytracedLight light : visible) {
            if (budget <= 0 || light.distanceSquared > ANIMATION_DISTANCE * ANIMATION_DISTANCE) {
                break;
            }

            Maps maps = mapsByLight.get(light);

            if (maps == null || light.getAnimatedTextures().isEmpty() || maps.solid == null || maps.isDirty() || maps.lastAnimated == frame.gameTime) {
                continue;
            }

            maps.lastAnimated = frame.gameTime;
            maps.solidDirty = light.getAnimatedCutout();
            maps.translucentDirty = true;
            updateStatic(light, maps);
            budget--;
        }
    }

    private void updateStatic(RaytracedLight light, Maps maps) {
        if (maps.solidDirty) {
            List<FaceDraws> draws = collectDraws(light, Vibrancy.solidPasses, true);

            if (maps.solid == null) {
                maps.solid = solidPages.acquire();
                solidChanges++;
            }

            draw(light, solidPages, maps.solid, draws, "solid");
            maps.solidDirty = maps.solid == null;
        }

        if (maps.translucentDirty) {
            List<FaceDraws> draws = light.isTinted() ? collectDraws(light, TRANSLUCENT_PASSES, false) : List.of();

            if (draws.isEmpty()) {
                if (maps.translucent != null) {
                    translucentPages.release(maps.translucent);
                    maps.translucent = null;
                }
            } else {
                if (maps.translucent == null) {
                    maps.translucent = translucentPages.acquire();
                }

                draw(light, translucentPages, maps.translucent, draws, "translucent");
            }

            maps.translucentDirty = false;
        }

        light.numUpdates++;
        updatedMaps++;
    }

    /** What each of the six views can see. */
    private static List<FaceDraws> collectDraws(RaytracedLight light, List<TerrainRenderPass> passes, boolean cullFacings) {
        List<FaceDraws> draws = new ArrayList<>();

        for (Map.Entry<RenderRegion, List<RenderSection>> entry : light.getSections().entrySet()) {
            RenderRegion region = entry.getKey();

            for (int face = 0; face < CubeShadowProjection.FACES; face++) {
                for (TerrainRenderPass pass : passes) {
                    SectionRenderDataStorage storage = region.getStorage(pass);

                    if (storage == null) {
                        continue;
                    }

                    for (RenderSection section : entry.getValue()) {
                        long pMeshData = storage.getDataPointer(section.getSectionIndex());
                        int mask = SectionRenderDataUnsafe.getSliceMask(pMeshData);

                        if (cullFacings) {
                            mask &= DefaultChunkRenderer.getVisibleFaces(
                                    light.pos.getX(), light.pos.getY(), light.pos.getZ(), section.getChunkX(), section.getChunkY(), section.getChunkZ());
                        }

                        if (mask != 0 && isInFace(light, section, face)) {
                            DrawList.Builder.add(pMeshData, mask);
                        }
                    }
                }

                DrawList list = DrawList.Builder.build();

                if (list != null) {
                    draws.add(new FaceDraws(region, face, list));
                }
            }
        }

        return draws;
    }

    /** With one block of slack for models that reach out of their section. */
    private static boolean isInFace(RaytracedLight light, RenderSection section, int face) {
        return CubeShadowProjection.isInFace(
                face,
                section.getOriginX() - 1 - light.x,
                section.getOriginY() - 1 - light.y,
                section.getOriginZ() - 1 - light.z,
                section.getOriginX() + 17 - light.x,
                section.getOriginY() + 17 - light.y,
                section.getOriginZ() + 17 - light.z);
    }

    /** Does nothing without a {@code slot}, for when there is no room left. */
    private static void draw(RaytracedLight light, ShadowMapPages pages, ShadowMapSlots.@Nullable Slot slot, List<FaceDraws> draws, String type) {
        QuadIndices.upload();

        if (slot != null) {
            pages.update(slot, () -> "Update light " + type + " shadow map", pass -> drawFaces(pass, light, slot, pages.page(slot).hasColor, draws));
        }

        for (FaceDraws draw : draws) {
            draw.list.close();
        }
    }

    private static void drawFaces(RenderPass pass, RaytracedLight light, ShadowMapSlots.Slot slot, boolean hasColor, List<FaceDraws> draws) {
        if (!LightPipelines.use(pass, LightPipelines.blockLightShadowMap(hasColor, null))) {
            return;
        }

        pass.setUniform(
                "u_BlockTex",
                Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        QuadIndices.bind(pass);

        for (FaceDraws draw : draws) {
            RenderRegion region = draw.region;
            RenderRegion.DeviceResources resources = region.getResources();

            if (resources == null) {
                continue;
            }

            pass.setViewport(slot.x() + draw.face * CubeShadowProjection.FACE_SIZE, slot.y(), CubeShadowProjection.FACE_SIZE, CubeShadowProjection.FACE_SIZE);
            PushConstants.begin()
                    .vec4(
                            (float) (region.getOriginX() - light.x),
                            (float) (region.getOriginY() - light.y),
                            (float) (region.getOriginZ() - light.z),
                            light.info.radius())
                    .vec4(draw.face, 0.0F, 0.0F, 0.0F)
                    .push(pass);
            pass.setVertexBuffer(0, resources.getGeometryBuffer().slice());
            draw.list.draw(pass);
        }
    }

    @Override
    public boolean isReady(RaytracedLight light) {
        return getSolidSlot(light) != null;
    }

    /** Hands out every light that {@link #isReady}, on screen or not. */
    public void forEachReady(Consumer<RaytracedLight> output) {
        mapsByLight.forEach((light, maps) -> {
            if (maps.solid != null) {
                output.accept(light);
            }
        });
    }

    /** Another number whenever {@link #forEachReady} hands out others than before. */
    public int getSolidChanges() {
        return solidChanges;
    }

    /** Where the map of solid blocks is, null if there is none yet. */
    public ShadowMapSlots.@Nullable Slot getSolidSlot(RaytracedLight light) {
        Maps maps = mapsByLight.get(light);
        return maps == null ? null : maps.solid;
    }

    /** The same for translucent blocks. Null as well if none are near the light. */
    public ShadowMapSlots.@Nullable Slot getTranslucentSlot(RaytracedLight light) {
        Maps maps = mapsByLight.get(light);
        return maps == null ? null : maps.translucent;
    }

    public ShadowMapPages getSolidPages() {
        return solidPages;
    }

    public ShadowMapPages getTranslucentPages() {
        return translucentPages;
    }

    public boolean isDirty(RaytracedLight light) {
        Maps maps = mapsByLight.get(light);
        return maps == null || maps.isDirty();
    }

    /** Before the first light of a pass, or after something else has bound textures of its own. */
    void startBinding() {
        boundSolid = null;
        boundTranslucent = null;
        boundColor = null;
    }

    @Override
    public int bind(RenderPass pass, RaytracedLight light) {
        ShadowMap translucent = pageOf(translucentPages, getTranslucentSlot(light));

        if (boundColor != translucent) {
            pass.setUniform("u_TranslucentColorTex", translucent.getColor(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            boundColor = translucent;
        }

        return bindDepths(pass, light);
    }

    /**
     * What is needed to find out where shadows are, without their colour. The light doesn't have to be ready. The flags also
     * say where in the texture its map is, see {@link #tintPlace} for the one of translucent blocks.
     */
    public int bindDepths(RenderPass pass, RaytracedLight light) {
        ShadowMapSlots.Slot solidSlot = getSolidSlot(light);
        ShadowMapSlots.Slot translucentSlot = getTranslucentSlot(light);
        ShadowMap solid = pageOf(solidPages, solidSlot);
        ShadowMap translucent = pageOf(translucentPages, translucentSlot);
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        if (boundSolid != solid) {
            pass.setUniform("u_ShadowTex", solid.getDepth(), sampler);
            boundSolid = solid;
        }

        if (boundTranslucent != translucent) {
            pass.setUniform("u_TranslucentDepthTex", translucent.getDepth(), sampler);
            boundTranslucent = translucent;
        }

        return flags(solidSlot, translucentSlot);
    }

    /** What {@link #bind} returns, without binding anything. */
    public int flagsOf(RaytracedLight light) {
        return flags(getSolidSlot(light), getTranslucentSlot(light));
    }

    /** What {@code shadow_term.glsl} gets to know about the maps of terrain. */
    static int flags(ShadowMapSlots.@Nullable Slot solid, ShadowMapSlots.@Nullable Slot translucent) {
        return (translucent == null ? 0 : FLAG_TRANSLUCENT) | placeOf(solid) << PLACE_SHIFT;
    }

    /** Where the map of translucent blocks is, for the shader. */
    public int tintPlace(RaytracedLight light) {
        return placeOf(getTranslucentSlot(light));
    }

    private static int placeOf(ShadowMapSlots.@Nullable Slot slot) {
        return slot == null ? 0 : slot.packed();
    }

    private static ShadowMap pageOf(ShadowMapPages pages, ShadowMapSlots.@Nullable Slot slot) {
        return slot == null ? ShadowMap.getEmpty() : pages.page(slot);
    }

    @Override
    public void invalidate(RaytracedLight light) {
        Maps maps = mapsByLight.get(light);

        if (maps != null) {
            maps.solidDirty = true;
            maps.translucentDirty = true;
        }
    }

    /** Draws the maps of all visible lights in the next update, for when they were lit another way until now. */
    public void catchUp() {
        ignoreBudget = true;
    }

    /** Frees the maps of all other lights. */
    public void retain(Collection<RaytracedLight> lights) {
        if (mapsByLight.isEmpty()) {
            return;
        }

        Set<RaytracedLight> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        kept.addAll(lights);

        for (RaytracedLight light : List.copyOf(mapsByLight.keySet())) {
            if (!kept.contains(light)) {
                release(light);
            }
        }
    }

    @Override
    public void release(RaytracedLight light) {
        Maps maps = mapsByLight.remove(light);

        if (maps == null) {
            return;
        }

        if (maps.solid != null) {
            solidPages.release(maps.solid);
            solidChanges++;
        }

        if (maps.translucent != null) {
            translucentPages.release(maps.translucent);
        }
    }

    @Override
    public void close() {
        List.copyOf(mapsByLight.keySet()).forEach(this::release);
        solidPages.close();
        translucentPages.close();
    }
}
