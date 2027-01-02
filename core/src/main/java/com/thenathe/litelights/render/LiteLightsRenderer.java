package com.thenathe.litelights.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.ArrivalBudget;
import com.thenathe.litelights.api.CameraView;
import com.thenathe.litelights.api.FrameLog;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.api.ModuleEvents;
import com.thenathe.litelights.api.RealShadows;
import com.thenathe.litelights.api.RoundShadows;
import com.thenathe.litelights.api.ShadowDepth;
import com.thenathe.litelights.api.SunLight;
import com.thenathe.litelights.api.SkyReflections;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.DimensionOptions;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.ShadowReach;
import com.thenathe.litelights.render.api.LiteRenderEvents;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.compat.SharedSections;
import com.thenathe.litelights.render.compat.SodiumSupport;
import com.thenathe.litelights.render.feature.lightning.CloudLightning;
import com.thenathe.litelights.render.feature.upscale.WorldScale;
import com.thenathe.litelights.render.feature.water.CameraWaterBody;
import com.thenathe.litelights.render.frame.CelestialLight;
import com.thenathe.litelights.render.gridrays.BlockGrid;
import com.thenathe.litelights.render.gridrays.MoverDirections;
import com.thenathe.litelights.render.gridrays.MoverBoxes;
import com.thenathe.litelights.render.gridrays.Movers;
import com.thenathe.litelights.render.gridrays.ShadowMaskPass;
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
import com.thenathe.litelights.render.pipeline.LandShading;
import com.thenathe.litelights.render.pipeline.TracedSunVariants;
import com.thenathe.litelights.render.pipeline.UniformBinder;
import com.thenathe.litelights.render.compat.SodiumSupport;
import com.thenathe.litelights.render.post.LitePostChain;
import com.thenathe.litelights.render.post.PostSlot;
import com.thenathe.litelights.render.post.PostTexture;
import com.thenathe.litelights.render.post.SmoothGradients;
import com.thenathe.litelights.render.shadow.UnseenCasters;
import com.thenathe.litelights.render.startup.StartupTrace;
import com.thenathe.litelights.render.timing.AbTiming;
import com.thenathe.litelights.report.FrameTimes;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.Zone;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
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
    /** In blocks over the camera, where there are no clouds. */
    private static final float CLOUDS_OUT_OF_REACH = 1.0e9f;
    private static final boolean DEBUG_SHADOWS = "shadows".equals(System.getProperty("litelights.debug"));

    private final FrameState frame = new FrameState();
    private final CelestialLight celestial = new CelestialLight();
    private final WorldProjection projection = new WorldProjection();
    private final MaterialAtlas materials = new MaterialAtlas();
    private final Matrix4f viewRotation = new Matrix4f();
    /** Camera-relative to clip space as the level is drawn this frame, TAA's jitter included (CameraView). */
    private final Matrix4f drawViewProjection = new Matrix4f();
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f scratchViewProjection = new Matrix4f();
    private final Vector3f scratchRayDirection = new Vector3f();
    private final Vector3d previousCamera = new Vector3d();
    private final Vector3d camera = new Vector3d();
    private boolean hasPreviousFrame;

    private @Nullable FrameUniforms uniforms;
    private @Nullable UniformBinder binder;
    /** The blocks that grid rays are stepped through, or null on a device that can't have them. */
    private @Nullable BlockGrid grid;
    private boolean isGridWanted;
    /** Where shaders find the grid in this frame, 0 for nowhere. */
    private long gridAddress;
    private BlockGrid.@Nullable Frame gridFrame;
    private final ShadowMaskPass softShadows = new ShadowMaskPass();
    /**
     * {@code -Dlitelights.gridrays.test=norays} has every grid ray answer at once that its light is seen, and
     * {@code cubes} takes every block that isn't empty for a whole cube: against a usual run, the first tells what
     * all the rays cost and the second what the shapes and textures of blocks cost of that. Not for playing.
     */
    private static final int GRID_TEST_FLAGS = switch (System.getProperty("litelights.gridrays.test", "")) {
        case "norays" -> FrameFlags.TEST_NO_RAYS;
        case "cubes" -> FrameFlags.TEST_CUBES;
        default -> 0;
    };
    /** Last frame's blurred shadows, while this frame's level reads them. */
    private @Nullable GpuTextureView softShadowPicture;
    private final UnseenCasters unseenCasters = new UnseenCasters();
    private @Nullable ClientLevel level;
    private RenderSettings settings = RenderSettings.DEFAULTS;
    /** Whether the sun or moon casts shadows in this frame. */
    private boolean shadowsActive;
    /** The light that Realtime and Ray Traced add to what the sun reaches, and the rays that find out where that is if it has any. */
    private SunShadows.@Nullable AddedLight addedLight;
    /** Whether those rays answer as far as shadows reach, with no grid rays beyond them. */
    private boolean raysReplaceMaps;
    private boolean rowsMarkedReady;
    private boolean mobShadowsActive;
    private boolean looksOnlyChanges;

    private LiteLightsRenderer() {
    }

    public static LiteLightsRenderer get() {
        return INSTANCE;
    }

    /** Registers the events LiteLights' renderer listens to. Called from the client entrypoint. */
    public void registerEvents() {
        ClientChunkEvents.CHUNK_LOAD.register((chunkLevel, chunk) -> {
            FrameLog.add("n chunks", 1);
            if (grid != null) {
                WorkNames.run("Lightwork block grid", () -> grid.chunkLoaded(chunkLevel, chunk.getPos().x(), chunk.getPos().z()));
            }
        });
        LitePostChain.register(PostSlot.SHADOW_MASK, softShadows);
        ClientChunkEvents.CHUNK_UNLOAD.register((chunkLevel, chunk) -> {
            if (grid != null) {
                WorkNames.run("Lightwork block grid", () -> grid.chunkUnloaded(chunkLevel, chunk.getPos().x(), chunk.getPos().z()));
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
        grid = BlockGrid.create();
        GridRays.setClearRooms(this::clearAroundLamp);
        SharedSections.register();
        GridRays.setMoversAround(this::moversSeenFromLamp);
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
        if (grid != null) {
            grid.invalidateKinds();
        }
    }

    /** Blocks have other shapes than before, without their textures loading again. */
    public void onBlockModelsChanged() {
        if (grid != null) {
            grid.invalidateKinds();
        }
    }

    // --- Level change notifications (from ClientLevelMixin) ---

    public void onBlockChanged(BlockPos pos) {
        if (grid != null) {
            grid.markBlockDirty(pos.getX(), pos.getY(), pos.getZ());
            softShadows.blockChanged(pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /**
     * While on, sections marked dirty change only light or looks (a chunk's light switched on, the
     * visual snow redrawn), never blocks, so the block grid doesn't take them in again. Client thread.
     */
    public void setLooksOnlyChanges(boolean on) {
        looksOnlyChanges = on;
    }

    public void onSectionsDirty(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (grid == null || looksOnlyChanges) {
            return;
        }
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    grid.markSectionDirty(x, y, z);
                }
            }
        }
    }

    /** The player left the world (back to the title screen, or disconnected): drops the level and what the grid held of it. */
    public void onWorldLeft() {
        level = null;
        if (grid != null) {
            grid.setLevel(null);
        }
        if (binder != null) {
            binder.setSoftShadows(null);
        }
        hasPreviousFrame = false;
        softShadows.forget();
    }

    /** The graphics device is about to close, and the world is left: lets go of what {@link #createDeviceResources} made. */
    public void closeDeviceResources() {
        materials.close();
        if (grid != null) {
            grid.close();
            grid = null;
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

    /** First thing in every frame, before anything is drawn or uploaded (from GameRenderer.render). */
    public void frameStarting(GameRenderer gameRenderer) {
        FrameClock.frameStarted();
        ArrivalBudget.shared().frameStarted();
        FrameLog.frameStarting();
        Minecraft minecraft = Minecraft.getInstance();
        FrameTimes.get().frameStarting(System.nanoTime(), minecraft.level != null);
        HdrOutput.frameStarting(gameRenderer);
        StartupTrace.frameStarting();
        WorldScale.get().frameStarting();
        AbTiming.frameStarting();
        WorkNames.run("Lightwork", () -> ModuleEvents.FRAME_STARTING.invoker().onFrameStarting());
    }

    /**
     * Just before the level is drawn: the camera, projection and light for this frame are known and
     * no render pass is open.
     */
    public void beforeLevel(GameRenderer gameRenderer) {
        AbTiming.beforeLevel();
        if (uniforms != null && binder != null) {
            WorkNames.run("Lightwork", () -> setUpFrame(gameRenderer));
        }
    }

    private void setUpFrame(GameRenderer gameRenderer) {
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
            if (grid != null) {
                grid.setLevel(currentLevel);
            }
            materials.requestRebuild();
            // Last frame's camera and its blurred shadows mean nothing in the new level.
            hasPreviousFrame = false;
            softShadows.forget();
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
        // Grid rays are the only shadows there are: a device that can't have the grid has none.
        shadowsActive = shadowsShown && grid != null && RenderFeatureStatus.mayRun(RenderFeature.SHADOWS);
        SunShadows worldSun = shadowsActive ? sunOfWorldShaders() : null;
        raysReplaceMaps = worldSun != null && worldSun.replacesMaps();
        try (Zone ignored = WorkNames.zone("block grid")) {
            gridAddress = updateGrid(minecraft, currentLevel, partialTicks, shadowsActive);
        }
        if (gridAddress != 0L) {
            markRowsReady();
        }
        addedLight = shadowsActive && worldSun != null ? sunInFirstDraw(worldSun, sunAngle) : null;
        mobShadowsActive = settings.shadows().entityShadows() && shadowsActive && RenderFeatureStatus.mayRun(RenderFeature.MOB_SHADOWS);
        softShadowPicture = gridAddress != 0L && shadowsActive ? softShadows.picture() : null;
        fillFrame(gameRenderer, currentLevel, rain, thunder, cameraUnderwater);
        LiteRenderEvents.FRAME_UPDATE.invoker().onFrameUpdate(frame, settings);
        WorkNames.run("uniforms", () -> uniforms.update(frame));
        SunShadows.Rays rays = addedLight == null ? null : addedLight.rays();
        binder.setTracedAtlas(rays == null ? null : rays.blockAtlas());
        binder.setSoftShadows(softShadowPicture);
        StartupTrace.frameSetUpDone();
    }

    private static List<MoverBoxes.Body> moversAround(ClientLevel level, Vec3 position, float partialTicks, RenderSettings.Shadows shadows) {
        try (Zone ignored = WorkNames.zone("mobs near the camera")) {
            return Movers.collect(level, position, partialTicks, shadows.mobReach());
        }
    }

    /** How far shadows reach can go by how far land is drawn. */
    private static void followSurroundings(Minecraft minecraft) {
        if (ShadowReach.setRenderDistance(minecraft.options.getEffectiveRenderDistance())) {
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
            sunAngle, celestial.moonCastsShadows(), camera.x, camera.y, camera.z, shadows.landReach(), true));
        if (added != null && added.rays() != null) {
            TracedSunVariants.use(provider);
            if (raysReplaceMaps) {
                markRowsReady();
            }
        }
        return added;
    }

    private void markRowsReady() {
        if (!rowsMarkedReady) {
            rowsMarkedReady = true;
            RenderFeatureStatus.markReady("shadows", "mob_shadows", "underwater_shadows", "pixel_lock");
        }
    }

    /** While the game picks what it draws: starts looking for entities it leaves out whose shadow hardware rays would find. */
    public void beginUnseenCasters(Camera camera) {
        if (mobShadowsActive && sunHasRays()) {
            unseenCasters.begin(camera, celestial.shadowLightDirection(), settings.shadows().mobReach());
        } else {
            unseenCasters.begin(camera, null, 0.0);
        }
    }

    /** Whether the game should draw an entity that isn't in the picture, for its shadow. */
    public boolean wantsUnseen(Entity entity, Frustum frustum, float partialTick) {
        return unseenCasters.wants(entity, frustum, partialTick);
    }

    public void afterLevel(GameRenderer gameRenderer) {
        AbTiming.afterLevel();
        if (uniforms == null) {
            return;
        }
        StartupTrace.levelDrawn();
        WorkNames.run("Lightwork", () -> LiteRenderEvents.AFTER_LEVEL.invoker().afterLevel(gameRenderer.mainRenderTarget(), frame));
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
        frame.pixelLockFlags = pixelLockFlags(settings.pixelLock())
            | (softShadowPicture == null ? 0 : FrameFlags.REUSED_SHADOWS)
            | (HdrOutput.halfFloats() ? FrameFlags.LIGHT_ABOVE_WHITE : 0)
            | (softShadowPicture != null && softShadows.hasTracedMobs() ? FrameFlags.REUSED_MOB_SHADOWS : 0)
            | GRID_TEST_FLAGS;
        frame.featureValuesB.w = LandShading.leastShown();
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
        frame.jitter.set(projection.drawnAsideX(), projection.drawnAsideY(), frame.jitter.x, frame.jitter.y);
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
        frame.weather.set(rain, thunder, 0.0f, cloudsOverCamera());
    }

    /** How far up the clouds begin, as the cloud hook last gave it: the clouds are drawn after this is written. */
    private float cloudsOverCamera() {
        float base = CloudLightning.get().cloudBaseY();
        boolean hasClouds = settings.sky().clouds() != RenderSettings.CloudStyle.OFF && !Float.isNaN(base);
        return hasClouds ? (float) (base - camera.y) : CLOUDS_OUT_OF_REACH;
    }

    /** The light the shadows on screen were drawn with, which the sun itself may have left behind a little. */
    private Vector3f drawnLightDirection() {
        if (addedLight != null && addedLight.rays() != null) {
            return scratchRayDirection.set(addedLight.rays().toLight());
        }
        return celestial.shadowLightDirection();
    }

    private void fillShadowInfo() {
        RenderSettings.Shadows shadows = settings.shadows();
        frame.shadowParams.set(shadows.darkness(), ShadowDepth.forExtraDarkness(shadows.sunBrightness()), shadows.sunlightColour(), shadows.reach());
        if (addedLight == null) {
            frame.addedSun.zero();
            frame.tracedSun = 0L;
        } else {
            frame.addedSun.set(addedLight.color(), FrameFlags.addedSun(addedLight.onMobs(), addedLight.onGlass()));
            frame.tracedSun = addedLight.rays() == null ? 0L : addedLight.rays().address();
        }
        frame.sunHasOnlyRays = raysReplaceMaps && frame.tracedSun != 0L;
        frame.gridRays = gridAddress;
        frame.grid = gridFrame;
        frame.shadowMapInfo.set(1.0f, 1.0f, 1.0f, 1.0f);
        frame.shadowFade.set(1.0f, shadowsActive ? celestial.lightStrength() : 0.0f, 0.0f, 0.0f);
    }

    private int featureFlags(boolean cameraUnderwater) {
        RenderSettings.Shadows shadows = settings.shadows();
        int flags = 0;
        if (shadowsActive) {
            flags |= FrameFlags.FEATURE_SHADOWS;
            if (shadows.lightModel() == RenderSettings.LightModel.RELIT) {
                flags |= FrameFlags.FEATURE_ENHANCED_SHADOWS;
            }
        }
        if (mobShadowsActive) {
            flags |= FrameFlags.FEATURE_MOB_SHADOWS;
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

    /** A grid ray always starts in the middle of the texel under the pixel, so shadows have no switch for it. */
    private static int pixelLockFlags(RenderSettings.PixelLock lock) {
        int flags = FrameFlags.LOCK_SHADOWS;
        flags |= lock.sunbeams() ? FrameFlags.LOCK_LIGHT_RAYS : 0;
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

    // --- Diagnostics, read by the QA harness and the settings screen's footer ---

    /** QA: the light the shadows on screen were drawn with, whichever method they come from. */
    public Vector3f drawnLightDirectionForQa() {
        return new Vector3f(drawnLightDirection());
    }

    /**
     * Grid rays answer for the sun and moon and for every lamp, so the grid is kept wherever either casts shadows.
     * Returns where shaders find it, or 0.
     */
    private long updateGrid(Minecraft minecraft, @Nullable ClientLevel currentLevel, float partialTicks, boolean sunCasts) {
        gridFrame = null;
        isGridWanted = grid != null && currentLevel != null && (sunCasts || GridRays.wantedByLamps());
        if (!isGridWanted) {
            GridRays.setInUse(false);
            return 0L;
        }
        Vec3 position = new Vec3(camera.x, camera.y, camera.z);
        RenderSettings.Shadows shadows = settings.shadows();
        Vector3f toLight = drawnLightDirection();
        grid.setMovers(shadows.entityShadows() || shadows.entityShadowsByLamps()
            ? moversAround(currentLevel, position, partialTicks, shadows) : List.of(),
            shadows.entityShadows(), shadows.entityShadowsByLamps(), toLight.x, toLight.y, toLight.z);
        gridFrame = grid.update(camera.x, camera.y, camera.z, minecraft.options.getEffectiveRenderDistance());
        GridRays.setInUse(gridFrame != null);
        GridRays.setMovedMobs(grid.movedGroups());
        GridRays.setRefresh(softShadows.refreshOfLamps((int) Math.floor(camera.x), (int) Math.floor(camera.y), (int) Math.floor(camera.z)));
        sayTorchShadows();
        return gridFrame == null ? 0L : gridFrame.header();
    }

    /** How the player has the lamps' shadows, for the module that draws them. */
    public static void sayTorchShadows() {
        GridRays.setTorchShadows(new GridRays.TorchShadows(LiteLightsOptions.TORCH_SHADOW_RESOLUTION.get().halvings(),
            LiteLightsOptions.TORCH_SLOWER_TURNS.on(), LiteLightsOptions.TORCH_SHADOW_CULLING.get().lamps(),
            LiteLightsOptions.TORCH_MISC_OPTIMIZATIONS.on(), stepOfSoftTorchEdges(),
            LiteLightsOptions.SHARE_TORCH_SHADOWS.get().blocks(),
            LiteLightsOptions.TORCH_LIGHT_RESOLUTION.get() == LiteLightsOptions.TorchLightResolution.HALF,
            LiteLightsOptions.MOBS_SHARE_TORCH_RAYS.on(), LightOptions.FAST_TRACED_TORCHES.on()));
    }

    private static int stepOfSoftTorchEdges() {
        boolean softens = LiteLightsOptions.TORCH_SHADOW_EDGES.get() == LiteLightsOptions.ShadowEdges.BLUR;
        return softens ? Math.round(GridRays.TorchShadows.USUAL_SOFT_STEP * LiteLightsOptions.SHADOW_BLUR_REACH.value()) : 0;
    }

    /** The room around a lamp that its shader sends no shadow ray from: nothing in there can be in the light's way. */
    private GridRays.Movers moversSeenFromLamp(double x, double y, double z, boolean drawnPastBoxes) {
        MoverDirections.Seen seen = grid == null || gridFrame == null ? MoverDirections.EVERYWHERE : grid.moversSeenFrom(x, y, z, drawnPastBoxes);
        return new GridRays.Movers(seen.directions(), seen.nearest());
    }

    private int clearAroundLamp(int blockX, int blockY, int blockZ) {
        return grid == null || gridFrame == null ? 0 : grid.clearAroundLamp(blockX, blockY, blockZ);
    }

    public ShadowMaskPass softShadows() {
        return softShadows;
    }

    /** Whether the sun's shadows are read from the picture of last frame's rays in this frame. */
    public boolean shadowsSoftened() {
        return softShadowPicture != null;
    }

    /** What the block grid holds, or null without one. */
    public BlockGrid.@Nullable Stats gridStats() {
        return grid == null ? null : grid.stats();
    }

    /** Whether the blocks near the camera are where rays find them, for the loading screen to wait for: without them nothing casts a shadow. */
    public boolean isGridReady() {
        ClientLevel current = Minecraft.getInstance().level;
        if (grid == null || current == null) {
            return true;
        }
        // before its first frame nobody knows what a level asks for
        return current == level && (!isGridWanted || grid.isReadyAround(camera.x, camera.z));
    }

    /** Sections the block grid still has to take in, or -1 while it isn't in use. */
    public int gridSectionsWaiting() {
        return grid == null || gridAddress == 0L ? -1 : grid.stats().waiting();
    }

    public boolean shadowsActive() {
        return shadowsActive;
    }

    /** Whether the sun or moon has hardware rays this frame, with grid rays for what lies past them unless {@link #raysReplaceMaps}. */
    public boolean sunHasRays() {
        return addedLight != null && addedLight.rays() != null;
    }

    /** Whether hardware rays answer for the sun and moon as far as shadows reach. */
    public boolean raysReplaceMaps() {
        return raysReplaceMaps;
    }

    /**
     * Whether this frame has shadows of entities from the sun or moon (Shadows and Mob shadows on, with a sun or moon
     * to cast them).
     */
    public boolean drawsCreatureShadows() {
        return mobShadowsActive;
    }

    /**
     * How much of a real shadow grid rays give an entity, for vanilla's round one to give way to: none for what has no box
     * in the grid (items on the ground), out of the sky's reach (a cave, a closed room) or with the sun or moon at the
     * horizon, and all of it as soon as the shadow is clearly there. Past Mob shadow distance the round one is all there is.
     */
    private float creatureShadowStrength(EntityRenderState state) {
        if (!mobShadowsActive || !GridRays.boxes(state.entityType)) {
            return 0.0f;
        }
        float skyReach = Math.min((state.lightCoords >> 20 & 0xF) / 4.0f, 1.0f);
        float reach = settings.shadows().mobReach();
        // The end of the reach as the shader fades it (lite_mob_shadow).
        float inReach = Math.clamp((reach - (float) Math.sqrt(state.distanceToCameraSq)) * 16.0f / reach, 0.0f, 1.0f);
        return inReach * skyReach * Math.min(celestial.lightStrength() * settings.shadows().darkness() * 4.0f, 1.0f);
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
