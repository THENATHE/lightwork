package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.dynamic.DynamicLight;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.jspecify.annotations.Nullable;

/**
 * Renders the terrain around every light into six 90 degree views. Each light has a map of solid blocks, and one of
 * translucent blocks with their colour if there are any.
 */
public final class ShadowMapProvider implements LightShadowProvider {
    // 1 is taken by entity shadows
    private static final int FLAG_TRANSLUCENT = 2;
    /** The bits above all flags are a {@link ShadowMapSlots.Slot}. */
    private static final int PLACE_SHIFT = 7;
    /** How far from the camera, in blocks, animated textures are kept up to date. */
    private static final int ANIMATION_DISTANCE = 32;
    /** Lights beyond those that can be drawn whose maps are kept, so that a small step or turn needs no new ones. */
    private static final int SPARE_LIGHTS = 64;

    /** How many times more lights than in other frames can be drawn right after the player changed a block. */
    private static final int PLAYER_BUDGET = 4;
    /** After this many nanoseconds the rest of them waits as well. */
    private static final long PLAYER_TIME = 2_000_000L;

    private static final List<TerrainRenderPass> TRANSLUCENT_PASSES = List.of(DefaultTerrainRenderPasses.TRANSLUCENT);

    private static final class Maps {
        ShadowMapSlots.@Nullable Slot solid;
        ShadowMapSlots.@Nullable Slot translucent;
        /** The sides that have to be drawn again, one bit each. */
        int solidDirty = CubeShadowProjection.ALL_FACES;
        int translucentDirty = CubeShadowProjection.ALL_FACES;
        /** The sides with anything translucent in them. */
        int tinted;
        long lastAnimated = Long.MIN_VALUE;

        boolean isDirty() {
            return (solidDirty | translucentDirty) != 0;
        }

        void invalidate() {
            solidDirty = CubeShadowProjection.ALL_FACES;
            translucentDirty = CubeShadowProjection.ALL_FACES;
        }
    }

    private final Map<RaytracedLight, Maps> mapsByLight = new IdentityHashMap<>();
    /**
     * The lights that are drawn while grid rays answer for their shadows. None of them has a map then, and the shader never
     * asks for one.
     */
    private final Set<RaytracedLight> withoutMaps = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ShadowMapPages solidPages = new ShadowMapPages(false, "Light shadow maps");
    private final ShadowMapPages translucentPages = new ShadowMapPages(true, "Light tint maps");
    private final FrameDraws commands = new FrameDraws();
    private final ShadowMapDraws solidDraws = new ShadowMapDraws(solidPages, commands, Lighting.solidPasses, true, "Update light solid shadow maps");
    private final ShadowMapDraws translucentDraws = new ShadowMapDraws(translucentPages, commands, TRANSLUCENT_PASSES, false, "Update light translucent shadow maps");
    private final BindGroupLayout bindGroupLayout = BindGroupLayout.builder()
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentColorTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TranslucentDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /** How often to look for pages that could be closed, and how many lights to move out of one at a time. */
    private static final long TIDY_NANOS = 1_000_000_000L;
    private static final int MOVED_LIGHTS = 4;

    private long lastTidied;
    private int solidChanges;
    private boolean ignoreBudget;
    private int updatedMaps;
    private int updatedFaces;

    // lights next to each other in the list are mostly in the same textures, and every change is another descriptor set
    private @Nullable ShadowMap boundSolid;
    private @Nullable ShadowMap boundTranslucent;
    private @Nullable ShadowMap boundColor;

    public int getUpdatedMaps() {
        return updatedMaps;
    }

