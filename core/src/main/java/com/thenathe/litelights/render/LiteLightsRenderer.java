package com.thenathe.litelights.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.headroom.vulkan.CardMemory;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.CameraView;
import com.thenathe.litelights.api.RealShadows;
import com.thenathe.litelights.api.RoundShadows;
import com.thenathe.litelights.api.ShadowDepth;
import com.thenathe.litelights.api.SunLight;
import com.thenathe.litelights.api.SkyReflections;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.DimensionOptions;
import com.thenathe.litelights.config.Feature;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.ShadowMapSizes;
import com.thenathe.litelights.config.ShadowReach;
import com.thenathe.litelights.render.api.LiteRenderEvents;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.compat.SodiumSupport;
import com.thenathe.litelights.render.feature.upscale.WorldScale;
import com.thenathe.litelights.render.feature.water.CameraWaterBody;
import com.thenathe.litelights.render.frame.CelestialLight;
import com.thenathe.litelights.render.frame.DimensionGate;
import com.thenathe.litelights.render.frame.FrameClock;
import com.thenathe.litelights.render.frame.FrameFlags;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.frame.FrameUniforms;
import com.thenathe.litelights.render.frame.ShownWeather;
import com.thenathe.litelights.render.frame.WeatherPreview;
import com.thenathe.litelights.render.frame.WorldProjection;
import com.thenathe.litelights.render.hdr.HdrOutput;
import com.thenathe.litelights.render.material.MaterialAtlas;
import com.thenathe.litelights.render.pipeline.TracedSunVariants;
import com.thenathe.litelights.render.pipeline.UniformBinder;
import com.thenathe.litelights.render.compat.SodiumSupport;
import com.thenathe.litelights.render.post.PostTexture;
import com.thenathe.litelights.render.post.SmoothGradients;
import com.thenathe.litelights.render.shadow.MobShadowMap;
import com.thenathe.litelights.render.shadow.RedrawPace;
import com.thenathe.litelights.render.shadow.UnseenCasters;
import com.thenathe.litelights.render.shadow.ShadowCasterStore;
import com.thenathe.litelights.render.shadow.ShadowRedrawRules;
import com.thenathe.litelights.render.shadow.SunShadowMap;
import com.thenathe.litelights.render.shadow.TerrainCasterRenderer;
import com.thenathe.litelights.render.startup.StartupTrace;
import com.thenathe.litelights.render.timing.AbTiming;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Runs LiteLights' rendering each frame: works out the frame's light and settings, keeps the shadow
 * maps current, uploads the LiteFrame block and binds LiteLights' uniforms on every pass.
 *
 * <p>Called from a handful of hooks (see the mixin.render package): device start-up, just before
 * the level is drawn, after the frame's entity draws are prepared, after the level, and from
 * {@code RenderSystem.bindDefaultUniforms}. All calls happen on the render thread.
 */
public final class LiteLightsRenderer {
    private static final LiteLightsRenderer INSTANCE = new LiteLightsRenderer();
    /** Casters are kept a little past the square's half-diagonal (radius times the square root of 2), so its corners are covered. */
    private static final double CASTER_RANGE_FACTOR = 1.42;
    private static final boolean DEBUG_SHADOWS = "shadows".equals(System.getProperty("litelights.debug"));
    /** Pretends the device can't make larger shadow maps, to try the smaller-tier fallback. */
    private static final int SHADOW_MAP_SIZE_LIMIT = Integer.getInteger("litelights.debug.shadowMapLimit", Integer.MAX_VALUE);
    /**
     * Shadows switched off for this long give their video memory back (the sun map, the caster
     * meshes, the mob map: up to about 600 MiB at Ultra). A quick off and on in the settings keeps it.
     */
    private static final long RELEASE_AFTER_NANOS = TimeUnit.SECONDS.toNanos(5);

    private final FrameState frame = new FrameState();
    private final CelestialLight celestial = new CelestialLight();
    private final WorldProjection projection = new WorldProjection();
    private final MaterialAtlas materials = new MaterialAtlas();
    private final TerrainCasterRenderer terrainCasters = new TerrainCasterRenderer();
    private final Matrix4f viewRotation = new Matrix4f();
    /** Camera-relative to clip space as the level is drawn this frame, TAA's jitter included (CameraView). */
    private final Matrix4f drawViewProjection = new Matrix4f();
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f scratchViewProjection = new Matrix4f();
    private final RedrawPace redrawPace = new RedrawPace();
    private final Vector3f scratchRayDirection = new Vector3f();
    private final Vector3d previousCamera = new Vector3d();
    private final Vector3d camera = new Vector3d();
    private boolean hasPreviousFrame;

    private @Nullable FrameUniforms uniforms;
    private @Nullable UniformBinder binder;
    private @Nullable ShadowCasterStore casters;
    private @Nullable SunShadowMap sunMap;
    private @Nullable MobShadowMap mobMap;
    private final UnseenCasters unseenCasters = new UnseenCasters();
    /** The size the sun map was made for (the chosen one, even when a smaller tier stands in); 0 for none. */
    private int sunMapWantedSize;
    private @Nullable String detailFallbackReason;
    private boolean detailFallbackShown;
    private boolean retryWantedDetail;
    private @Nullable ClientLevel level;
    private RenderSettings settings = RenderSettings.DEFAULTS;
    /** Whether the kept sun map is drawn and read. */
    private boolean shadowsActive;
    /** The light that Realtime and Ray Traced add to what the sun reaches, and the rays that find out where that is if it has any. */
    private SunShadows.@Nullable AddedLight addedLight;
    /** Whether those rays stand in for every shadow map, so that there are none. */
    private boolean raysReplaceMaps;
    private boolean rowsMarkedReady;
    private long lastRedrawNanos;
    /** When the last redraw was swapped in: Timed redraws count from here, so they never stack. */
    private long lastRedrawFinishedNanos;
    private ShadowRedrawRules.LightRule lightRule = ShadowRedrawRules.LightRule.DEFAULT;
    private RenderSettings.@Nullable Shadows lightRuleSettings;
    private boolean mobShadowsActive;
    private boolean looksOnlyChanges;
    private final OffTimer shadowsOff = new OffTimer();
    private final OffTimer mobShadowsOff = new OffTimer();
    // Diagnostics (QA harness and settings footer).
    private int redrawCount;
    private int nearChangeRedrawCount;
    private ShadowRedrawRules.Reason lastRedrawReason = ShadowRedrawRules.Reason.NONE;

