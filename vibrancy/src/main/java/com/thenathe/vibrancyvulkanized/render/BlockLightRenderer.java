package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.api.ShadowsInView;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLight;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLights;
import com.thenathe.vibrancyvulkanized.dynamic.OwnLights;
import com.thenathe.vibrancyvulkanized.rt.RayBudget;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.api.texture.SpriteUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.phys.AABB;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.BlockLightStorage;
import net.typho.vibrancy.storage.RaytracedLight;
import net.typho.vibrancy.util.ShadowMap;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** Draws raytraced lights from all regions, nearest first. */
public final class BlockLightRenderer {
    /** Lights whose surroundings are looked up again per frame. */
    private static final int COLLECTS_PER_FRAME = 64;

    private static final Comparator<RaytracedLight> BY_DISTANCE = Comparator.comparingDouble(light -> light.distanceSquared);

    /** Always there. Lights that {@link #shadows} isn't ready for use these. */
    private static final ShadowMapProvider shadowMaps = new ShadowMapProvider();
    private static LightShadowProvider shadows = shadowMaps;
    /** Whether rays do all of the work, and there are no maps to go back to for a light that they aren't ready for. */
    private static boolean hasOnlyRays;
    private static final LampsTogether together = new LampsTogether(shadowMaps);

    private static long frameCount;
    private static long lastFrameTime;
    private static float frameSeconds;

    // only filled during prepare, and kept because a world can have thousands of lights
    private static final List<RaytracedLight> lights = new ArrayList<>();
    private static final List<RaytracedLight> onScreen = new ArrayList<>();

    private static final List<RaytracedLight> visible = new ArrayList<>();
    /** The same, to ask for a single one. */
    private static final Set<RaytracedLight> visibleSet = Collections.newSetFromMap(new IdentityHashMap<>());

    // for one step of prepare each
    private static final List<RaytracedLight> mapped = new ArrayList<>();
    private static final List<Double> distances = new ArrayList<>();

    /** The vertices that are bound while terrain is lit, lights near each other are mostly in the same region. */
    private static @Nullable GpuBuffer boundGeometry;

    private static int total;
    private static int hidden;
    private static boolean wasHiddenLeftOut = true;
    private static int collected;
    private static int rendered;

    private static @Nullable ShadowMap noMaterialMap;

    private BlockLightRenderer() {
    }

    public static ShadowMapProvider getShadowMaps() {
        return shadowMaps;
    }

    /** Where terrain shadows come from: {@link #getShadowMaps}, or ray tracing while that is turned on and works. */
    public static LightShadowProvider getShadows() {
        return shadows;
    }

    /** The lights on screen that are drawn, sorted by distance. The same list every frame, with other contents. */
    public static List<RaytracedLight> getVisible() {
        return visible;
    }

    public static int getTotal() {
        return total;
    }

    /** Those with no way through the air to the camera, see {@link HiddenLight}. */
    public static int getHidden() {
        return hidden;
    }

    public static int getCollected() {
        return collected;
    }

    public static int getRendered() {
        return rendered;
    }

    /** Black, for models without a material texture. */
    public static GpuTextureView getNoMaterial() {
        return noMaterialMap().getColor();
    }

    private static ShadowMap noMaterialMap() {
        if (noMaterialMap == null) {
            noMaterialMap = new ShadowMap(1, 1, true, "No material");
            noMaterialMap.update(() -> "Clear missing material", new Vector4f(0.0F), pass -> {
            });
        }

        return noMaterialMap;
    }

    /** Whether any of the light on screen is ray traced. */
    public static boolean isTraced(RaytracedLight light) {
        return shareOf(light, shadows) > 0.0F && shadows.method() == ShadowMethod.RAYS;
    }

    /** Whether a light has all of its shadows, wherever they come from. */
    public static boolean isDrawnWithShadows(RaytracedLight light) {
        return visibleSet.contains(light) && shareOf(light, shadows) + (shadows == shadowMaps ? 0.0F : shareOf(light, shadowMaps)) >= 1.0F;
    }