    /** How many sides of maps that was, those with only a part of the blocks around the light changed need fewer. */
    public int getUpdatedFaces() {
        return updatedFaces;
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
    public void update(List<RaytracedLight> all, List<RaytracedLight> onScreen, LightFrame frame) {
        ShadowMap.getEmpty(); // has to exist before the render pass that binds it
        updatedMaps = 0;
        updatedFaces = 0;

        goWithoutMaps(all, onScreen);

        if (GridRays.inUse()) {
            return;
        }

        List<RaytracedLight> lights = all.stream().filter(ShadowMapProvider::readsMaps).toList();
        List<RaytracedLight> visible = onScreen.stream().filter(ShadowMapProvider::readsMaps).toList();
        int kept = Math.min(lights.size(), HiddenLight.isLeftOut() ? LightingSettings.maxRaytracedLights + SPARE_LIGHTS : LightingSettings.maxRaytracedLights * 2);

        if (kept < lights.size()) {
            Set<RaytracedLight> stay = Collections.newSetFromMap(new IdentityHashMap<>());
            stay.addAll(visible);

            for (RaytracedLight light : lights.subList(kept, lights.size())) {
                if (!stay.contains(light)) {
                    release(light);
                    light.setNeedsMapAtOnce(HiddenLight.isLeftOut());
                }
            }
        }

        updateChangedByPlayer(visible);

        // the visible ones first, the rest gets what is left so that turning around doesn't show unlit places
        int budget = LightingSettings.shadowMapUpdatesPerFrame;

        if (ignoreBudget) {
            budget = Math.max(visible.size(), budget);
            ignoreBudget = false;
        }

        int left = updateDirty(visible, visible.size(), budget);
        updateDirty(lights, kept, left);
        updateAnimated(visible, frame);
        tidyPages(System.nanoTime());
        drawUpdated();
    }

    /** Whether anything asks for a light's maps: only what draws the shadows of another mod's light, where there are no grid rays. */
    static boolean readsMaps(RaytracedLight light) {
        return !GridRays.inUse() && light instanceof DynamicLight dynamic && !dynamic.isOwn();
    }

    private void goWithoutMaps(List<RaytracedLight> lights, List<RaytracedLight> visible) {
        List.copyOf(mapsByLight.keySet()).stream().filter(light -> !readsMaps(light)).forEach(this::release);
        Set<RaytracedLight> current = Collections.newSetFromMap(new IdentityHashMap<>());
        current.addAll(lights);
        current.addAll(visible);
        current.removeIf(ShadowMapProvider::readsMaps);

        if (!current.equals(withoutMaps)) {
            withoutMaps.clear();
            withoutMaps.addAll(current);
            solidChanges++;
        }
    }

    /** With grid rays the boxes of mobs are in the grid, and a light's one ray meets them on its way. */
    @Override
    public boolean hasEntityShadows(RaytracedLight light) {
        return GridRays.inUse() && withoutMaps.contains(light);
    }

    /** All that was found to be out of date in this frame. */
    private void drawUpdated() {
        commands.upload();
        QuadIndices.upload();
        solidDraws.draw();
        translucentDraws.draw();
        commands.clear();
    }

    /**
     * What the player just built or dug has to have its shadow at once, where that of a chunk that loads can wait. The lights
     * are sorted by distance.
     */
    private void updateChangedByPlayer(List<RaytracedLight> visible) {
        int left = LightingSettings.shadowMapUpdatesPerFrame * PLAYER_BUDGET;
        long start = System.nanoTime();

        for (RaytracedLight light : visible) {
            Maps maps = light.isChangedByPlayer() ? mapsByLight.get(light) : null;

            if (maps == null || !maps.isDirty()) {
                continue;
            }

            updateStatic(light, maps);
            left--;

            if (left <= 0 || System.nanoTime() - start > PLAYER_TIME) {
                return;
            }
        }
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

    /** Gives the memory of pages back that are empty, and empties those that nearly are. */
    private void tidyPages(long now) {
        if (now - lastTidied < TIDY_NANOS) {
            return;
        }

        lastTidied = now;
        moveLights(solidPages, false);
        moveLights(translucentPages, true);
        solidPages.closeUnused(now);
        translucentPages.closeUnused(now);
    }

    /** Draws the maps of a few lights in a smaller page, in place of those they have. */
    private void moveLights(ShadowMapPages pages, boolean isTint) {
        int page = pages.pageToEmpty();

        if (page < 0) {
            return;
        }

        ShadowMapDraws draws = isTint ? translucentDraws : solidDraws;
        int moved = 0;

        for (Map.Entry<RaytracedLight, Maps> entry : mapsByLight.entrySet()) {
            Maps maps = entry.getValue();
            ShadowMapSlots.Slot from = isTint ? maps.translucent : maps.solid;

            if (from == null || from.page() != page || maps.isDirty()) {
                continue;
            }

            ShadowMapSlots.Slot to = pages.acquireBelow(page);

            if (to == null) {
                return;
            }

            if (isTint) {
                maps.translucent = to;
                maps.translucentDirty = CubeShadowProjection.ALL_FACES;
            } else {
                maps.solid = to;
                maps.solidDirty = CubeShadowProjection.ALL_FACES;
                solidChanges++;
            }

            updateStatic(entry.getKey(), maps);
            // it can have been collected in this very frame, and its page may close now
            draws.forget(from);
            pages.release(from);
            moved++;

            if (moved == MOVED_LIGHTS) {
                return;
            }
        }
    }

    /** For a light that moved, with the next {@link #update} and whatever else there is to do in that. */
    public void redraw(RaytracedLight light) {
        Maps maps = mapsByLight.computeIfAbsent(light, unknown -> new Maps());
        maps.invalidate();
        updateStatic(light, maps);
    }

    private void updateAnimated(List<RaytracedLight> visible, LightFrame frame) {
        int budget = LightingSettings.animatedShadowMapUpdatesPerFrame;

        for (RaytracedLight light : visible) {
            if (budget <= 0 || light.distanceSquared > ANIMATION_DISTANCE * ANIMATION_DISTANCE) {
                break;
            }

            Maps maps = mapsByLight.get(light);

            if (maps == null || light.getAnimatedTextures().isEmpty() || maps.solid == null || maps.isDirty() || maps.lastAnimated == frame.gameTime) {
                continue;
            }

            maps.lastAnimated = frame.gameTime;
            maps.solidDirty = light.getAnimatedCutout() ? CubeShadowProjection.ALL_FACES : 0;
            maps.translucentDirty = CubeShadowProjection.ALL_FACES;
            updateStatic(light, maps);
            budget--;
        }
    }

    /** Collects what is out of date, to be drawn with that of all other lights in {@link #drawUpdated}. */
    private void updateStatic(RaytracedLight light, Maps maps) {
        updatedFaces += Integer.bitCount(maps.solidDirty | maps.translucentDirty);
        updateSolid(light, maps);
        updateTranslucent(light, maps);
        light.onMapsUpdated();
        updatedMaps++;
    }

    private void updateSolid(RaytracedLight light, Maps maps) {
        if (maps.solidDirty == 0) {
            return;
        }

        if (maps.solid == null) {
            maps.solid = solidPages.acquire();

            if (maps.solid == null) {
                return;
            }

            // whatever was in there last is still in it
            maps.solidDirty = CubeShadowProjection.ALL_FACES;
            solidChanges++;
        }

        solidDraws.find(light, maps.solidDirty);
        solidDraws.add(maps.solid, maps.solidDirty);
        maps.solidDirty = 0;
    }

    private void updateTranslucent(RaytracedLight light, Maps maps) {
        if (maps.translucentDirty == 0) {
            return;
        }

        int faces = maps.translucent == null ? CubeShadowProjection.ALL_FACES : maps.translucentDirty;
        int tinted = translucentDraws.find(light, light.isTinted() ? faces : 0);
        maps.tinted = maps.tinted & ~faces | tinted;
        maps.translucentDirty = 0;

        if (maps.tinted == 0) {
            releaseTranslucent(maps);
            return;
        }

        if (maps.translucent == null) {
            maps.translucent = translucentPages.acquire();
        }

        if (maps.translucent != null) {
            translucentDraws.add(maps.translucent, faces);
        }
    }

    private void releaseTranslucent(Maps maps) {
        if (maps.translucent != null) {
            translucentDraws.forget(maps.translucent);
            translucentPages.release(maps.translucent);
            maps.translucent = null;
        }
    }

    @Override
    public boolean isReady(RaytracedLight light) {
        return withoutMaps.contains(light) || getSolidSlot(light) != null;
    }

    /** Hands out every light that {@link #isReady}, on screen or not. */
    public void forEachReady(Consumer<RaytracedLight> output) {
        withoutMaps.forEach(output);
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
            maps.invalidate();
        }
    }

    /** Only for the views with any of the changed blocks, one bit for each. */
    public void invalidate(RaytracedLight light, int solidFaces, int translucentFaces) {
        Maps maps = mapsByLight.get(light);

        if (maps != null) {
            maps.solidDirty |= solidFaces;
            maps.translucentDirty |= translucentFaces;
        }
    }

    /** Draws the maps of all visible lights in the next update, for when they were lit another way until now. */
    public void catchUp() {
        ignoreBudget = true;
    }

    @Override
    public void release(RaytracedLight light) {
        if (withoutMaps.remove(light)) {
            solidChanges++;
        }

        Maps maps = mapsByLight.remove(light);

        if (maps == null) {
            return;
        }

        if (maps.solid != null) {
            solidDraws.forget(maps.solid);
            solidPages.release(maps.solid);
            solidChanges++;
        }

        releaseTranslucent(maps);
    }

    @Override
    public void close() {
        List.copyOf(mapsByLight.keySet()).forEach(this::release);
        withoutMaps.clear();
        solidPages.close();
        translucentPages.close();
        commands.delete();
    }
}