    private LiteLightsRenderer() {
    }

    public static LiteLightsRenderer get() {
        return INSTANCE;
    }

    /** Registers the events LiteLights' renderer listens to. Called from the client entrypoint. */
    public void registerEvents() {
        ClientChunkEvents.CHUNK_LOAD.register((chunkLevel, chunk) -> {
            if (casters != null) {
                casters.chunkLoaded(chunkLevel, chunk.getPos().x(), chunk.getPos().z());
            }
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((chunkLevel, chunk) -> {
            if (casters != null) {
                casters.chunkUnloaded(chunkLevel, chunk.getPos().x(), chunk.getPos().z());
            }
        });
        RoundShadows.giveWayTo(new RealShadows() {
            @Override
            public float strengthFor(EntityRenderState state) {
                return creatureShadowStrength(state);
            }

            @Override
            public boolean isCasting() {
                return mobShadowsActive;
            }
        });
        LightOptions.ROUND_SHADOWS.addListener((before, now) -> followRoundShadows(now));
        followRoundShadows(LightOptions.ROUND_SHADOWS.get());
        DimensionGate.register();
        SodiumSupport.reportStartupState();
    }

    private static void followRoundShadows(LightOptions.RoundShadows choice) {
        RoundShadows.setRule(switch (choice) {
            case HIDE_WHERE_REAL -> RoundShadows.Rule.GIVE_WAY;
            case ALWAYS_HIDE -> RoundShadows.Rule.HIDE_ALL;
            case KEEP -> RoundShadows.Rule.KEEP;
        });
    }

    /** Once the GPU device exists, before anything is drawn. */
    public void createDeviceResources() {
        uniforms = new FrameUniforms();
        binder = new UniformBinder(uniforms.world(), uniforms.neutral(), uniforms.hand());
        casters = new ShadowCasterStore();
        ShadowMapSizes.setDeviceLimit(largestSunMapSize());
        long cardMemory = CardMemory.bytes();
        if (cardMemory > 0L) {
            ShadowMapSizes.setCardMemory(cardMemory);
        }
        LiteLightsClient.LOG.info("Renderer ready ({})", RenderSystem.getBackendDescription());
        StartupTrace.graphics(RenderSystem.getDevice().getDeviceInfo());
    }

    public WorldProjection projection() {
        return projection;
    }

    /** The camera the level is drawn from this frame, for the modules (api.CameraView). */
    public CameraView cameraView() {
        return cameraView;
    }

    private final CameraView cameraView = new CameraView() {
        @Override
        public double x() {
            return camera.x;
        }

        @Override
        public double y() {
            return camera.y;
        }

        @Override
        public double z() {
            return camera.z;
        }

        @Override
        public Matrix4fc drawViewProjection() {
            return drawViewProjection;
        }

        @Override
        public Matrix4fc viewProjection() {
            return frame.viewProjection;
        }
    };

    public FrameState frame() {
        return frame;
    }

    /** From GameRenderer.renderItemInHand: the hand's pass is next (true) or done (false). */
    public void setDrawingHand(boolean drawingHand) {
        if (binder != null) {
            binder.setDrawingHand(drawingHand);
        }
    }

    /** From RenderSystem.bindDefaultUniforms: every world and GUI pass gets LiteLights' uniforms. */
    public void bindUniforms(RenderPass pass) {
        if (binder != null) {
            binder.bindDefaults(pass);
        }
    }

    public void onBlockAtlasUploaded(TextureAtlas atlas, int width, int height, Map<Identifier, TextureAtlasSprite> regions) {
        materials.onAtlasUploaded(width, height, regions);
        if (casters != null) {
            casters.invalidateAll();
        }
    }

    // --- Level change notifications (from ClientLevelMixin) ---

    public void onBlockChanged(BlockPos pos) {
        if (casters != null) {
            casters.markBlockDirty(pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /**
     * While on, sections marked dirty change only light or looks (a chunk's light switched on, the
     * visual snow redrawn), never blocks, so the shadow casters don't rebuild them. Client thread.
     */
    public void setLooksOnlyChanges(boolean on) {
        looksOnlyChanges = on;
    }

    public void onSectionsDirty(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (casters == null || looksOnlyChanges) {
            return;
        }
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    casters.markSectionDirty(x, y, z);
                }
            }
        }
    }

    /**
     * The player left the world (back to the title screen, or disconnected): drops the level and
     * frees the caster meshes and shadow maps, which hold a hundred MB or more of GPU memory.
     */
    public void onWorldLeft() {
        level = null;
        if (casters != null) {
            casters.setLevel(null);
        }
        closeShadowMaps();
        if (mobMap != null) {
            mobMap.close();
            mobMap = null;
        }
        hasPreviousFrame = false;
    }

    /** The graphics device is about to close, and the world is left: lets go of what {@link #createDeviceResources} made. */
    public void closeDeviceResources() {
        materials.close();
        if (casters != null) {
            casters.close();
            casters = null;
        }
        if (binder != null) {
            binder.close();
            binder = null;
        }
        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
    }

    private void closeShadowMaps() {
        if (binder != null) {
            binder.setShadowMaps(null, null, null);
        }
        if (sunMap != null) {
            sunMap.close();
            sunMap = null;
        }
        ShadowMapSizes.setInUse(0);
    }

    /** First thing in every frame, before anything is drawn or uploaded (from GameRenderer.render). */
    public void frameStarting(GameRenderer gameRenderer) {
        FrameClock.frameStarted();
        HdrOutput.frameStarting(gameRenderer);
        StartupTrace.frameStarting();
        WorldScale.get().frameStarting();
        AbTiming.frameStarting();
    }

    /**
     * Just before the level is drawn: the camera, projection and light for this frame are known and
     * no render pass is open.
     */
    public void beforeLevel(GameRenderer gameRenderer) {
        AbTiming.beforeLevel();
        if (uniforms == null || binder == null || casters == null) {
            return;
        }
        StartupTrace.frameSetUpStarting();
        Minecraft minecraft = Minecraft.getInstance();
        followSurroundings(minecraft);
        RenderSettingsFeed.refresh();
        settings = RenderSettingsAccess.current();
        // First, so everything below that reads the main target's size reads the render size.
        WorldScale.get().beginLevel(gameRenderer, settings);
        LevelRenderState levelState = gameRenderer.gameRenderState().levelRenderState;
        CameraRenderState cameraState = levelState.cameraRenderState;
        ClientLevel currentLevel = minecraft.level;
        if (currentLevel != level) {
            level = currentLevel;
            casters.setLevel(currentLevel);
            materials.requestRebuild();
            // The old level's shadows and last frame's camera mean nothing in the new one.
            closeShadowMaps();
            hasPreviousFrame = false;
        }
        camera.set(cameraState.pos.x, cameraState.pos.y, cameraState.pos.z);
        viewRotation.set(cameraState.viewRotationMatrix);

        materials.update(currentLevel != null);
        binder.setMaterials(materials.view());

        FrameClock.update(minecraft);
        float partialTicks = levelState.worldPartialTicks;
        // The settings screen's weather preview stands in for the world's weather in everything
        // LiteLights draws; the world's own weather is never touched.
        WeatherPreview.update();
        float rain = WeatherPreview.rain(currentLevel == null ? 0.0f : ShownWeather.rain(currentLevel, partialTicks));
        float thunder = WeatherPreview.thunder(currentLevel == null ? 0.0f : ShownWeather.thunder(currentLevel, partialTicks));
        float sunAngle = levelState.skyRenderState.sunAngle;
        float moonAngle = levelState.skyRenderState.moonAngle;
        if (settings.hasPreview()) {
            // The settings screen's time-of-day preview: light and shadows as at that time, while
            // the world's own time runs on untouched.
            sunAngle = CelestialLight.sunAngleForDayTime(settings.previewDayTime());
            moonAngle = sunAngle + (float) Math.PI;
        }
        celestial.update(sunAngle, moonAngle, rain, thunder, settings.shadows().sunlightColour());

        boolean hasSun = currentLevel != null && currentLevel.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD;
        // In a small body of water (a fish tank) the frame is drawn as from the air (CameraWaterBody).
        boolean cameraUnderwater = CameraWaterBody.get().seenFluid(cameraState.fogType) == FogType.WATER;
        // Switched off by a setting, or no sun here; not only paused under water or by a retry delay.
        boolean shadowsWanted = hasSun && settings.shadows().enabled() && DimensionGate.allows(DimensionOptions.Aspect.SHADOWS);
        boolean shadowsShown = shadowsWanted && (!cameraUnderwater || settings.shadows().inWater());
        TracedSunVariants.use(null);
        shadowsActive = shadowsShown && RenderFeatureStatus.mayRun(RenderFeature.SHADOWS);
        SunShadows worldSun = shadowsActive ? sunOfWorldShaders() : null;
        raysReplaceMaps = worldSun != null && worldSun.replacesMaps();
        if (raysReplaceMaps) {
            goWithoutShadowMaps();
        } else {
            updateSunShadows(minecraft);
        }
        addedLight = shadowsActive && worldSun != null ? sunInFirstDraw(worldSun, sunAngle) : null;
        boolean sunMapWanted = shadowsWanted && !raysReplaceMaps;
        boolean mobMapWanted = sunMapWanted && settings.shadows().entityShadows();
        mobShadowsActive = settings.shadows().entityShadows() && shadowsActive && RenderFeatureStatus.mayRun(RenderFeature.MOB_SHADOWS);
        releaseShadowMemoryWhenOff(sunMapWanted, mobMapWanted);

        updateMobShadowPlacement();
        fillFrame(gameRenderer, currentLevel, rain, thunder, cameraUnderwater);
        LiteRenderEvents.FRAME_UPDATE.invoker().onFrameUpdate(frame, settings);
        uniforms.update(frame);
        GpuTextureView keptMap = shadowsActive && sunMap != null ? sunMap.frontView() : null;
        SunShadows.Rays rays = addedLight == null ? null : addedLight.rays();
        binder.setTracedAtlas(rays == null ? null : rays.blockAtlas());
        binder.setShadowMaps(keptMap, keptMap == null ? null : sunMap.previousView(),
            mobShadowsActive && mobMap != null ? mobMap.view() : null);
        StartupTrace.frameSetUpDone();
    }

    /** The reach and size of the shadow map can go by how far land is drawn and how fine blocks' textures are. */
    private static void followSurroundings(Minecraft minecraft) {
        boolean isLandOther = ShadowReach.setRenderDistance(minecraft.options.getEffectiveRenderDistance());
        boolean isPackOther = ShadowMapSizes.setPackTexelsPerBlock(PackResolution.mostBlocks());
        if (isLandOther || isPackOther) {
            LiteLightsConfig.registry().followedChanged(LiteLightsOptions.SHADOW_REACH);
        }
    }

    /** The sun of Realtime and Ray Traced, or null in the other modes and where not all terrain is drawn by shaders that know of it. */
    private @Nullable SunShadows sunOfWorldShaders() {
        return SodiumSupport.shaderOverrideEnabled() ? SunLight.shadowsFor(settings.shadows().method()) : null;
    }

    /** What the sun adds in Realtime and Ray Traced, or null if the light has to be drawn by itself, with shadows of its own. */
    private SunShadows.@Nullable AddedLight sunInFirstDraw(SunShadows provider, float sunAngle) {
        RenderSettings.Shadows shadows = settings.shadows();
        SunShadows.AddedLight added = provider.addedLight(new SunShadows.Placement(
            sunAngle, celestial.moonCastsShadows(), camera.x, camera.y, camera.z, shadows.mapReach(), shadows.glide()));
        if (added != null && added.rays() != null) {
            TracedSunVariants.use(provider);
            if (raysReplaceMaps) {
                markRowsReady();
            }
        }
        return added;
    }

    /** At once, unlike {@link #releaseShadowMemoryWhenOff}, which leaves the meshes of the casters for a quick change of mind. */
    private void goWithoutShadowMaps() {
        casters.clearChanges();
        closeShadowMaps();
        if (mobMap != null) {
            mobMap.close();
            mobMap = null;
        }
    }

    private void updateSunShadows(Minecraft minecraft) {
        if (!shadowsActive) {
            casters.clearChanges();
            return;
        }
        int wantedSize = wantedSunMapSize(settings.shadows());
        int distance = settings.shadows().mapReach();
        boolean keepsPace = settings.shadows().redraw() == RenderSettings.ShadowRedraw.EVERY_FRAME;
        boolean glides = keepsPace && settings.shadows().glide();
        if (sunMap == null || wantedSize != sunMapWantedSize || sunMap.shadowDistance() != distance
            || sunMap.keepsPace() != keepsPace || sunMap.glides() != glides || retryWantedDetail) {
            retryWantedDetail = false;
            closeShadowMaps();
            String outerStep = StartupTrace.beginStep("making the sun shadow map");
            try {
                sunMap = createSunMap(wantedSize, distance, keepsPace, glides);
                sunMapWantedSize = wantedSize;
                ShadowMapSizes.setInUse(sunMap.size());
            } catch (RuntimeException error) {
                RenderFeatureStatus.failed(RenderFeature.SHADOWS, error);
                shadowsActive = false;
                return;
            } finally {
                StartupTrace.endStep(outerStep);
            }
        }
        casters.update(camera.x, camera.z, sunMap.coverageRadius() * CASTER_RANGE_FACTOR);
        try {
            GpuTextureView blockAtlas = minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).textureView();
            if (keepsPace) {
                if (glides) {
                    glideAlong(distance, blockAtlas);
                } else {
                    redrawInThisFrameIfDue(distance, blockAtlas);
                }
                RenderFeatureStatus.succeeded(RenderFeature.SHADOWS);
                return;
            }
            // When the time of day jumps or races, the map follows the sun at once rather than
            // waiting for a fade, and a jump restarts a redraw that is still drawing the old light.
            boolean hurried = FrameClock.timeHurried();
            if (hurried) {
                sunMap.endFade();
            }
            if (!sunMap.isDrawing() && !sunMap.isFading() || FrameClock.timeJumped()) {
                startRedrawIfDue(distance, hurried);
            }
            if (sunMap.isDrawing()) {
                boolean clear = sunMap.isFirstRedrawFrame();
                LongArrayList batch = sunMap.takeThisFramesSections();
                terrainCasters.draw(sunMap, batch, casters, blockAtlas, clear);
                StartupTrace.shadowSectionsDrawn(batch.size());
                if (!sunMap.isDrawing()) {
                    sunMap.finishRedraw(settings.shadows().glide());
                    redrawFinished();
                }
            }
            RenderFeatureStatus.succeeded(RenderFeature.SHADOWS);
        } catch (RuntimeException error) {
            RenderFeatureStatus.failed(RenderFeature.SHADOWS, error);
            shadowsActive = false;
        }
    }

    private void redrawFinished() {
        lastRedrawFinishedNanos = System.nanoTime();
        StartupTrace.shadowRedrawFinished();
        markRowsReady();
    }

    private void markRowsReady() {
        if (!rowsMarkedReady) {
            rowsMarkedReady = true;
            RenderFeatureStatus.markReady("shadows", "mob_shadows", "underwater_shadows", "pixel_lock");
            showDetailFallback();
        }
    }

    /**
     * Realtime and Ray Traced: shadows are blended from a map of where the light was a moment ago to one of where it will be,
     * so that they are where the light is in every frame, and only one of the two is drawn when the light has passed the other.
     */
    private void glideAlong(int distance, GpuTextureView blockAtlas) {
        Vector3d anchor = sunMap.frontAnchor();
        double nearestChange = sunMap.hasMap()
            ? casters.nearestChangeWithin(anchor.x, anchor.z, sunMap.coverageRadius(), camera.x, camera.z)
            : Double.POSITIVE_INFINITY;
        long now = System.nanoTime();
        boolean castersChanged = ShadowRedrawRules.casterChangeIsDueForGlide(nearestChange, now - lastRedrawNanos);
        boolean cameraLeft = sunMap.hasMap() && ShadowRedrawRules.cameraLeftArea(anchor.x, anchor.z, camera.x, camera.z, distance);
        float angle = celestial.shadowLightAngle();
        if (sunMap.placeForGlide(angle, camera, castersChanged || cameraLeft, !Double.isInfinite(nearestChange), isZeroToOneDepth(), now)) {
            noteRedraw(cameraLeft ? ShadowRedrawRules.Reason.CAMERA_MOVED
                : castersChanged ? ShadowRedrawRules.Reason.CASTERS_CHANGED : ShadowRedrawRules.Reason.LIGHT_MOVED, nearestChange);
            StartupTrace.shadowSectionsDrawn(terrainCasters.drawFrame(sunMap, casters, blockAtlas));
            sunMap.finishHalf();
            redrawFinished();
        }
        sunMap.blendHalves(angle);
    }

    /**
     * The same without gliding: draws the whole map now if it would come out differently than it is, for the light of this very frame,
     * in every frame or as many times a second as the player chose. If the next frame is going to draw it again, only what this
     * view can show is drawn. A light that stands still gets all of it, and then the map is left alone.
     */
    private void redrawInThisFrameIfDue(int distance, GpuTextureView blockAtlas) {
        long now = System.nanoTime();
        int perSecond = settings.shadows().redrawsPerSecond();
        boolean isEveryFrame = redrawPace.coversEveryFrame(perSecond, now);
        Vector3d anchor = sunMap.frontAnchor();
        Matrix4f viewProjection = scratchViewProjection.set(projection.unjittered()).mul(viewRotation);
        double nearestChange = sunMap.hasMap()
            ? casters.nearestChangeWithin(anchor.x, anchor.z, sunMap.coverageRadius(), camera.x, camera.z)
            : Double.POSITIVE_INFINITY;
        boolean cameraLeft = ShadowRedrawRules.cameraLeftArea(anchor.x, anchor.z, camera.x, camera.z, distance);
        boolean lacksCasters = sunMap.lacksCasters(camera, viewProjection);
        ShadowRedrawRules.Reason reason = ShadowRedrawRules.decideEveryFrame(sunMap.drawnLightDirection(), celestial.shadowLightDirection(),
            cameraLeft, !Double.isInfinite(nearestChange), lacksCasters);
        // What would leave places without shadows, or with ones from another time of day, doesn't wait for its turn.
        boolean isUrgent = !sunMap.hasMap() || cameraLeft || lacksCasters || FrameClock.timeJumped();
        if (reason == ShadowRedrawRules.Reason.NONE || !isUrgent && !redrawPace.isDue(now)) {
            return;
        }
        redrawPace.drawn(perSecond, now);
        noteRedraw(reason, nearestChange);
        boolean onlyInView = isEveryFrame && reason == ShadowRedrawRules.Reason.LIGHT_MOVED && !SunShadowMap.wholeForQa
            && !AbTiming.flipped(TerrainCasterRenderer.DRAW_ALL);
        sunMap.placeForFrame(celestial.shadowLightDirection(), camera, viewProjection, isZeroToOneDepth(), onlyInView);
        int sections = terrainCasters.drawFrame(sunMap, casters, blockAtlas);
        StartupTrace.shadowSectionsDrawn(sections);
        sunMap.finishFrame();
        redrawFinished();
    }

    /**
     * Frees the shadow maps and caster meshes once shadows have been off for {@link #RELEASE_AFTER_NANOS},
     * and the mob map once Creature shadows have. Turning them back on makes the maps again and
     * rebuilds the casters, nearest first, as after joining a world.
     */
    private void releaseShadowMemoryWhenOff(boolean shadowsWanted, boolean mobShadowsWanted) {
        long now = System.nanoTime();
        if (shadowsOff.releaseDue(shadowsWanted, now)) {
            long sunBytes = sunMap == null ? 0L : sunMap.bytes();
            long casterBytes = casters.memory().reservedBytes();
            closeShadowMaps();
            casters.releaseMeshes();
            if (sunBytes + casterBytes > 0) {
                LiteLightsClient.LOG.info("Shadows are off: freed {} MiB of video memory (sun map {} MiB, caster meshes {} MiB)",
                    (sunBytes + casterBytes) >> 20, sunBytes >> 20, casterBytes >> 20);
            }
        }
        if (mobShadowsOff.releaseDue(mobShadowsWanted, now) && mobMap != null) {
            mobMap.close();
            mobMap = null;
        }
    }

    /** Measures how long something has been unwanted, and says once per such stretch when to free it. */
    private static final class OffTimer {
        private long offSinceNanos;
        private boolean off;
        private boolean released;

        boolean releaseDue(boolean wanted, long now) {
            if (wanted) {
                off = false;
                released = false;
                return false;
            }
            if (!off) {
                off = true;
                offSinceNanos = now;
            }
            if (!released && now - offSinceNanos >= RELEASE_AFTER_NANOS) {
                released = true;
                return true;
            }
            return false;
        }
    }

    /** The sun map size the settings ask for: the Detail tier's, or the typed size held to what this device allows. */
    private static int wantedSunMapSize(RenderSettings.Shadows shadows) {
        return shadows.detail() == RenderSettings.ShadowDetail.CUSTOM ? ShadowMapSizes.round(shadows.customMapSize()) : shadows.sunMapSize();
    }

    private static int largestSunMapSize() {
        return Math.min(RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.D32_FLOAT), SHADOW_MAP_SIZE_LIMIT);
    }

