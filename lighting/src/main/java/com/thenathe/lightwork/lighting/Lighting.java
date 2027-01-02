package com.thenathe.lightwork.lighting;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.engine.client.WorldOpening;
import com.thenathe.lightwork.engine.culling.FaceCulling;
import com.thenathe.lightwork.api.FrameLog;
import com.thenathe.lightwork.api.GpuSections;
import com.thenathe.lightwork.api.ModuleEvents;
import com.thenathe.lightwork.api.RoundShadows;
import com.thenathe.lightwork.api.LightReport;
import com.thenathe.lightwork.api.LightShafts;
import com.thenathe.lightwork.api.ReflectionRays;
import com.thenathe.lightwork.api.ShadowsInView;
import com.thenathe.lightwork.api.SunLight;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.api.WorldPipelines;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.air.SectionChange;
import com.thenathe.lightwork.lighting.ambient.AmbientLight;
import com.thenathe.lightwork.lighting.ambient.AmbientTerrain;
import com.thenathe.lightwork.lighting.ambient.EntityIllumination;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import com.thenathe.lightwork.lighting.render.BlockLightRenderer;
import com.thenathe.lightwork.lighting.render.CoveredSprite;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.EntityLayers;
import com.thenathe.lightwork.lighting.render.EntityMaterials;
import com.thenathe.lightwork.lighting.render.EntityShadowMaps;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.LightPipelines;
import com.thenathe.lightwork.lighting.render.LightReports;
import com.thenathe.lightwork.lighting.render.QuadIndices;
import com.thenathe.lightwork.lighting.render.SpriteScaling;
import com.thenathe.lightwork.lighting.render.SubtleLightRenderer;
import com.thenathe.lightwork.lighting.render.TranslucentDepth;
import com.thenathe.lightwork.lighting.render.VanillaEntityShadows;
import com.thenathe.lightwork.lighting.render.TracedLightShafts;
import com.thenathe.lightwork.lighting.render.TracedReflections;
import com.thenathe.lightwork.lighting.render.TracedSunShadows;
import com.thenathe.lightwork.lighting.render.WorldSunShadows;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.surface.SurfaceFiles;
import com.thenathe.lightwork.lighting.render.SunTint;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.ViewportProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.Vec3;
import com.thenathe.lightwork.lighting.debug.LightingDebugInfo;
import com.thenathe.lightwork.lighting.ext.RenderRegionExt;
import com.thenathe.lightwork.lighting.ext.SpriteContentsExt;
import com.thenathe.lightwork.lighting.mixin.atlas.AnimatedTextureAccessor;
import com.thenathe.lightwork.lighting.mixin.atlas.SpriteContentsAccessor;
import com.thenathe.lightwork.lighting.mixin.collection.RenderRegionAccessor;
import com.thenathe.lightwork.lighting.mixin.collection.SodiumWorldRendererAccessor;
import com.thenathe.lightwork.lighting.mixin.render.RenderSectionManagerAccessor;
import com.thenathe.lightwork.lighting.storage.BlockLightStorage;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.storage.SubtleLightStorage;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class Lighting implements ClientModInitializer {
    public static final String MOD_ID = "lightwork";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final Identifier transmissionAtlasLocation = id("textures/atlas/blocks/transmission.png");
    public static final Identifier transmissionAtlasId = id("blocks/transmission");
    public static final Identifier materialAtlasLocation = id("textures/atlas/blocks/material.png");
    public static final Identifier materialAtlasId = id("blocks/material");

    public static final KeyMapping debugReloadSelectedLight = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.lightwork.debug.reload_selected_light",
            InputConstants.KEY_F8,
            KeyMapping.Category.DEBUG
    ));

    public static final List<TerrainRenderPass> solidPasses = List.of(DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT);
    public static final List<TerrainRenderPass> translucentPasses = List.of(DefaultTerrainRenderPasses.TRANSLUCENT);

    public static int sectionsChangedThisFrame;
    private static int sectionsChangedLastFrame;
    public static int drawCallsThisFrame;

    public static final ResourceKey<DebugScreenEntry> debugInfo = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, id("info"));

    /** Only there while a frame is lit, so never on OpenGL (VulkanOnly), and nothing is drawn without it. */
    private static @Nullable LightFrame frame;
    /** What the camera sees of the shadows of this frame's entities. */
    private static final ShadowsInView view = new ShadowsInView();
    /** In blocks. With the sun low, those of mobs on a mountain get far. */
    private static final double SUN_SHADOW_LENGTH = 256.0;
    /** What the translucent half of this frame is drawn with, see {@link #beginTranslucent}. */
    private static @Nullable RenderPass translucentPass;
    /** Whether solid terrain got its light in this frame, where that waits for the lamps' shadow rays. */
    private static boolean terrainWasLit;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static int getSectionsChangedLastFrame() {
        return sectionsChangedLastFrame;
    }

    /** Null until a level is loaded. */
    public static @Nullable RenderSectionManager getSectionManager() {
        var renderer = (SodiumWorldRendererAccessor) SodiumWorldRenderer.instanceNullable();
        return renderer == null ? null : renderer.lightwork$renderSectionManager();
    }

    /** Same layout as the block atlas, but with what light passing through a block is multiplied by. */
    public static TextureAtlas getTransmissionAtlas() {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(transmissionAtlasId);
    }

    public static boolean isVisible(RenderSection section, @Nullable Viewport viewport) {
        var sectionManager = (RenderSectionManagerAccessor) getSectionManager();
        var tree = sectionManager == null ? null : sectionManager.lightwork$renderTree();

        return tree != null
                && !section.isInvisible()
                && (viewport == null || viewport.isBoxVisible(section.getCenterX(), section.getCenterY(), section.getCenterZ()))
                && tree.tree.isSectionPresent(section.getChunkX(), section.getChunkY(), section.getChunkZ());
    }

    public static SpriteContents copyWithName(SpriteContents contents, Identifier name) {
        var size = new FrameSize(contents.width(), contents.height());
        return copyWithImage(contents, name, size, ((SpriteContentsAccessor) contents).lightwork$originalImage());
    }

    /**
     * An overlay goes where the main sprite is, so it has to be as large. Overlays are drawn for the game's own textures, and
     * resource packs can have larger ones. Closes the old contents if it returns new ones.
     */
    public static SpriteContents scaledTo(SpriteContents contents, int width, int height) {
        if (contents.width() == width && contents.height() == height) {
            return contents;
        }

        NativeImage image = ((SpriteContentsAccessor) contents).lightwork$originalImage();
        NativeImage scaled = SpriteScaling.scale(image, contents.width(), contents.height(), width, height);
        SpriteContents copy = copyWithImage(contents, contents.name(), new FrameSize(width, height), scaled);
        contents.close();
        return copy;
    }

    /** The same sprite and animation with other pixels. */
    public static SpriteContents withImage(SpriteContents contents, NativeImage image) {
        return copyWithImage(contents, contents.name(), new FrameSize(contents.width(), contents.height()), image);
    }

    /** The same sprite as a single frame. */
    public static SpriteContents withoutAnimation(SpriteContents contents, NativeImage image) {
        return new SpriteContents(contents.name(), new FrameSize(contents.width(), contents.height()), image);
    }

    private static SpriteContents copyWithImage(SpriteContents contents, Identifier name, FrameSize size, NativeImage image) {
        var copy = new SpriteContents(name, size, image);
        var animation = ((SpriteContentsAccessor) contents).lightwork$animatedTexture();

        if (animation != null) {
            var accessor = (AnimatedTextureAccessor) animation;
            ((SpriteContentsExt) copy).lightwork$animatedTexture(AnimatedTextureAccessor.lightwork$init(
                    copy,
                    animation.frames,
                    accessor.lightwork$frameRowSize(),
                    accessor.lightwork$interpolateFrames()
            ));
        }

        return copy;
    }

    public static SpriteContents getMissingSpriteForOverlay(String overlayType, TextureAtlasSprite mainSprite, Identifier name) {
        SpriteContents contents = mainSprite.contents();

        return switch (overlayType) {
            case "transmission" -> copyWithName(contents, name);
            case "material" -> new SpriteContents(
                    name,
                    new FrameSize(contents.width(), contents.height()),
                    new NativeImage(contents.width(), contents.height(), true)
            );
            default -> throw new IllegalArgumentException(overlayType);
        };
    }

    private static BlockLightStorage blockLightStorage(RenderRegion region) {
        return ((RenderRegionExt) region).lightwork$getBlockLightStorage();
    }

    public static @Nullable RaytracedLight getBlockLightAt(BlockPos pos) {
        var sectionManager = getSectionManager();
        var region = sectionManager == null ? null : sectionManager.regions.getForChunk(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
        return region == null ? null : blockLightStorage(region).raytracedLights.get(new BlockLightStorage.Place(pos));
    }

    public static List<BlockLightStorage> allBlockLightStorages() {
        var sectionManager = getSectionManager();

        if (sectionManager == null) {
            return List.of();
        }

        var regions = sectionManager.regions.getLoadedRegions();
        var storages = new ArrayList<BlockLightStorage>(regions.size());

        for (RenderRegion region : regions) {
            storages.add(blockLightStorage(region));
        }

        return storages;
    }

    /** Looks through all sections that are there for lights again. */
    public static void updateLightsEverywhere() {
        var sectionManager = getSectionManager();

        if (sectionManager == null) {
            return;
        }

        for (RenderRegion region : sectionManager.regions.getLoadedRegions()) {
            for (RenderSection section : ((RenderRegionAccessor) region).lightwork$sections()) {
                // the others are looked through when they have their mesh
                if (section != null && section.isBuilt()) {
                    blockLightStorage(region).updateLights(section, null);
                }
            }
        }
    }

    public static void onSectionAdded(RenderSection section) {
        FrameLog.add("n sections added", 1);
        sectionsChangedThisFrame++;
        HiddenLight.onSectionAdded(section);
        // there is no mesh yet, but the lights have to know whose it will be
        updateLightsNear(section, SectionChange.NONE);
    }

    /** Before the section with the block in it is meshed again. */
    public static void onChangedByPlayer(RenderSectionManager sectionManager, int x, int y, int z) {
        RenderRegion region = sectionManager.regions.getForChunk(x, y, z);

        if (region != null) {
            ((RenderRegionExt) region).lightwork$getContents().markByPlayer(LocalSectionIndex.pack(x, y, z));
        }
    }

    /** When it has a new mesh, which is most often because its light changed. */
    public static void onSectionChanged(RenderSection section) {
        FrameLog.add("n sections meshed", 1);
        sectionsChangedThisFrame++;

        if (section.getRegion() == null) {
            return;
        }

        RenderRegionExt region = (RenderRegionExt) section.getRegion();
        region.lightwork$onGeometryChanged();
        region.lightwork$getBlockLightStorage().updateLights(section, region.lightwork$getContents().lampsOf(section.getSectionIndex()));
        SectionChange change = region.lightwork$getContents().takeChange(section.getSectionIndex());

        if (!change.isNone()) {
            updateLightsNear(section, change);
        }
    }

    /** Lights reach at most one section further than their own, so only regions that contain neighbours are looked at. */
    private static void updateLightsNear(RenderSection section, SectionChange change) {
        var sectionManager = getSectionManager();

        if (sectionManager == null) {
            return;
        }

        DynamicLights.onSectionChanged(section, change);

        // most often one region, and at most eight where a corner of the section is theirs as well
        for (int x = section.getChunkX() - 1 >> RenderRegion.REGION_WIDTH_SH; x <= section.getChunkX() + 1 >> RenderRegion.REGION_WIDTH_SH; x++) {
            for (int y = section.getChunkY() - 1 >> RenderRegion.REGION_HEIGHT_SH; y <= section.getChunkY() + 1 >> RenderRegion.REGION_HEIGHT_SH; y++) {
                for (int z = section.getChunkZ() - 1 >> RenderRegion.REGION_LENGTH_SH; z <= section.getChunkZ() + 1 >> RenderRegion.REGION_LENGTH_SH; z++) {
                    var region = sectionManager.regions.getForChunk(
                            x << RenderRegion.REGION_WIDTH_SH, y << RenderRegion.REGION_HEIGHT_SH, z << RenderRegion.REGION_LENGTH_SH);

                    if (region != null) {
                        blockLightStorage(region).updateNear(section, change);
                    }
                }
            }
        }
    }

    private static LightFrame createFrame(LevelRenderState state) {
        var camera = state.cameraRenderState;
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();

        return new LightFrame(
                new CameraTransform(camera.pos.x, camera.pos.y, camera.pos.z),
                ((ViewportProvider) camera.cullFrustum).sodium$createViewport(),
                camera.projectionMatrix.mul(camera.viewRotationMatrix, new Matrix4f()),
                target.width,
                target.height,
                state.gameTime,
                Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)
        );
    }

    private static void extractEntities(Camera from) {
        if (!LightingSettings.enabled) {
            return;
        }

        Vec3 camera = from.position();
        view.look(from.getViewRotationProjectionMatrix(new Matrix4f()), camera);

        int skyDistance = SkyLight.isRendered() || RayTracing.hasMobsInSun() ? LightingSettings.skyLightEntityShadowDistance : 0;
        int blockLightDistance = BlockLightRenderer.shines() ? LightingSettings.entityShadowDistance + RaytracedLight.MAX_LIGHT_RADIUS : 0;
        int litDistance = EntityIllumination.isActive() ? EntityIllumination.DISTANCE : 0;

        EntityGeometry.extract(
                camera,
                Math.max(skyDistance, blockLightDistance),
                litDistance,
                (box, isVisible) -> box.distanceToSqr(camera) <= skyDistance * skyDistance
                        && (isVisible || view.seesSunShadow(box, SkyLight.getLightDirection(), SUN_SHADOW_LENGTH))
                        || (isVisible ? BlockLightRenderer.reaches(box) : BlockLightRenderer.castsIntoView(box, view))
        );
    }

    /** Lets go of all that is worked out from the level again once it is needed. Does nothing if it already has. */
    private static void stop() {
        AmbientLight.stop();
        BlockLightRenderer.stop();
        DynamicLights.stop();
        EntityShadowMaps.close();
        EntityGeometry.stop();
        EntityLayers.close();
        SubtleLightRenderer.stop();
        SkyLight.stop();
        SurfaceShading.rest();
    }

    /** Everything that needs render passes of its own. */
    private static void prepare(LevelRenderState state) {
        frame = null;
        var sectionManager = getSectionManager();

        if (!LightingSettings.enabled || sectionManager == null) {
            stop();
            return;
        }

        LightFrame prepared = createFrame(state);

        // Stands in for any shadow map a light doesn't have, and can't be made once the frame's render pass is open.
        ShadowMap.getEmpty();
        WorkNames.run("mob shapes", EntityGeometry::build);
        WorkNames.run("mob layers", () -> EntityLayers.prepare(prepared));
        WorkNames.run("moving lights", () -> DynamicLights.update(prepared));
        WorkNames.run("lamps", () -> BlockLightRenderer.prepare(prepared));

        if (LightingSettings.subtleLightsEnabled) {
            WorkNames.run("subtle lights", () -> SubtleLightRenderer.prepare(prepared, sectionManager));
        }

        WorkNames.run("sun", () -> SkyLight.prepare(prepared));
        WorkNames.run("surface shading", SurfaceShading::prepare);
        CoveredSprite.prepare();
        WorkNames.run("smooth and bounced light", () -> AmbientLight.prepare(prepared, sectionManager));
        QuadIndices.upload();
        // only once all of it worked
        frame = prepared;
    }

    private static void bindSodiumUniforms(RenderPass pass) {
        var uniforms = ((SodiumWorldRendererAccessor) SodiumWorldRenderer.instance()).lightwork$uniformBufferManager();

        pass.setUniform("u_Globals", uniforms.getUniformBuffer());
        pass.setUniform("u_SectionTimeInfo", uniforms.getSectionTimeInfo());
    }

    /** Under a name of its own in the game's profiler chart, as the next one is. */
    private static void lightTerrain(RenderPass pass, boolean translucent) {
        WorkNames.run("Lightwork light", () -> renderTerrain(pass, translucent));
    }

    private static void lightEntities(RenderPass pass, boolean translucent) {
        WorkNames.run("Lightwork light", () -> renderEntities(pass, translucent));
    }

    /** Lights the terrain that was just drawn. */
    private static void renderTerrain(RenderPass pass, boolean translucent) {
        if (frame == null || translucent && !LightingSettings.translucentLightEnabled) {
            return;
        }

        bindSodiumUniforms(pass);
        GpuSections.push(translucent ? "light of lamps on water and glass" : "light of lamps on land");
        BlockLightRenderer.render(pass, frame, translucent);

        if (LightingSettings.subtleLightsEnabled) {
            SubtleLightRenderer.render(pass, frame, translucent);
        }

        GpuSections.pop();
        GpuSections.push("light of the sun by itself");
        SkyLight.render(pass, frame, translucent);
        GpuSections.pop();
    }

    /**
     * Whether solid terrain is lit in a pass of its own once the whole solid world is drawn, and not right after the
     * terrain: the shadow rays of the lamps are sent from the depth of the world first, which no render pass may be
     * open for.
     */
    private static boolean waitsForLampRays() {
        return frame != null && !terrainWasLit && BlockLightRenderer.waitsForLampRays();
    }

    /**
     * What {@link #renderTerrain} does right after the solid terrain otherwise. By now mobs and block entities are
     * drawn too, which changes nothing for the terrain: light only goes where the terrain itself is still seen.
     */
    private static void renderTerrainAfterLampRays(RenderTarget target) {
        terrainWasLit = true;

        try {
            BlockLightRenderer.sendLampRays(target, frame);

            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Light on solid terrain",
                    RenderPassLayouts.COLOR_DEPTH,
                    target.getColorTextureView(),
                    Optional.empty(),
                    target.getDepthTextureView(),
                    OptionalDouble.empty()
            )) {
                RenderSystem.bindDefaultUniforms(pass);
                renderTerrain(pass, false);

                if (BlockLightRenderer.mobsWaitForLampRays()) {
                    renderEntities(pass, false);
                }
            }
        } catch (RuntimeException problem) {
            LOGGER.error("(Lightwork lighting) Solid terrain could not be lit after the lamps' shadow rays", problem);
        }
    }

    private static void renderEntities(RenderPass pass, boolean translucent) {
        if (frame == null) {
            return;
        }

        bindSodiumUniforms(pass);
        GpuSections.push("light of lamps on mobs");
        BlockLightRenderer.renderEntities(pass, frame, translucent);
        GpuSections.pop();
        GpuSections.push("light of the sun by itself");
        SkyLight.renderEntities(pass, frame, translucent);
        GpuSections.pop();
        GpuSections.push("bounced light on mobs");
        EntityIllumination.render(pass, translucent);
        GpuSections.pop();
    }

    /**
     * With improved transparency the game blends all translucent surfaces at once and never writes their depth, so there is
     * no point in between where they could be lit one after the other. The nearest of them are lit afterwards instead.
     */
    public static void renderAfterImprovedTransparency(RenderTarget target, GpuTextureView waterMask) {
        if (frame != null) {
            try (var ignored = WorkNames.zone("Lightwork light"); var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Light on translucent surfaces",
                    RenderPassLayouts.COLOR_DEPTH,
                    target.getColorTextureView(),
                    Optional.empty(),
                    target.getDepthTextureView(),
                    OptionalDouble.empty()
            )) {
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("WaterMaskSampler", waterMask, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                bindSodiumUniforms(pass);
                TranslucentDepth.render(pass, frame);
                renderTerrain(pass, true);
                renderEntities(pass, true);
            }
        }

        endFrame();
    }

    /**
     * Fabric's events keep handing out the pass that the frame began with. Another mod may have closed that one before the
     * translucent half to copy the scene, as Lightwork does, so this goes by the pass that the game itself draws with.
     */
    public static void beginTranslucent(RenderPass pass) {
        translucentPass = pass;
    }

    private static RenderPass translucentPassOr(RenderPass pass) {
        return translucentPass == null ? pass : translucentPass;
    }

    private static void endFrame() {
        if (waitsForLampRays()) {
            // nobody split the frame before its translucent half, so the terrain is still dark
            LOGGER.error("(Lightwork lighting) Solid terrain never got its turn after the lamps' shadow rays, the lamps' own shaders send them from now on");
            BlockLightRenderer.giveUpLampRays();
        }

        EntityGeometry.endFrame();
        frame = null;
        terrainWasLit = false;
        translucentPass = null;
    }

    @Override
    public void onInitializeClient() {
        Registry.register(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY, debugInfo, LightingDebugInfo.INSTANCE);

        registerRenderEvents();
        RoundShadows.giveWayTo(new VanillaEntityShadows());
        SunLight.offer(new WorldSunShadows());
        SunLight.offer(new TracedSunShadows());
        LightShafts.offer(new TracedLightShafts());
        ReflectionRays.offer(new TracedReflections());
        LightReport.offer(LightReports::read);
        WorldPipelines.expect(LightPipelines::usualOnes);
        WorldPipelines.expectInOwnPass(LightPipelines::usualOnesOverTheScreen);
        FaceCulling.keepBeside(state -> BlockLightType.Raytraced.registry.containsKey(state));

        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }

            LightingDebugInfo.handleInput();

            // no frames are prepared in the menu, and the level that was left can't be freed as long as something holds it
            if (minecraft.level == null) {
                stop();
            } else {
                WorkNames.run("Lightwork light", () -> {
                    DynamicLights.tick(minecraft);
                    BlockLightInfoLoader.followShadowRows();
                });
            }
        });

        ModuleEvents.FRAME_STARTING.register(() -> WorkNames.run("Lightwork block surfaces", SurfaceShading::follow));
        ModuleEvents.WORLD_LEFT.register(SurfaceShading::worldLeft);
        WorldOpening.expect("block surfaces", SurfaceShading::isReady);

        // not when the game begins to stop, as it only leaves the world after that
        ModuleEvents.DEVICE_CLOSING.register(() -> {
            DynamicLights.stop();
            BlockLightRenderer.close();
            SkyLight.getShadows().close();
            EntityGeometry.close();
            EntityLayers.close();
            SubtleLightRenderer.close();
            AmbientLight.stop();
            SurfaceShading.close();
            CoveredSprite.close();
        });

        // also called on the server's thread in singleplayer
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (!VulkanOnly.switchedOff()) {
                SurfaceShading.tagsLoaded();
                Minecraft.getInstance().execute(BlockLightInfoLoader::onTagsLoaded);
            }
        });

        RayTracing.init();

        registerReloadListeners();
    }

    private static void registerRenderEvents() {
        LevelRenderEvents.END_EXTRACTION.register(context -> {
            if (!VulkanOnly.switchedOff()) {
                WorkNames.run("Lightwork mob shapes", () -> extractEntities(context.camera()));
            }
        });
        LevelRenderEvents.BEFORE_RENDER_PASS.register(context -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }

            drawCallsThisFrame = 0;
            WorkNames.run("Lightwork light", () -> prepare(context.levelState()));
        });
        LevelRenderEvents.AFTER_OPAQUE_TERRAIN.register(context -> {
            if (!waitsForLampRays()) {
                lightTerrain(context.renderPass(), false);
            }
        });
        ModuleEvents.BEFORE_TRANSLUCENTS.register(new ModuleEvents.BeforeTranslucents() {
            @Override
            public boolean wantsPassBeforeTranslucents() {
                return waitsForLampRays();
            }

            @Override
            public void beforeTranslucents(RenderTarget mainTarget) {
                if (waitsForLampRays()) {
                    WorkNames.run("Lightwork light", () -> renderTerrainAfterLampRays(mainTarget));
                }
            }
        });
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context -> {
            if (!waitsForLampRays() || !BlockLightRenderer.mobsWaitForLampRays()) {
                lightEntities(context.renderPass(), false);
            }
        });
        LevelRenderEvents.AFTER_TRANSLUCENT_FEATURES.register(context -> {
            if (context.oitStage() == null) {
                lightEntities(translucentPassOr(context.renderPass()), true);
            }
        });
        LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(context -> {
            if (context.oitStage() == null) {
                lightTerrain(translucentPassOr(context.renderPass()), true);
            }
        });
        LevelRenderEvents.AFTER_RENDER_PASS.register(context -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }

            // otherwise the frame goes on in renderAfterImprovedTransparency
            if (!Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
                endFrame();
            }

            sectionsChangedLastFrame = sectionsChangedThisFrame;
            sectionsChangedThisFrame = 0;
        });
    }

    private static void registerReloadListeners() {
        var resources = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        Identifier retryShaders = id("retry_shaders");

        resources.registerReloadListener(id("block_lights"), onVulkan(BlockLightInfoLoader.INSTANCE));
        resources.registerReloadListener(id("sky_lights"), onVulkan(SkyLightInfoLoader.INSTANCE));
        resources.registerReloadListener(id("entity_materials"), onVulkan(EntityMaterials.INSTANCE));
        resources.registerReloadListener(id("surfaces"), onVulkan(new SurfaceFiles()));
        resources.registerReloadListener(retryShaders, onVulkan(manager -> {
            LightPipelines.retry();
            EntityGeometry.retry();
            AmbientTerrain.retry();
            SurfaceShading.retry();
            SunTint.retry();
        }));
        resources.addListenerOrdering(ResourceReloaderKeys.Client.SHADERS, retryShaders);
    }

    /** The listener itself, except on other backends, where nothing would use what it reads. */
    private static ResourceManagerReloadListener onVulkan(ResourceManagerReloadListener listener) {
        return manager -> {
            if (!VulkanOnly.switchedOff()) {
                listener.onResourceManagerReload(manager);
            }
        };
    }
}