    /** How much of a light is drawn with a provider. All are 0 if the light can't be drawn yet. */
    private static float shareOf(RaytracedLight light, LightShadowProvider provider) {
        // ray tracing can fail in the middle of a frame
        float traced = shadows != shadowMaps && shadows.isReady(light) ? tracedShare(light, 0.0F) : 0.0F;

        if (provider != shadowMaps) {
            return traced;
        }

        return shadowMaps.isReady(light) ? 1.0F - traced : 0.0F;
    }

    private static float tracedShare(RaytracedLight light, float ifUnknown) {
        Float share = light.getTracedShare();
        return share == null ? ifUnknown : share;
    }

    private static List<LightShadowProvider> providers() {
        return shadows == shadowMaps ? List.of(shadowMaps) : List.of(shadows, shadowMaps);
    }

    /** For everything that happens outside of render passes. */
    public static void prepare(LightFrame frame) {
        if (VibrancySettings.raytracedLightsEnabled) {
            for (BlockLightStorage storage : Vibrancy.allBlockLightStorages()) {
                lights.addAll(storage.raytracedLights.values());
            }

            lights.addAll(DynamicLights.casting());
        } else {
            shadowMaps.close();
            EntityShadowMaps.close();
        }

        for (RaytracedLight light : lights) {
            light.updateDistance(frame.camera);
        }

        total = lights.size();
        leaveOutHidden(frame);
        lights.sort(BY_DISTANCE);
        collected = 0;

        for (RaytracedLight light : lights) {
            if (light.collectDirty && (collected < COLLECTS_PER_FRAME || light.needsMapAtOnce())) {
                light.collect();
                collected++;
            }
        }

        for (RaytracedLight light : lights) {
            if (!light.collectDirty && !light.isCulled(frame.viewport)) {
                onScreen.add(light);
            }
        }

        visible.clear();
        visible.addAll(onScreen.subList(0, Math.min(onScreen.size(), VibrancySettings.maxRaytracedLights)));
        visibleSet.clear();
        visibleSet.addAll(visible);
        updateLimitFades(onScreen.size());
        DynamicLights.moveShadows(visible, BlockLightRenderer::needsMap, shadowMaps);

        noMaterialMap(); // drawn once, which can't happen in the render passes that need it
        drawUrgentMaps();
        updateShadows(frame);
        updateEntityMaps(frame);

        if (hasOnlyRays) {
            together.prepareShadeFromRays(visible, light -> shareOf(light, shadows) > 0.0F, frame);
        } else {
            together.prepare(visible, light -> shareOf(light, shadowMaps), frame);
        }

        for (RaytracedLight light : visible) {
            if (isDrawnAlone(light)) {
                light.prepareDraws();
            } else {
                light.closeDraws();
            }
        }

        DynamicLights.prepareOwn(visible, frame);
        lights.clear();
        onScreen.clear();
    }

    /** Takes the lights out that nothing can be seen of from anywhere near the camera. They need no shadows either. */
    private static void leaveOutHidden(LightFrame frame) {
        if (wasHiddenLeftOut != HiddenLight.isLeftOut()) {
            wasHiddenLeftOut = HiddenLight.isLeftOut();

            for (RaytracedLight light : lights) {
                light.collectDirty = true;
                invalidate(light);
            }
        }

        if (!lights.isEmpty()) {
            HiddenLight.update(frame.camera, frame.viewProjection);
        }

        lights.removeIf(light -> !light.updateConnection());
        hidden = total - lights.size();
    }

    /** However many there are: a room that was just opened, or one somebody turns to, would be dark for some frames otherwise. */
    private static void drawUrgentMaps() {
        if (RayTracing.replacesMaps()) {
            return;
        }

        for (RaytracedLight light : visible) {
            if (light.needsMapAtOnce()) {
                light.setNeedsMapAtOnce(false);

                if (needsMap(light) && !shadowMaps.isReady(light)) {
                    shadowMaps.redraw(light);
                }
            }
        }
    }