    /**
     * Makes the sun map at the chosen size, or at the largest smaller tier the device can hold: a
     * size the device can't make at all is skipped straight away, and if allocating the textures
     * fails the next tier down is tried (a custom size drops to the largest fixed tier that works).
     * The Shadows row says when a smaller size is in use, with a Retry that tries the chosen one
     * again. Throws only when even Fastest can't be made.
     */
    private SunShadowMap createSunMap(int wantedSize, int distance, boolean keepsPace, boolean glides) {
        int[] sizes = RenderSettings.ShadowDetail.sizesToTry(wantedSize, largestSunMapSize());
        if (sizes.length == 0) {
            throw new IllegalStateException("This device can't make a " + RenderSettings.ShadowDetail.FASTEST.mapSize() + " shadow map");
        }
        detailFallbackReason = sizes[0] == wantedSize ? null : "litelights.shadows.detail_too_large";
        for (int attempt = 0; ; attempt++) {
            int size = sizes[attempt];
            long started = System.nanoTime();
            try {
                SunShadowMap map = new SunShadowMap(size, distance, keepsPace, glides);
                StartupTrace.sunShadowMapMade(size, System.nanoTime() - started);
                showDetailFallback();
                return map;
            } catch (RuntimeException error) {
                if (attempt + 1 >= sizes.length) {
                    throw error;
                }
                LiteLightsClient.LOG.warn("Couldn't make a {} sun shadow map, trying {}: {}", size, sizes[attempt + 1], error.toString());
                detailFallbackReason = "litelights.shadows.detail_no_memory";
            }
        }
    }

