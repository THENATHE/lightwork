package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.api.ShadowsInView;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.dynamic.DynamicLight;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import com.thenathe.lightwork.lighting.dynamic.OwnLights;
import com.thenathe.lightwork.lighting.resources.ShadowCasters;
import com.thenathe.lightwork.lighting.rt.RayBudget;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.storage.BlockLightStorage;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.storage.SharedShadows;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.api.texture.SpriteUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.AABB;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** Draws raytraced lights from all regions, nearest first. */
public final class BlockLightRenderer {
    /** Lights whose surroundings are looked up again per frame. More of them come at once with every row of chunks in a flight past villages. */
    private static final int COLLECTS_PER_FRAME = 16;

    private static final Comparator<RaytracedLight> BY_DISTANCE = Comparator.comparingDouble(light -> light.distanceSquared);

    /** Always there. Lights that {@link #shadows} isn't ready for use these. */
    private static final ShadowMapProvider shadowMaps = new ShadowMapProvider();
    private static LightShadowProvider shadows = shadowMaps;
    /** Whether rays do all of the work, and there are no maps to go back to for a light that they aren't ready for. */
    private static boolean hasOnlyRays;
    private static final LampsTogether together = new LampsTogether(shadowMaps);
    private static final MovingLamps moving = new MovingLamps();
    private static final NearestShadows nearestShadows = new NearestShadows();
    private static final NearestShadows nearestLava = new NearestShadows();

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
    /** Whether lamps go by their {@link SharedShadows}, if they have any. */
    private static boolean sharesShadows;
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
        GridRays.setWantedByLamps(LightingSettings.raytracedLightsEnabled);

        if (LightingSettings.raytracedLightsEnabled) {
            nearestShadows.startFrame();
            nearestLava.startFrame();
            // the rays that every surface sends by itself have the shadows of one lamp at a time
            sharesShadows = GridRays.inUse() && (!hasOnlyRays || GridRays.torchShadows().hardwareRaysToo());

            for (BlockLightStorage storage : Lighting.allBlockLightStorages()) {
                // one by one, as a list copies what a map has before it takes it
                storage.raytracedLights.values().forEach(lights::add);
                nearestShadows.add(storage.shadowLights.values());
                nearestLava.add(storage.lavaShadows.values());

                if (sharesShadows) {
                    storage.sharedShadows.values().forEach(lights::add);
                }
            }

            lights.addAll(nearestShadows.choose(frame.camera, LightingSettings.maxRaytracedLights));
            lights.addAll(nearestLava.choose(frame.camera, LavaSpots.MOST));
            lights.addAll(DynamicLights.casting());
        } else {
            shadowMaps.close();
            EntityShadowMaps.close();
        }

        for (RaytracedLight light : lights) {
            light.updateDistance(frame.camera);
        }

        total = lights.size();
        WorkNames.run("lamps out of sight", () -> leaveOutHidden(frame));
        WorkNames.run("sorting", () -> lights.sort(BY_DISTANCE));
        collected = 0;

        collectDirty();
        FrameWork.count(FrameWork.Kind.LAMPS_COLLECTED, collected);

        for (RaytracedLight light : lights) {
            if (light.isCollected() && !light.isCulled(frame.viewport)) {
                onScreen.add(light);
            }
        }

        // Every light on screen is drawn. "Most torch shadows" only says how many of them cast shadows, the nearest:
        // see RaytracedLight.getLimitFade.
        visible.clear();
        visible.addAll(onScreen);
        updateLimitFades();
        // without its shadows there is nothing left of such a light
        visible.removeIf(light -> light.castsOnly() && light.getLimitFade() <= 0.0F);
        visibleSet.clear();
        visibleSet.addAll(visible);
        DynamicLights.moveShadows(visible, BlockLightRenderer::needsMap, shadowMaps);

        noMaterialMap(); // drawn once, which can't happen in the render passes that need it
        drawUrgentMaps();
        WorkNames.run("shadows", () -> updateShadows(frame));
        WorkNames.run("shadows of mobs", () -> updateEntityMaps(frame));

        try (var ignored = WorkNames.zone("places of lamps")) {
            together.prepare(visible, frame);
        }

        WorkNames.run("moving lights", () -> moving.prepare(frame));

        for (RaytracedLight light : visible) {
            if (light instanceof DynamicLight dynamic && !dynamic.isOwn()) {
                dynamic.prepareDraws();
            }
        }