    /** Whether any terrain is drawn only for this light, which takes a list of what it reaches. */
    private static boolean isDrawnAlone(RaytracedLight light) {
        return hasOnlyRays
                || !together.canDrawTerrain(false)
                || !together.canDrawTerrain(true)
                || light instanceof DynamicLight
                || shadows != shadowMaps && shareOf(light, shadows) > 0.0F;
    }

    /** Whether any of it was drawn with a shadow map in the last frame, or would be in this one. */
    private static boolean needsMap(RaytracedLight light) {
        return !RayTracing.replacesMaps() && shareOf(light, shadows) < 1.0F;
    }

    /** For the lights that aren't drawn entirely by a provider with entity shadows of its own. */
    private static void updateEntityMaps(LightFrame frame) {
        if (hasOnlyRays) {
            EntityShadowMaps.close();
            return;
        }

        mapped.clear();
        mapped.addAll(visible);
        // but the shadows in the game's own light always come from maps
        mapped.removeIf(light -> shareOf(light, shadows) >= 1.0F && shadows.hasEntityShadows(light) && (light instanceof DynamicLight || !LampsTogether.wantsShade()));
        int others = visible.size() - mapped.size();
        EntityShadowMaps.update(mapped, VibrancySettings.maxEntityShadowLights - others, frame);
        mapped.clear();
    }

    /** Whether entities near a light had shadows from it when it was last drawn, wherever they came from. */
    public static boolean castsEntityShadows(RaytracedLight light) {
        return light.getEntityShadows() != null || shareOf(light, shadows) > 0.0F && shadows.hasEntityShadows(light);
    }

    private static void updateShadows(LightFrame frame) {
        boolean wasRayTracing = shadows != shadowMaps;
        boolean hadOnlyRays = hasOnlyRays;

        if (RayTracing.provider(shadowMaps) == null) {
            // global illumination can need the terrain without any light doing so
            RayTracing.update(List.of(), List.of(), frame);
        } else {
            RayTracing.update(chooseTraced(), visible, frame);
        }

        // asked again, as it can fail in the update
        LightShadowProvider tracing = RayTracing.provider(shadowMaps);
        shadows = tracing == null ? shadowMaps : tracing;
        hasOnlyRays = tracing != null && RayTracing.replacesMaps();

        if (hadOnlyRays && !hasOnlyRays) {
            shadowMaps.catchUp();
        }

        if (shadows == shadowMaps) {
            if (wasRayTracing) {
                shadowMaps.catchUp();
            }

            for (RaytracedLight light : visible) {
                light.setTracedShare(0.0F);
            }

            shadowMaps.update(lights, visible, frame);
        } else if (hasOnlyRays) {
            shadowMaps.close();

            for (RaytracedLight light : visible) {
                light.setTracedShare(1.0F);
            }
        } else {
            updateMapsBesideRays(frame);
        }
    }

    /** The nearest lights, and those that are on their way to a shadow map until they got there. A new list every time, as it is kept. */
    private static List<RaytracedLight> chooseTraced() {
        if (RayTracing.replacesMaps()) {
            return chooseAllTraced();
        }

        distances.clear();

        for (RaytracedLight light : lights) {
            distances.add(light.distanceSquared);
        }

        int nearest = RayBudget.count(distances, VibrancySettings.maxRayTracedLights, VibrancySettings.rayTracedLightDistance);

        for (int index = 0; index < lights.size(); index++) {
            lights.get(index).setWantsRays(index < nearest);
        }

        List<RaytracedLight> traced = new ArrayList<>(lights.subList(0, nearest));

        for (RaytracedLight light : visible) {
            if (!light.wantsRays() && tracedShare(light, 0.0F) > 0.0F) {
                traced.add(light);
            }
        }

        return traced;
    }

    /** All that are drawn, and as many of the nearest that aren't on screen, so that turning around doesn't show unlit places. */
    private static List<RaytracedLight> chooseAllTraced() {
        List<RaytracedLight> traced = new ArrayList<>();

        for (RaytracedLight light : lights) {
            boolean isTraced = traced.size() < VibrancySettings.maxRaytracedLights || visibleSet.contains(light);
            light.setWantsRays(isTraced);

            if (isTraced) {
                traced.add(light);
            }
        }

        return traced;
    }