    /** Shows on the Shadows row that a smaller detail than chosen is in use, or clears that note. */
    private void showDetailFallback() {
        if (detailFallbackReason != null) {
            Feature.of("shadows").markFailed(detailFallbackReason, () -> retryWantedDetail = true);
            detailFallbackShown = true;
        } else if (detailFallbackShown) {
            detailFallbackShown = false;
            RenderFeatureStatus.markReady("shadows");
        }
    }

    /** Starts a redraw of the sun map if the light, the camera or the casters in range call for one. */
    private void startRedrawIfDue(int distance, boolean hurried) {
        Vector3d anchor = sunMap.frontAnchor();
        double nearestChange = sunMap.hasMap()
            ? casters.nearestChangeWithin(anchor.x, anchor.z, sunMap.coverageRadius(), camera.x, camera.z)
            : Double.POSITIVE_INFINITY;
        long now = System.nanoTime();
        boolean castersChanged = ShadowRedrawRules.casterChangeIsDue(nearestChange, now - lastRedrawNanos);
        ShadowRedrawRules.Reason reason = ShadowRedrawRules.decide(sunMap.drawnLightDirection(), celestial.shadowLightDirection(),
            anchor.x, anchor.z, camera.x, camera.z, distance, castersChanged, lightRule(settings.shadows()), now - lastRedrawFinishedNanos);
        if (reason != ShadowRedrawRules.Reason.NONE) {
            noteRedraw(reason, nearestChange);
            sunMap.beginRedraw(celestial.shadowLightDirection(), camera, casters, isZeroToOneDepth(), hurried);
        }
    }