        lights.clear();
        onScreen.clear();
    }

    /**
     * Finds the sections around the lights that came in or had one change beside them, the nearest first. A new light is only
     * drawn from then on, so one that has waited for long goes before the time there is, and one the player sees at once doesn't wait.
     */
    private static void collectDirty() {
        int dirty = 0;

        for (RaytracedLight light : lights) {
            dirty += light.collectDirty ? 1 : 0;
        }

        if (dirty == 0) {
            return;
        }

        ArrivalBudget budget = ArrivalBudget.shared();

        try (ArrivalBudget.Part part = budget.begin(Math.min(dirty, COLLECTS_PER_FRAME), budget.frame())) {
            for (RaytracedLight light : lights) {
                // one that was out of sight or not among the nearest didn't wait for a turn meanwhile
                if (!light.collectDirty || light.lastInLine < budget.frame() - 1) {
                    light.waitsSince = budget.frame();
                }

                light.lastInLine = budget.frame();

                if (light.collectDirty && (light.needsMapAtOnce()
                        || collected < COLLECTS_PER_FRAME && (budget.isOverdue(light.waitsSince) || part.hasRoom()))) {
                    light.collect();
                    light.waitsSince = budget.frame();
                    collected++;
                }
            }
        }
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

        HiddenLight.tellOfAdded();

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

    /** Whether any of it was drawn with a shadow map in the last frame, or would be in this one. */
    private static boolean needsMap(RaytracedLight light) {
        return ShadowMapProvider.readsMaps(light) && !RayTracing.replacesMaps() && shareOf(light, shadows) < 1.0F;
    }

    /** For the lights that aren't drawn entirely by a provider with entity shadows of its own. */
    private static void updateEntityMaps(LightFrame frame) {
        if (hasOnlyRays || GridRays.inUse()) {
            EntityShadowMaps.close();
            return;
        }

        mapped.clear();
        mapped.addAll(visible);
        mapped.removeIf(light -> !ShadowMapProvider.readsMaps(light) || shareOf(light, shadows) >= 1.0F && shadows.hasEntityShadows(light));
        EntityShadowMaps.update(mapped, LightingSettings.maxEntityShadowLights, frame);
        mapped.clear();
    }

    /** Whether entities near a light had shadows from it when it was last drawn, wherever they came from. */
    public static boolean castsEntityShadows(RaytracedLight light) {
        return light.getEntityShadows() != null || shareOf(light, shadows) > 0.0F && shadows.hasEntityShadows(light);
    }

    private static void updateShadows(LightFrame frame) {
        boolean wasRayTracing = shadows != shadowMaps;
        boolean hadOnlyRays = hasOnlyRays;

        if (RayTracing.provider() == null || LightingSettings.gridRaysOnly) {
            // global illumination can need the terrain without any light doing so
            RayTracing.update(List.of(), List.of(), frame);
        } else {
            RayTracing.update(chooseTraced(), visible, frame);
        }

        // asked again, as it can fail in the update
        LightShadowProvider tracing = LightingSettings.gridRaysOnly ? null : RayTracing.provider();
        shadows = tracing == null ? shadowMaps : tracing;
        hasOnlyRays = tracing != null && RayTracing.replacesMaps();

        if (wasRayTracing && (shadows == shadowMaps || hadOnlyRays && !hasOnlyRays)) {
            shadowMaps.catchUp();
        }

        shadowMaps.update(lights, visible, frame);

        for (RaytracedLight light : visible) {
            light.setTracedShare(shadows == shadowMaps ? 0.0F : hasOnlyRays ? 1.0F
                    : RayBudget.share(light.getTracedShare(), light.wantsRays(), shadows.isReady(light), shadowMaps.isReady(light), frameSeconds));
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

        int nearest = RayBudget.count(distances, LightingSettings.maxRayTracedLights, LightingSettings.rayTracedLightDistance);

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
            boolean isTraced = traced.size() < LightingSettings.maxRaytracedLights || visibleSet.contains(light);
            light.setWantsRays(isTraced);

            if (isTraced) {
                traced.add(light);
            }
        }

        return traced;
    }

    private static void updateLimitFades() {
        long now = System.nanoTime();
        frameSeconds = (now - lastFrameTime) / 1e9F;
        lastFrameTime = now;
        frameCount++;

        int count = 0;
        int lavaCount = 0;

        for (RaytracedLight light : visible) {
            if (isLava(light)) {
                lavaCount++;
            } else {
                count += ShadowCasters.isWithoutShadows(light.state) || sharesShadows(light) ? 0 : 1;
            }
        }

        int rank = 0;
        int lavaRank = 0;

        for (RaytracedLight light : visible) {
            if (sharesShadows(light)) {
                continue;
            }

            if (isLava(light)) {
                light.updateLimitFade(LightLimit.target(lavaRank++, lavaCount, LavaSpots.MOST), frameCount, frameSeconds);
                continue;
            }

            // a dim lamp shines without shadows, and takes nobody's place among those that have some
            float target = ShadowCasters.isWithoutShadows(light.state) ? 0.0F : LightLimit.target(rank++, count, LightingSettings.maxRaytracedLights);
            light.updateLimitFade(target, frameCount, frameSeconds);
        }

        for (RaytracedLight light : visible) {
            if (sharesShadows(light)) {
                light.updateLimitFade(fadeOfShared(light.getSharedShadows()), frameCount, frameSeconds);
            }
        }
    }

    /** Whether a light has the shadows of lava ({@link LavaSpots}), which are counted by themselves. */
    private static boolean isLava(RaytracedLight light) {
        return light.castsOnly() && light.state.getBlock() instanceof LiquidBlock;
    }

    /** Goes up by one with every frame, see {@link RaytracedLight#isVisibleIn}. */
    static long getFrame() {
        return frameCount;
    }

    /** Whether a lamp has its shadows from a light that is there for several, which then counts in its place. */
    static boolean sharesShadows(RaytracedLight light) {
        return sharesShadows && light.getSharedShadows() != null;
    }

    private static float fadeOfShared(SharedShadows shared) {
        float fade = 1.0F;

        for (RaytracedLight light : new RaytracedLight[] {shared.light(), shared.upwards()}) {
            // the one on the far side of a wall can be out of sight, and says nothing then
            fade = light != null && light.isVisibleIn(frameCount) ? Math.min(fade, light.getLimitFade()) : fade;
        }

        return fade;
    }

    /** Whether an entity in {@code box} could be lit or cast a shadow, going by the lights of the last frame. */
    public static boolean reaches(AABB box) {
        return reaches(box, light -> true) || OwnLights.shown().reachesUnshadowed(box);
    }

    /** Whether there was any light in the last frame that {@link #reaches} goes by. */
    public static boolean shines() {
        return !visible.isEmpty() || !OwnLights.shiners().isEmpty();
    }

    /** Whether an entity in {@code box}, which isn't in the picture itself, could cast a shadow into it. */
    public static boolean castsIntoView(AABB box, ShadowsInView view) {
        return reaches(box, light -> view.seesLampShadow(box, light.x, light.y, light.z, light.info.radius()));
    }

    private static boolean reaches(AABB box, Predicate<RaytracedLight> isNeeded) {
        double distance = LightingSettings.entityShadowDistance;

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

    /**
     * Whether solid terrain is lit once the whole solid world is drawn, and not right after the terrain: the lamps'
     * shadow rays are sent from its depth first ({@link #sendLampRays}), outside of any render pass.
     */
    public static boolean waitsForLampRays() {
        return together.waitsForRays() || moving.waitsForRays();
    }

    /** Whether solid mobs are lit after the terrain then: they read what the same rays found. */
    public static boolean mobsWaitForLampRays() {
        return together.litMobsWait() || moving.litMobsWait();
    }

    public static void sendLampRays(RenderTarget target, LightFrame frame) {
        WorkNames.run("lamp rays", () -> together.sendRays(target, frame));
        WorkNames.run("moving light rays", () -> moving.sendRays(target, frame));
    }

    /** The frame has no place for the pass, so the lamps' shaders send their own rays again. */
    public static void giveUpLampRays() {
        LampRays.giveUp();
    }

    /** How many frames had the lamps' rays sent in a pass of their own, for tests. */
    public static int framesWithLampRays() {
        return together.framesWithRays();
    }

    /** The same for the lamps that move. */
    public static int framesWithMovingLampRays() {
        return moving.framesWithRays();
    }

    /** How often the lamps' grid was made again, and in how many frames every lamp ray had to be sent at once, for tests. */
    public static int[] lampRebuilds() {
        return together.rebuilds();
    }

    public static void render(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!translucent) {
            shadeMovingLights(pass, frame);
            rendered = 0;
        }

        if (together.renderTerrain(pass, frame, translucent)) {
            together.getDrawn().forEach(BlockLightRenderer::keepAnimated);
            rendered = together.getDrawn().size();
        }

        moving.renderTerrain(pass, frame, translucent);
    }

    /** The game only animates sprites that are on screen in one of its own atlases. */
    private static void keepAnimated(RaytracedLight light) {
        for (TextureAtlasSprite sprite : light.getAnimatedTextures()) {
            SpriteUtil.INSTANCE.markSpriteActive(sprite);
        }
    }

    /**
     * What the shadows of another mod's lights take from the game's light, one light after the other. Before any light is added, as
     * what they gave is only in what the game drew.
     */
    private static void shadeMovingLights(RenderPass pass, LightFrame frame) {
        for (LightShadowProvider provider : providers()) {
            List<DynamicLight> shaded = shadedWith(provider);

            if (shaded.isEmpty()) {
                continue;
            }

            if (!LightPipelines.use(pass, LightPipelines.dynamicLight(provider, null))) {
                if (provider != shadowMaps) {
                    giveUpRays();
                }

                continue;
            }

            bindTerrainTextures(pass);
            DynamicLights.bind(pass);
            EntityShadowMaps.bind(pass);
            QuadIndices.bind(pass);
            shadowMaps.startBinding();
            boundGeometry = null;

            for (DynamicLight light : shaded) {
                keepAnimated(light);
                light.shadeTerrain(pass, frame, provider, shareOf(light, provider));
            }

            pass.disableScissor();
            boundGeometry = null;
        }
    }

    private static List<DynamicLight> shadedWith(LightShadowProvider provider) {
        List<DynamicLight> shaded = new ArrayList<>();

        for (RaytracedLight light : visible) {
            if (light instanceof DynamicLight dynamic && !dynamic.isOwn() && dynamic.isShown() && shareOf(light, provider) > 0.0F) {
                shaded.add(dynamic);
            }
        }

        return shaded;
    }

    /**
     * What a shader that looks at all lamps has to know about the hardware rays to one. With {@code isInMob} there is one around
     * the lamp, which would keep its light from everything.
     */
    static int rayFlagsOf(RaytracedLight light, boolean isInMob) {
        boolean hasMobs = !isInMob && shadows.hasEntityShadows(light);
        // the point that lamps share stands for their light, and its rays are those of a lamp
        return light.castsOnly() && !light.isForLamps() ? RayTracing.lampFlagsCastingOnly(hasMobs) : RayTracing.lampFlags(hasMobs);
    }

    /** For when the driver rejected one of the shaders with rays. Everything has shadow maps from then on. */
    public static void giveUpRays() {
        RayTracing.fail(new IllegalStateException("the graphics driver rejected the ray tracing shader"));
    }

    /** Only for {@link DynamicLight#shadeTerrain}. */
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

        EntityLayers.bind(pass);

        if (!translucent) {
            shadeEntities(pass, frame);
            together.shadeEntities(pass, frame);
        }

        together.renderEntities(pass, frame, translucent);
        moving.renderEntities(pass, frame, translucent);
    }

    /** The same as {@link #shadeMovingLights} for entities. */
    private static void shadeEntities(RenderPass pass, LightFrame frame) {
        for (LightShadowProvider provider : providers()) {
            for (DynamicLight light : shadedWith(provider)) {
                DynamicLights.bind(pass);
                EntityShadowMaps.bind(pass);
                shadowMaps.startBinding();
                light.shadeEntities(pass, frame, provider, shareOf(light, provider));
            }
        }

        pass.disableScissor();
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
        nearestShadows.stop();
        nearestLava.stop();
        shadowMaps.close();
        shadowMaps.catchUp();
        together.stop();
        moving.stop();
    }

    /** When the game exits. */
    public static void close() {
        stop();
        EntityShadowMaps.close();
        together.close();
        moving.close();
        noMaterialMap().close();
        ShadowMap.getEmpty().close();
    }

    @SuppressWarnings("deprecation")
    public static void bindTerrainTextures(RenderPass pass) {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true);
        GpuTextureView blockTexture = textures.getTexture(TextureAtlas.LOCATION_BLOCKS).textureView();

        pass.setUniform("u_BlockTex", blockTexture, sampler);
        pass.setUniform("u_MaterialTex", textures.getTexture(Lighting.materialAtlasLocation).textureView(), sampler);
        CoveredSprite.bind(pass, blockTexture);
        SurfaceShading.bind(pass);
    }
}