    /** Every light that isn't only drawn with rays needs a shadow map, and so do shadows in the game's own light. */
    private static void updateMapsBesideRays(LightFrame frame) {
        if (VibrancySettings.raysOnlyAtShadowEdges || LampsTogether.wantsShade()) {
            shadowMaps.update(lights, visible, frame);
        } else {
            mapped.clear();

            for (RaytracedLight light : visible) {
                if (!light.wantsRays() || !shadows.isReady(light) || tracedShare(light, 1.0F) < 1.0F) {
                    mapped.add(light);
                }
            }

            // off screen too, so that turning around doesn't show unlit places
            Set<RaytracedLight> withoutRays = new LinkedHashSet<>(mapped);

            for (RaytracedLight light : lights) {
                if (!light.wantsRays()) {
                    withoutRays.add(light);
                }
            }

            List<RaytracedLight> kept = new ArrayList<>(withoutRays);
            shadowMaps.update(kept, mapped, frame);
            shadowMaps.retain(kept);
            mapped.clear();
        }

        for (RaytracedLight light : visible) {
            light.setTracedShare(RayBudget.share(
                    light.getTracedShare(), light.wantsRays(), shadows.isReady(light), shadowMaps.isReady(light), frameSeconds));
        }
    }

    private static void updateLimitFades(int count) {
        long now = System.nanoTime();
        frameSeconds = (now - lastFrameTime) / 1e9F;
        lastFrameTime = now;
        frameCount++;

        for (int rank = 0; rank < visible.size(); rank++) {
            visible.get(rank).updateLimitFade(LightLimit.target(rank, count, VibrancySettings.maxRaytracedLights), frameCount, frameSeconds);
        }
    }

    /** Whether an entity in {@code box} could be lit or cast a shadow, going by the lights of the last frame. */
    public static boolean reaches(AABB box) {
        return reaches(box, light -> true);
    }

    /** Whether an entity in {@code box}, which isn't in the picture itself, could cast a shadow into it. */
    public static boolean castsIntoView(AABB box, ShadowsInView view) {
        return reaches(box, light -> view.seesLampShadow(box, light.x, light.y, light.z, light.info.radius()));
    }

    private static boolean reaches(AABB box, Predicate<RaytracedLight> isNeeded) {
        double distance = VibrancySettings.entityShadowDistance;

        for (RaytracedLight light : visible) {
            if (light.distanceSquared <= distance * distance && CubeShadowProjection.isInRadius(
                    light.info.radius(),
                    box.minX - light.x,
                    box.minY - light.y,
                    box.minZ - light.z,
                    box.maxX - light.x,
                    box.maxY - light.y,
                    box.maxZ - light.z) && isNeeded.test(light)) {
                return true;
            }
        }

        return false;
    }

    public static void render(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!translucent) {
            shadeMovingLights(pass, frame);
            together.shadeTerrain(pass, frame);
            rendered = 0;
        }

        for (LightShadowProvider provider : providers()) {
            if (provider == shadowMaps && renderTogether(pass, frame, translucent)) {
                continue;
            }

            if (isAnyDrawn(provider, translucent)) {
                render(pass, frame, provider, LightPipelines.blockLight(provider, null, translucent), translucent);
            }
        }