    private void noteRedraw(ShadowRedrawRules.Reason reason, double nearestChange) {
        if (reason == ShadowRedrawRules.Reason.CASTERS_CHANGED && nearestChange <= ShadowRedrawRules.NEAR_CHANGE_BLOCKS) {
            nearChangeRedrawCount++;
        }
        casters.clearChanges();
        lastRedrawNanos = System.nanoTime();
        redrawCount++;
        lastRedrawReason = reason;
    }

    /** The Shadow redraw setting as the redraw rules take it, made again only when the settings change. */
    private ShadowRedrawRules.LightRule lightRule(RenderSettings.Shadows shadows) {
        if (shadows != lightRuleSettings) {
            lightRuleSettings = shadows;
            lightRule = shadows.redraw() == RenderSettings.ShadowRedraw.TIMED
                ? ShadowRedrawRules.LightRule.timed(shadows.redrawSeconds())
                : ShadowRedrawRules.LightRule.bySunMovement(shadows.redrawAngleDegrees());
        }
        return lightRule;
    }

    /** While the game picks what it draws: starts looking for entities it leaves out whose shadow is in the picture. */
    public void beginUnseenCasters(Camera camera) {
        if (mobShadowsActive && raysReplaceMaps) {
            unseenCasters.begin(camera, celestial.shadowLightDirection(), settings.shadows().mobReach());
        } else if (mobShadowsActive && mobMap != null) {
            unseenCasters.begin(camera, mobMap.lightDirection(), mobMap.reach());
        } else {
            unseenCasters.begin(camera, null, 0.0);
        }
    }

    /** Whether the game should draw an entity that isn't in the picture, for its shadow. */
    public boolean wantsUnseen(Entity entity, Frustum frustum, float partialTick) {
        return unseenCasters.wants(entity, frustum, partialTick);
    }

    private void updateMobShadowPlacement() {
        if (!mobShadowsActive || raysReplaceMaps) {
            return;
        }
        int size = settings.shadows().mobMapSize();
        if (mobMap == null || mobMap.size() != size) {
            if (mobMap != null) {
                mobMap.close();
                mobMap = null;
            }
            try {
                mobMap = new MobShadowMap(size);
            } catch (RuntimeException error) {
                // As with the sun map: the Creature shadows row says why, and it is tried again later.
                RenderFeatureStatus.failed(RenderFeature.MOB_SHADOWS, error);
                mobShadowsActive = false;
                return;
            }
        }
        // Mob shadows use the same light direction as the cached map, so both maps agree.
        mobMap.place(drawnLightDirection(), camera, settings.shadows().mobReach(), isZeroToOneDepth(), sunMap != null && sunMap.keepsPace());
    }

    /** After the frame's entity draws are prepared, inside LevelRenderer.render, with no pass open. */
    public void onFeaturesPrepared(FeatureRenderDispatcher.PreparedFrame preparedFrame) {
        if (!mobShadowsActive || mobMap == null || binder == null || uniforms == null) {
            return;
        }
        StartupTrace.mobShadowMapStarting();
        try {
            mobMap.draw(preparedFrame, viewRotation, binder);
            RenderFeatureStatus.succeeded(RenderFeature.MOB_SHADOWS);
        } catch (RuntimeException error) {
            RenderFeatureStatus.failed(RenderFeature.MOB_SHADOWS, error);
        }
        StartupTrace.mobShadowMapDrawn();
    }

    public void afterLevel(GameRenderer gameRenderer) {
        AbTiming.afterLevel();
        if (uniforms == null) {
            return;
        }
        StartupTrace.levelDrawn();
        LiteRenderEvents.AFTER_LEVEL.invoker().afterLevel(gameRenderer.mainRenderTarget(), frame);
        StartupTrace.postChainDone();
        PostTexture.closeIdle();
    }

    private void fillFrame(GameRenderer gameRenderer, @Nullable ClientLevel currentLevel, float rain, float thunder,
                           boolean cameraUnderwater) {
        fillMatrices();
        fillLightAndTime(currentLevel, rain, thunder);
        fillShadowInfo();
        var target = gameRenderer.mainRenderTarget();
        frame.screen.set(target.width, target.height, 1.0f / target.width, 1.0f / target.height);
        frame.mipBias = WorldScale.get().mipBias();
        frame.hdrGlow = HdrOutput.glowScale() - 1.0f;
        frame.smoothingStep = SmoothGradients.step();
        frame.sunAndMoonSize = LiteLightsOptions.SUN_AND_MOON_SIZE.get().scale();

        frame.featureFlags = featureFlags(cameraUnderwater);
        frame.pixelLockFlags = pixelLockFlags(settings.pixelLock());
        frame.featureValuesD.x = PackResolution.packedWaterGrid();
        frame.materialGridShift = materials.gridShift();
        System.arraycopy(materials.oreRocks(), 0, frame.oreRocks, 0, frame.oreRocks.length);
        SkyReflections.current().write(frame.shine);
    }

    private void fillMatrices() {
        // View-projection for camera-relative positions, and last frame's rebased onto this camera.
        Matrix4f viewProjection = scratchViewProjection.set(projection.unjittered()).mul(viewRotation);
        if (hasPreviousFrame) {
            frame.viewProjectionPrevious.set(previousViewProjection).translate(
                (float) (camera.x - previousCamera.x), (float) (camera.y - previousCamera.y), (float) (camera.z - previousCamera.z));
        } else {
            frame.viewProjectionPrevious.set(viewProjection);
        }
        frame.viewProjection.set(viewProjection);
        frame.inverseViewProjection.set(viewProjection).invert();
        drawViewProjection.set(projection.drawn()).mul(viewRotation);
        previousViewProjection.set(viewProjection);
        previousCamera.set(camera);
        hasPreviousFrame = true;
    }