        renderOwnMovingLights(pass, frame, translucent);
    }

    /** Lamps that move. No other mod draws these, so they bring along what a lamp has from the game's own light. */
    private static void renderOwnMovingLights(RenderPass pass, LightFrame frame, boolean translucent) {
        for (LightShadowProvider provider : providers()) {
            Predicate<RaytracedLight> isDrawn = light -> DynamicLights.isOwn(light) && canDraw(light, provider, translucent);

            if (visible.stream().anyMatch(isDrawn)) {
                OwnLights.bind(pass);
                render(pass, frame, provider, LightPipelines.heldLight(provider, translucent), translucent, isDrawn);
            }
        }
    }

    private static boolean renderTogether(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!together.renderTerrain(pass, frame, translucent)) {
            return false;
        }

        for (RaytracedLight light : together.getDrawn()) {
            keepAnimated(light);

            if (!translucent && !isTraced(light)) {
                rendered++;
            }
        }

        return true;
    }

    /** The game only animates sprites that are on screen in one of its own atlases. */
    private static void keepAnimated(RaytracedLight light) {
        for (TextureAtlasSprite sprite : light.getAnimatedTextures()) {
            SpriteUtil.INSTANCE.markSpriteActive(sprite);
        }
    }

    /** Before any light is added as well, as what the lights of another mod gave is only in what the game drew. */
    private static void shadeMovingLights(RenderPass pass, LightFrame frame) {
        for (LightShadowProvider provider : providers()) {
            Predicate<RaytracedLight> isShaded = light -> isShaded(light, provider);

            if (visible.stream().anyMatch(isShaded)) {
                DynamicLights.bind(pass);
                render(pass, frame, provider, LightPipelines.dynamicLight(provider, null), false, isShaded);
            }
        }
    }

    private static boolean isShaded(RaytracedLight light, LightShadowProvider provider) {
        return light instanceof DynamicLight dynamic && !dynamic.isOwn() && dynamic.isShown() && shareOf(light, provider) > 0.0F;
    }

    private static boolean isAnyDrawn(LightShadowProvider provider, boolean translucent) {
        for (RaytracedLight light : visible) {
            if (isDrawn(light, provider, translucent)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isDrawn(RaytracedLight light, LightShadowProvider provider, boolean translucent) {
        return !(light instanceof DynamicLight) && canDraw(light, provider, translucent);
    }

    private static boolean canDraw(RaytracedLight light, LightShadowProvider provider, boolean translucent) {
        return (!translucent || light.hasTranslucentDraws()) && shareOf(light, provider) > 0.0F;
    }

    private static void render(RenderPass pass, LightFrame frame, LightShadowProvider provider, RenderPipeline pipeline, boolean translucent) {
        render(pass, frame, provider, pipeline, translucent, light -> isDrawn(light, provider, translucent));
    }

    private static void render(RenderPass pass, LightFrame frame, LightShadowProvider provider, RenderPipeline pipeline, boolean translucent, Predicate<RaytracedLight> isDrawn) {
        if (!LightPipelines.use(pass, pipeline)) {
            if (provider != shadowMaps && !SurfaceShading.isUsedBy(pipeline)) {
                giveUpRays();
            }

            return;
        }

        bindTerrainTextures(pass);
        EntityShadowMaps.bind(pass);
        QuadIndices.bind(pass);
        shadowMaps.startBinding();
        boundGeometry = null;

        for (RaytracedLight light : visible) {
            if (!isDrawn.test(light)) {
                continue;
            }

            keepAnimated(light);

            // one that changes from one provider to the other is drawn twice
            if (light.render(pass, frame, provider, shareOf(light, provider), translucent) && !translucent && (provider != shadowMaps || !isTraced(light))) {
                rendered++;
            }
        }

        pass.disableScissor();
        boundGeometry = null;
    }

    /** What a shader that looks at all lamps has to know about the rays to one, which can't be shared between pixels there. */
    static int rayFlagsOf(RaytracedLight light) {
        return RayTracing.lampFlags(shadows.hasEntityShadows(light), VibrancySettings.raysPerShadow > 1, VibrancySettings.smoothRays);
    }

    /** For when the driver rejected one of the shaders with rays. Everything has shadow maps from then on. */
    public static void giveUpRays() {
        RayTracing.fail(new IllegalStateException("the graphics driver rejected the ray tracing shader"));
    }

    /** Only for {@link RaytracedLight#render}. */
    public static void bindGeometry(RenderPass pass, GpuBuffer buffer) {
        if (boundGeometry != buffer) {
            pass.setVertexBuffer(0, buffer.slice());
            boundGeometry = buffer;
        }
    }

    public static void renderEntities(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!hasVisibleEntities(translucent)) {
            return;
        }

        EntityShadowMaps.bind(pass);
        EntityLayers.bind(pass);
        shadowMaps.startBinding();

        if (!translucent) {
            shadeEntities(pass, frame);
            together.shadeEntities(pass, frame);
        }

        pass.disableScissor();
        List<LightShadowProvider> providers = new ArrayList<>(providers());

        if (together.renderEntities(pass, frame, translucent)) {
            providers.remove(shadowMaps);
        }

        renderEntities(pass, frame, translucent, providers);

        for (RaytracedLight light : visible) {
            if (DynamicLights.isOwn(light)) {
                renderEntities(pass, frame, light, translucent, providers());
            }
        }

        pass.disableScissor();
    }

    private static void renderEntities(RenderPass pass, LightFrame frame, boolean translucent, List<LightShadowProvider> providers) {
        for (RaytracedLight light : visible) {
            if (!(light instanceof DynamicLight)) {
                renderEntities(pass, frame, light, translucent, providers);
            }
        }
    }

    private static void renderEntities(RenderPass pass, LightFrame frame, RaytracedLight light, boolean translucent, List<LightShadowProvider> providers) {
        for (LightShadowProvider provider : providers) {
            float share = shareOf(light, provider);

            if (share > 0.0F) {
                light.renderDynamic(pass, frame, provider, share, translucent);
            }
        }
    }

    private static void shadeEntities(RenderPass pass, LightFrame frame) {
        List<LightShadowProvider> providers = providers();

        for (RaytracedLight light : visible) {
            for (LightShadowProvider provider : providers) {
                if (isShaded(light, provider)) {
                    DynamicLights.bind(pass);
                    light.renderDynamic(pass, frame, provider, shareOf(light, provider), false);
                }
            }
        }
    }

    private static boolean hasVisibleEntities(boolean translucent) {
        for (EntityGeometry.Entry entry : EntityGeometry.getEntries()) {
            if (entry.isVisible && entry.hasDraws(translucent)) {
                return true;
            }
        }

        return false;
    }

    /** Binds the shadows of one light and returns the flags to pass to the shader. Those of entities are bound for all lights. */
    public static int bindShadows(RenderPass pass, RaytracedLight light, LightShadowProvider provider) {
        int flags = provider.bind(pass, light);
        EntityShadowMaps.Row entityShadows = light.getEntityShadows();
        return entityShadows == null || provider.hasEntityShadows(light) ? flags : flags | entityShadows.flags();
    }

    /** Blocks near the light changed. The faces, one bit each, are those of its shadow maps that can have them. */
    public static void invalidate(RaytracedLight light, int solidFaces, int translucentFaces) {
        shadowMaps.invalidate(light, solidFaces, translucentFaces);

        if (shadows != shadowMaps) {
            shadows.invalidate(light);
        }
    }

    /** Everything near it could have changed. */
    public static void invalidate(RaytracedLight light) {
        shadowMaps.invalidate(light);

        if (shadows != shadowMaps) {
            shadows.invalidate(light);
        }
    }

    public static void release(RaytracedLight light) {
        shadowMaps.release(light);

        if (shadows != shadowMaps) {
            shadows.release(light);
        }

        EntityShadowMaps.release(light);
    }

    /** Frees everything that is kept for lights, until the next {@link #prepare}. */
    public static void stop() {
        RayTracing.close();
        shadows = shadowMaps;
        hasOnlyRays = false;
        visible.clear();
        visibleSet.clear();
        shadowMaps.close();
        shadowMaps.catchUp();
        together.stop();
    }

    /** When the game exits. */
    public static void close() {
        stop();
        EntityShadowMaps.close();
        together.close();
        noMaterialMap().close();
        ShadowMap.getEmpty().close();
    }

    @SuppressWarnings("deprecation")
    public static void bindTerrainTextures(RenderPass pass) {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true);
        GpuTextureView blockTexture = textures.getTexture(TextureAtlas.LOCATION_BLOCKS).textureView();

        pass.setUniform("u_BlockTex", blockTexture, sampler);
        pass.setUniform("u_MaterialTex", textures.getTexture(Vibrancy.materialAtlasLocation).textureView(), sampler);
        CoveredSprite.bind(pass, blockTexture);
        SurfaceShading.bind(pass);
    }
}