    private void fillLightAndTime(@Nullable ClientLevel currentLevel, float rain, float thunder) {
        frame.sunDirection.set(celestial.sunDirection(), celestial.sunDirection().y);
        frame.moonDirection.set(celestial.moonDirection(), celestial.moonDirection().y);
        frame.shadowLightDirection.set(drawnLightDirection(), celestial.moonCastsShadows() ? 1.0f : 0.0f);
        frame.sunColor.set(celestial.sunColor(), celestial.daylight());
        frame.ambientColor.set(celestial.ambientColor(), celestial.nightTone());

        BlockPos cameraBlock = BlockPos.containing(camera.x, camera.y, camera.z);
        frame.cameraBlockX = cameraBlock.getX();
        frame.cameraBlockY = cameraBlock.getY();
        frame.cameraBlockZ = cameraBlock.getZ();
        frame.cameraFraction.set((float) (camera.x - cameraBlock.getX()), (float) (camera.y - cameraBlock.getY()), (float) (camera.z - cameraBlock.getZ()));
        frame.dimensionKind = dimensionKind(currentLevel);

        float sunAngleTurns = (float) (Math.atan2(-celestial.sunDirection().x, celestial.sunDirection().y) / (Math.PI * 2.0));
        frame.time.set(sunAngleTurns - (float) Math.floor(sunAngleTurns), FrameClock.shaderSeconds(), 0.0f, 0.0f);
        frame.weather.set(rain, thunder, 0.0f, 0.0f);
    }

    /** The light the shadows on screen were drawn with, which the sun itself may have left behind a little. */
    private Vector3f drawnLightDirection() {
        if (addedLight != null && addedLight.rays() != null) {
            return scratchRayDirection.set(addedLight.rays().toLight());
        }
        boolean isKept = sunMap != null && sunMap.hasMap() && !sunMap.keepsPace();
        return isKept ? sunMap.frontSpace().lightDirection() : celestial.shadowLightDirection();
    }

    private void fillShadowInfo() {
        RenderSettings.Shadows shadows = settings.shadows();
        frame.shadowParams.set(shadows.darkness(), ShadowDepth.forExtraDarkness(shadows.sunBrightness()), shadows.sunlightColour(), shadows.reach());
        if (sunMap != null) {
            sunMap.frontSpace().cameraRelative(camera.x, camera.y, camera.z, frame.sunShadowMatrix);
            sunMap.previousSpace().cameraRelative(camera.x, camera.y, camera.z, frame.sunShadowMatrixPrevious);
        }
        if (mobMap != null) {
            frame.mobShadowMatrix.set(mobMap.cameraRelativeMatrix());
        }
        if (addedLight == null) {
            frame.addedSun.zero();
            frame.tracedSun = 0L;
        } else {
            frame.addedSun.set(addedLight.color(), FrameFlags.addedSun(addedLight.onMobs(), addedLight.onGlass()));
            frame.tracedSun = addedLight.rays() == null ? 0L : addedLight.rays().address();
        }
        frame.sunHasOnlyRays = raysReplaceMaps && frame.tracedSun != 0L;
        frame.shadowMapInfo.set(
            sunMap == null ? 1 : sunMap.size(), sunMap == null ? 1 : (float) sunMap.blocksPerTexel(),
            mobMap == null ? 1 : mobMap.size(), mobMap == null ? 1 : (float) mobMap.blocksPerTexel());
        frame.shadowFade.set(sunMap == null ? 1.0f : sunMap.fadeWeight(), shadowsActive ? celestial.lightStrength() : 0.0f, 0.0f,
            shadows.offset().texels());
    }

    private int featureFlags(boolean cameraUnderwater) {
        RenderSettings.Shadows shadows = settings.shadows();
        int flags = 0;
        boolean sunMapReady = shadowsActive && sunMap != null && sunMap.hasMap();
        if (shadowsActive) {
            flags |= FrameFlags.FEATURE_SHADOWS;
            if (shadows.lightModel() == RenderSettings.LightModel.RELIT) {
                flags |= FrameFlags.FEATURE_ENHANCED_SHADOWS;
            }
        }
        if (sunMapReady) {
            flags |= FrameFlags.FEATURE_SUN_MAP;
            if (sunMap.isFading()) {
                flags |= FrameFlags.FEATURE_SUN_MAP_FADING;
            }
        }
        if (mobShadowsActive && mobMap != null) {
            flags |= FrameFlags.FEATURE_MOB_SHADOWS | FrameFlags.FEATURE_MOB_MAP;
        }
        if (cameraUnderwater) {
            flags |= FrameFlags.FEATURE_CAMERA_UNDERWATER;
        }
        if (Minecraft.getInstance().options.improvedTransparency().get()) {
            flags |= FrameFlags.FEATURE_IMPROVED_TRANSPARENCY;
        }
        if (settings.lighting().glowHeat()) {
            flags |= FrameFlags.FEATURE_ENHANCED_LIGHT;
        }
        if (materials.view() != null) {
            flags |= FrameFlags.FEATURE_MATERIALS;
        }
        if (DEBUG_SHADOWS) {
            flags |= FrameFlags.FEATURE_DEBUG_SHADOWS;
        }
        return flags;
    }

    private static int pixelLockFlags(RenderSettings.PixelLock lock) {
        int flags = 0;
        flags |= lock.shadows() ? FrameFlags.LOCK_SHADOWS : 0;
        flags |= lock.sunbeams() ? FrameFlags.LOCK_LIGHT_RAYS : 0;
        flags |= lock.softEdges() ? FrameFlags.SOFT_EDGES : 0;
        flags |= lock.softerWithDistance() ? FrameFlags.SOFT_DISTANCE : 0;
        // only where there is both a lock and a blur for it to be about
        boolean isBlurred = lock.softEdges() || lock.softerWithDistance();
        flags |= lock.shadows() && isBlurred && lock.blurOverTexels() ? FrameFlags.BLUR_OVER_TEXELS : 0;
        return flags;
    }

    private static int dimensionKind(@Nullable ClientLevel level) {
        if (level == null || level.dimension() == Level.OVERWORLD) {
            return FrameFlags.DIMENSION_OVERWORLD;
        }
        if (level.dimension() == Level.NETHER) {
            return FrameFlags.DIMENSION_NETHER;
        }
        if (level.dimension() == Level.END) {
            return FrameFlags.DIMENSION_END;
        }
        return FrameFlags.DIMENSION_MODDED;
    }

    private static boolean isZeroToOneDepth() {
        return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
    }

    // --- Diagnostics, read by the QA harness and the settings screen's footer ---

    /** How many times the cached sun map has been redrawn since start-up. */
    public int sunMapRedrawCount() {
        return redrawCount;
    }

    /** Redraws caused by caster changes near the camera (the player building, or a false positive). */
    public int nearChangeRedrawCount() {
        return nearChangeRedrawCount;
    }

    /** Section rebuilds that were dropped because their caster geometry was unchanged. */
    public long unchangedCasterRebuilds() {
        return casters == null ? 0 : casters.unchangedRebuilds();
    }

    /** QA: degrees between the light the sun map was drawn with and the light now (0 without a map). */
    public float shadowLagDegreesForQa() {
        if (sunMap == null || sunMap.drawnLightDirection() == null) {
            return 0.0f;
        }
        Vector3f shown = new Vector3f(sunMap.drawnLightDirection());
        if (sunMap.glides() && sunMap.isFading()) {
            shown.lerp(sunMap.previousSpace().lightDirection(), 1.0f - sunMap.fadeWeight()).normalize();
        }
        Vector3fc light = celestial.shadowLightDirection();
        return (float) Math.toDegrees(Math.atan2(shown.cross(light, new Vector3f()).length(), shown.dot(light)));
    }

    /** QA: the light the shadows on screen were drawn with, whichever method they come from. */
    public Vector3f drawnLightDirectionForQa() {
        return new Vector3f(drawnLightDirection());
    }

    public ShadowRedrawRules.Reason lastRedrawReason() {
        return lastRedrawReason;
    }

    /** QA: whether the mob shadow map had any caster drawn into it last frame. */
    public boolean mobShadowCastersDrawnForQa() {
        return mobMap != null && mobMap.drewCasters();
    }

    /** QA: builds every shadow caster again (after a change to how blocks are drawn, such as leaves). */
    public void rebuildCastersForQa() {
        if (casters != null) {
            casters.invalidateAll();
        }
    }

    /** QA: makes the sun map again and draws it from scratch on the next frames. */
    public void remakeSunMapForQa() {
        retryWantedDetail = true;
    }

    /** QA: the sun map, to read it back, or null while there is none. */
    public @Nullable SunShadowMap sunMapForQa() {
        return sunMap;
    }

    public int casterSectionCount() {
        return casters == null ? 0 : casters.builtCount();
    }

    public ShadowCasterStore.@Nullable Memory casterMemory() {
        return casters == null ? null : casters.memory();
    }

    public int casterSectionsPending() {
        return casters == null || !shadowsActive || raysReplaceMaps ? 0 : casters.pendingInRange();
    }

    public boolean shadowsActive() {
        return shadowsActive;
    }

    /** Whether the sun or moon has rays this frame, with the map there for what lies past them unless {@link #raysReplaceMaps}. */
    public boolean sunHasRays() {
        return addedLight != null && addedLight.rays() != null;
    }

    /** Whether there is no shadow map this frame because rays have all shadows. */
    public boolean raysReplaceMaps() {
        return raysReplaceMaps;
    }

    /**
     * Whether this frame has shadows of entities, from the mob map or from rays that replace it (Shadows and
     * Creature shadows on, with a sun or moon to cast them).
     */
    public boolean drawsCreatureShadows() {
        return mobShadowsActive;
    }

    /**
     * How much of a real shadow the mob map gives an entity, for vanilla's round one to give way to:
     * none out of the sky's reach (a cave, a closed room) or with the sun or moon at the horizon, and all
     * of it as soon as the shadow is clearly there. Past Mob shadow distance the round one is all there is.
     */
    private float creatureShadowStrength(EntityRenderState state) {
        if (!mobShadowsActive) {
            return 0.0f;
        }
        float skyReach = Math.min((state.lightCoords >> 20 & 0xF) / 4.0f, 1.0f);
        float reach = settings.shadows().mobReach();
        // The end of the reach as the shader fades it (lite_mob_shadow).
        float inReach = Math.clamp((reach - (float) Math.sqrt(state.distanceToCameraSq)) * 16.0f / reach, 0.0f, 1.0f);
        return inReach * skyReach * Math.min(celestial.lightStrength() * settings.shadows().darkness() * 4.0f, 1.0f);
    }

    /** How many of the shadow maps (two sun map textures count as one) hold GPU memory now. */
    public int shadowMapsAllocated() {
        return (sunMap == null ? 0 : 1) + (mobMap == null ? 0 : 1);
    }

    /**
     * Binds LiteLights' uniforms with the world frame on a pass opened after the level (post
     * passes), where {@code bindDefaultUniforms} would give the neutral frame.
     */
    /** The Layered clouds' shade for surfaces drawn after them (render.feature.clouds.LayeredDraw), or null for none. */
    public void setCloudShade(@Nullable GpuTextureView view) {
        if (binder != null) {
            binder.setCloudShade(view);
        }
    }

    /** Vanilla's sky picture while the level's main passes draw (mixin.skyfog.LevelRendererSkyPictureMixin), or null. */
    public void setSkyPicture(@Nullable GpuTextureView view) {
        if (binder != null) {
            binder.setSkyPicture(view);
        }
    }

    public void bindWorldUniforms(RenderPass pass) {
        if (binder != null && uniforms != null) {
            binder.bind(pass, uniforms.world());
        }
    }

    /**
     * Vanilla's default uniforms and LiteLights' with the world frame in one go, for passes after
     * the level (the post chain): the same bindings as {@code bindDefaultUniforms} followed by
     * {@link #bindWorldUniforms}, without binding LiteLights' five twice.
     */
    public void bindDefaultAndWorldUniforms(RenderPass pass) {
        if (binder == null || AbTiming.flipped(BIND_TWICE)) {
            RenderSystem.bindDefaultUniforms(pass);
            bindWorldUniforms(pass);
            return;
        }
        binder.setWorldFrameByDefault(true);
        try {
            RenderSystem.bindDefaultUniforms(pass);
        } finally {
            binder.setWorldFrameByDefault(false);
        }
    }

    /** A/B switch: side B binds the post passes' uniforms twice, as 1.1.9 did. */
    public static final String BIND_TWICE = "post.bind_twice";
}
