package com.thenathe.lightwork.lighting.surface;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.lightwork.api.LightReport;
import com.thenathe.lightwork.api.LightSettings.PartState;
import com.thenathe.lightwork.api.SkyReflections;
import com.thenathe.lightwork.engine.client.LateModels;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.SurfaceDepth;
import com.thenathe.lightwork.lighting.ambient.AmbientTerrain;
import com.thenathe.lightwork.lighting.ambient.TerrainShader;
import com.thenathe.lightwork.lighting.surface.SurfaceDrawing.KnownBlocks;
import com.thenathe.lightwork.lighting.surface.SurfaceDrawing.Look;
import com.thenathe.lightwork.lighting.surface.SurfaceDrawing.Source;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * Faux PBR and the relief of textures: raking light, bumps and depth. All are part of the passes that already draw block and
 * sky light on terrain, as variants of their shaders with what is in {@code surface_shading.glsl}. Depth also changes what
 * the pass that draws the terrain itself shows, see {@link AmbientTerrain}. With all of them off the shaders are the same as
 * without them, and nothing is kept in memory.
 */
public final class SurfaceShading {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int UNIFORM_BYTES = 80;
    private static final int DEPTH_UNIFORM_BYTES = 16;
    /** With where the camera is among the {@link ReliefBlocks}, and those. */
    private static final int EDGES_HEAD_BYTES = 32;
    /** How deep textures are at most, in blocks, at a strength of 1. */
    private static final float DEPTH = 1.0F / 16.0F;
    /** How much of a light its shadows inside the relief keep out. All of it would make every joint a black line. */
    private static final float DEPTH_SHADOW = 0.5F;
    /** The surfaces are only worked out again once the player has let go of the slider. */
    private static final long SLIDER_DELAY = 300_000_000L;
    /**
     * What is sent to the graphics card in a frame: little enough not to be felt while somebody plays, and more of it behind a
     * loading screen, which nothing moves on.
     */
    private static final long UPLOAD_BYTES = 8L << 20;
    private static final long UPLOAD_BYTES_LOADING = 48L << 20;
    /** Larger ones aren't kept between worlds. Enough for a block atlas of 4096 by 4096 with depth. */
    private static final long MOST_BYTES_KEPT = 256L << 20;
    private static final String SHINE_DEFINE = "FAUX_PBR";
    private static final String RAKING_DEFINE = "RAKING_LIGHT";
    private static final String BUMPS_DEFINE = "BUMPS";
    public static final String DEPTH_DEFINE = "SURFACE_DEPTH";
    private static final String EDGES_DEFINE = "RELIEF_EDGES";

    private static final BindGroupLayout BIND_GROUP_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_SurfaceShading", UniformType.UNIFORM_BUFFER)
            .withUniform("u_SurfaceTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /** What {@code relief.glsl} reads. */
    public static final BindGroupLayout DEPTH_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_Relief", UniformType.UNIFORM_BUFFER)
            .withUniform("u_ReliefTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    private static final ByteBuffer UNIFORM_DATA = MemoryUtil.memAlloc(UNIFORM_BYTES);
    private static final ByteBuffer BLOCK_DATA = MemoryUtil.memAlloc(ReliefBlocks.BYTES);
    private static GpuBuffer uniforms;
    private static GpuBuffer depthUniforms;
    /** Null unless relief goes around the edges of blocks. */
    private static ReliefBlocks reliefBlocks;
    /** What is drawn with. As long as {@link #shown} is null, that is {@link SurfaceAtlas#plain} or nothing. */
    private static SurfaceAtlas atlas;
    private static Shown shown;

    private static SurfaceDrawing drawing;
    /** What {@link #drawing} has found out, on its way to the graphics card. */
    private static SurfaceAtlas nextAtlas;

    /** Goes up on the server's thread as well. Blocks can be made of something else each time. */
    private static final AtomicInteger TAGS_LOADED = new AtomicInteger();
    private static int tagsSeen;
    /** Whether there was a sign of a world since the last one was left. */
    private static boolean isWorldComing;

    private static Look wantedLook;
    private static long lookChanged;

    private static boolean isBroken;
    private static boolean isDepthBroken;
    private static boolean areEdgesBroken;
    private static boolean isTerrainBroken;
    private static boolean hasSkySheen;

    private SurfaceShading() {
    }

    /** What the atlas was made from. {@code tags} is how often they had been loaded. */
    private record Shown(Source source, Look look, KnownBlocks blocks, int tags) {
    }

    /** Whether surfaces reflect the sky at the moment, which doesn't need the sun or the moon to shine. */
    public static boolean hasSkySheen() {
        return hasSkySheen;
    }

    private static boolean isShiny() {
        return LightingSettings.fauxPbrEnabled && atlas != null;
    }

    /** Glass and water have no relief. */
    private static boolean isRaked(boolean translucent) {
        return LightingSettings.rakingLightEnabled && atlas != null && !translucent;
    }

    private static boolean isBumpy(boolean translucent) {
        return LightingSettings.surfaceDepth == SurfaceDepth.BUMPS && atlas != null && !translucent;
    }

    private static boolean wantsDepth() {
        // lights have to fall on the same picture that the terrain shows
        return LightingSettings.surfaceDepth == SurfaceDepth.PARALLAX && !isDepthBroken && !AmbientTerrain.isUnavailable();
    }

    /** Whether a texture that can be looked through has depth. */
    public static boolean hasReliefInHoles() {
        return atlas != null && atlas.hasReliefInHoles();
    }

    /** Whether textures have depth in this frame. */
    public static boolean hasDepth() {
        return atlas != null && atlas.depthView() != null && wantsDepth();
    }

    /** Whether grooves go on around the edges of blocks in this frame. */
    public static boolean hasEdges() {
        return hasDepth() && reliefBlocks != null;
    }

    private static boolean hasDepth(boolean translucent) {
        return hasDepth() && !translucent;
    }

    /** For the debug screen, what of it solid terrain has in this frame. */
    public static LightReport.Surfaces report() {
        return new LightReport.Surfaces(isShiny(), isRaked(false), isBumpy(false), hasDepth(), hasEdges());
    }

    /** For the rows of the settings, as are the next two. Simple shine isn't drawn here. */
    public static PartState shineState() {
        return LightingSettings.fauxPbrEnabled && isBroken ? failed("shine") : PartState.READY;
    }

    public static PartState reliefState() {
        boolean wantsAny = LightingSettings.rakingLightEnabled || LightingSettings.surfaceDepth != SurfaceDepth.OFF;

        if (wantsAny && isBroken) {
            return failed("relief");
        }

        if (LightingSettings.surfaceDepth != SurfaceDepth.PARALLAX) {
            return PartState.READY;
        }

        Component reason = TerrainShader.unavailableReason();
        return reason != null ? new PartState.NotWorking(reason.getString()) : isDepthBroken ? failed("depth") : PartState.READY;
    }

    public static PartState edgesState() {
        return LightingSettings.surfaceDepthEdges && areEdgesBroken ? failed("edges") : PartState.READY;
    }

    private static PartState failed(String part) {
        return new PartState.Failed("lightwork.lighting.surfaces.failed." + part, SurfaceShading::retry);
    }

    /** Whether lights also darken what is there, so that it matters which one comes first. */
    public static boolean hasRelief(boolean translucent) {
        return isBumpy(translucent) || isRaked(translucent) || hasDepth(translucent);
    }

    /** Tells apart the pipelines for each combination, empty if all are off. */
    public static String variant(boolean translucent) {
        var variant = new StringBuilder();

        if (isShiny()) {
            variant.append("_faux_pbr");
        }

        if (isBumpy(translucent)) {
            variant.append("_bumps");
        } else if (isRaked(translucent)) {
            variant.append("_raking_light");
        }

        return variant.append(depthVariant(translucent)).toString();
    }

    /** The same for passes that only have to show the right texel. */
    public static String depthVariant(boolean translucent) {
        if (!hasDepth(translucent)) {
            return "";
        }

        return hasEdges() ? "_depth_edges" : "_depth";
    }

    /** What a shader with depth needs besides its define. */
    public static void configureEdges(Collection<String> flags) {
        if (hasEdges()) {
            flags.add(EDGES_DEFINE);
        }
    }

    /**
     * What land has to do itself in Realtime, where the sun's light is added while it is drawn. Empty if there is nothing, or
     * the light isn't added there. Depth isn't in it, which land always does itself.
     */
    public static String terrainVariant() {
        if (atlas == null || isTerrainBroken || !SkyLight.isAddedByTerrain()) {
            return "";
        }

        String variant = variant(false);
        return variant.substring(0, variant.length() - depthVariant(false).length());
    }

    /** What the shader of that land needs. */
    public static void configureTerrain(Collection<String> flags, Collection<BindGroupLayout> layouts) {
        if (isShiny()) {
            flags.add(SHINE_DEFINE);
        }

        if (isBumpy(false)) {
            flags.add(BUMPS_DEFINE);
        } else if (isRaked(false)) {
            flags.add(RAKING_DEFINE);
        }

        layouts.add(BIND_GROUP_LAYOUT);
    }

    /**
     * Has to come after the pipeline's blending is set. Relief also makes hollows darker than the game draws them, which
     * needs the alpha of the shader's output as a factor for the colour that is there.
     */
    public static void configure(RenderPipeline.Builder pipeline, boolean translucent, BlendFactor lightFactor) {
        boolean isShiny = isShiny();
        boolean isBumpy = isBumpy(translucent);
        boolean isRaked = isRaked(translucent) && !isBumpy;
        boolean hasRelief = hasRelief(translucent);

        if (isShiny) {
            pipeline.withShaderDefine(SHINE_DEFINE);
        }

        if (isRaked) {
            pipeline.withShaderDefine(RAKING_DEFINE);
        }

        if (isBumpy) {
            pipeline.withShaderDefine(BUMPS_DEFINE);
        }

        if (hasRelief) {
            pipeline.withColorTargetState(new ColorTargetState(new BlendFunction(lightFactor, BlendFactor.SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE)));
        }

        if (isShiny || hasRelief) {
            pipeline.withBindGroupLayout(BIND_GROUP_LAYOUT);
        }

        configureDepth(pipeline, translucent);
    }

    public static void configureDepth(RenderPipeline.Builder pipeline, boolean translucent) {
        if (hasDepth(translucent)) {
            pipeline.withShaderDefine(DEPTH_DEFINE);

            if (hasEdges()) {
                pipeline.withShaderDefine(EDGES_DEFINE);
            }

            pipeline.withBindGroupLayout(DEPTH_LAYOUT);
        }
    }

    public static boolean isUsedBy(RenderPipeline pipeline) {
        var flags = pipeline.getShaderDefines().flags();
        return flags.contains(SHINE_DEFINE) || flags.contains(RAKING_DEFINE) || flags.contains(BUMPS_DEFINE) || flags.contains(DEPTH_DEFINE);
    }

    /** When a driver rejects one of the shaders. Lights are drawn without them from the next frame on. */
    public static void giveUp() {
        if (!isBroken) {
            isBroken = true;
            LOGGER.error("(Lightwork lighting) Faux PBR and the relief of textures are not available on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** When terrain can't be drawn with depth. The other effects don't need it, and without edges it may work. */
    public static void giveUpDepth() {
        if (hasEdges()) {
            areEdgesBroken = true;
            reliefBlocks = null;
            LOGGER.error("(Lightwork lighting) The relief of textures ends at the edges of blocks on {}", RenderSystem.getDevice().getDeviceInfo().name());
            return;
        }

        if (!isDepthBroken) {
            isDepthBroken = true;
            LOGGER.error("(Lightwork lighting) Textures can't have depth on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** When land can't be drawn with the sun on its textures. The sky's reflection is then added by a pass of its own again. */
    public static void giveUpTerrain() {
        if (!isTerrainBroken) {
            isTerrainBroken = true;
            LOGGER.error("(Lightwork lighting) Textures can't have side light and highlights of the sun in Grid with sunlight on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    public static void retry() {
        isBroken = false;
        isTerrainBroken = false;
        isDepthBroken = false;
        areEdgesBroken = false;
    }

    private static boolean isWanted() {
        boolean isUsed = LightingSettings.fauxPbrEnabled || LightingSettings.rakingLightEnabled || LightingSettings.surfaceDepth != SurfaceDepth.OFF;
        return LightingSettings.enabled && isUsed && !isBroken;
    }

    /** For everything that happens outside of render passes. Called after {@link SkyLight#prepare}. */
    public static void prepare() {
        if (!isWanted()) {
            close();
            return;
        }

        if (shown == null && (atlas == null || (atlas.depthView() != null) != wantsDepth())) {
            showPlain();
        }

        writeUniforms();
    }

    private static void showPlain() {
        if (atlas != null) {
            atlas.close();
        }

        atlas = SurfaceAtlas.plain(wantsDepth());
        shown = null;
    }

    /** Tags came with a world, or were loaded again. They say what blocks are made of. */
    public static void tagsLoaded() {
        TAGS_LOADED.incrementAndGet();
    }

    /** Before the images of an atlas are closed. */
    public static void spritesClosing(Identifier location) {
        if (!location.equals(TextureAtlas.LOCATION_BLOCKS) && !location.equals(Lighting.materialAtlasLocation)) {
            return;
        }

        dropDrawing();

        // between worlds nobody looks whether the kept ones still fit, and with other packs they never will again
        if (Minecraft.getInstance().level == null) {
            closeAtlas();
        }
    }

    /**
     * Sees to it that there are surfaces, from the first sign of a world on. Called at the start of every frame, also of those
     * that show a loading screen.
     */
    public static void follow() {
        if (!isWanted()) {
            close();
            return;
        }

        int tags = TAGS_LOADED.get();
        isWorldComing |= tags != tagsSeen;
        tagsSeen = tags;
        boolean isInWorld = Minecraft.getInstance().level != null;

        // the title goes without them, and they aren't worth waiting for the models
        if (!isInWorld && !isWorldComing || LateModels.areLoading()) {
            return;
        }

        Source source = Source.current();

        if (shown != null && !shown.source.isSame(source)) {
            // the textures are at other places now
            showPlain();
        }

        // what isn't kept isn't worked out ahead either: the world may not come
        if (!isInWorld && !isKept(source)) {
            return;
        }

        Look look = look();

        if (drawing != null && !drawing.isOf(source, look, tags)) {
            dropDrawing();
        }

        if (drawing != null) {
            takeDrawing(source, look, tags);
        } else if (shown == null || !shown.look.equals(look) || shown.tags != tags) {
            boolean isSame = shown != null && shown.look.equals(look);
            drawing = new SurfaceDrawing(source, look, tags, isSame ? shown.blocks : null);
        }
    }

    private static void takeDrawing(Source source, Look look, int tags) {
        if (!drawing.isFinished()) {
            return;
        }

        SurfaceDrawing.Result result;

        try {
            result = drawing.result();
        } catch (CompletionException problem) {
            LOGGER.error("(Lightwork lighting) The surfaces of blocks could not be worked out", problem.getCause());
            isBroken = true;
            close();
            return;
        }

        if (result.texels() != null) {
            if (nextAtlas == null) {
                nextAtlas = new SurfaceAtlas(result.texels());
            }

            if (!nextAtlas.upload(Minecraft.getInstance().gui.screen() instanceof LevelLoadingScreen ? UPLOAD_BYTES_LOADING : UPLOAD_BYTES)) {
                return;
            }

            if (atlas != null) {
                atlas.close();
            }

            atlas = nextAtlas;
            nextAtlas = null;
            LOGGER.info("(Lightwork lighting) Worked out the surfaces of all blocks in {} ms, beside the frames", drawing.milliseconds());
        } else {
            LOGGER.info("(Lightwork lighting) The surfaces of all blocks are still the same");
        }

        shown = new Shown(source, look, result.blocks(), tags);
        drawing = null;
    }

    private static void dropDrawing() {
        if (drawing != null) {
            drawing.cancel();
            drawing = null;
        }

        if (nextAtlas != null) {
            nextAtlas.close();
            nextAtlas = null;
        }
    }

    /** Whether they are all there, or won't be. */
    public static boolean isReady() {
        return !isWanted() || drawing == null && shown != null && shown.tags == TAGS_LOADED.get();
    }

    private static boolean isKept(Source source) {
        GpuTexture texture = source.texture().texture();
        return SurfaceAtlas.bytes(texture.getWidth(0), texture.getHeight(0), wantsDepth()) <= MOST_BYTES_KEPT;
    }

    /** How much of the slopes comes from shapes. Without any relief shiny surfaces keep the texture's own grain. */
    private static float chosenSoftness() {
        if (LightingSettings.rakingLightEnabled && LightingSettings.surfaceDepth != SurfaceDepth.BUMPS) {
            return LightingSettings.rakingLightSoftness;
        }

        return LightingSettings.surfaceDepth == SurfaceDepth.OFF ? 0.0F : 1.0F;
    }

    private static Look chosenLook() {
        return new Look(chosenSoftness(), Map.copyOf(LightingSettings.reliefOfKind), Map.copyOf(LightingSettings.roughnessOfKind), wantsDepth());
    }

    /** What is shown at the moment, for as long as somebody moves a slider. */
    private static Look look() {
        Look look = chosenLook();

        if (shown == null || look.equals(shown.look)) {
            return look;
        }

        if (!look.equals(wantedLook)) {
            wantedLook = look;
            lookChanged = System.nanoTime();
        }

        return System.nanoTime() - lookChanged < SLIDER_DELAY ? shown.look : look;
    }

    private static void writeUniforms() {
        var level = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState;
        var sky = level.skyRenderState;
        var camera = level.cameraRenderState;
        var skyColor = sky.skyColor;
        var glow = sky.sunriseAndSunsetColor;
        // The game only fills in the sky's colours where there is an overworld sky, and not before the
        // first frame of a world has been extracted.
        boolean isUnderSky = sky.skybox == DimensionType.Skybox.OVERWORLD
                && skyColor != null
                && glow != null
                && (camera.fogType == FogType.NONE || camera.fogType == FogType.ATMOSPHERIC);
        hasSkySheen = isShiny() && isUnderSky;

        if (uniforms == null) {
            uniforms = RenderSystem.getDevice().createBuffer(
                    () -> "Surface shading",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_BYTES
            );
        }

        var horizon = camera.fogData.color;
        var light = SkyLight.getLightDirection();

        UNIFORM_DATA.clear();
        putVec4(LightingSettings.fauxPbrStrength, LightingSettings.rakingLightStrength, 0.0F, 0.0F);
        if (isUnderSky) {
            putVec4(skyColor.x(), skyColor.y(), skyColor.z(), 1.0F);
            putVec4(horizon.x, horizon.y, horizon.z, 0.0F);
            putVec4(glow.x(), glow.y(), glow.z(), Math.clamp(glow.w(), 0.0F, 1.0F));
        } else {
            putVec4(0.0F, 0.0F, 0.0F, 0.0F);
            putVec4(horizon.x, horizon.y, horizon.z, 0.0F);
            putVec4(0.0F, 0.0F, 0.0F, 0.0F);
        }
        putVec4(light.x, light.y, light.z, 0.0F);
        SkyReflections.show(hasSkySheen
                ? new SkyReflections(
                        LightingSettings.fauxPbrStrength,
                        new Vector3f(skyColor.x(), skyColor.y(), skyColor.z()),
                        new Vector3f(horizon.x, horizon.y, horizon.z),
                        new Vector4f(glow.x(), glow.y(), glow.z(), Math.clamp(glow.w(), 0.0F, 1.0F)),
                        new Vector3f(SkyLight.getLightColor()))
                : SkyReflections.NONE);
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), UNIFORM_DATA.flip());

        if (hasDepth()) {
            writeDepthUniforms();
        }
    }

    private static void writeDepthUniforms() {
        var level = Minecraft.getInstance().level;
        boolean withEdges = LightingSettings.surfaceDepthEdges && !areEdgesBroken && level != null;

        if (depthUniforms != null && withEdges != (reliefBlocks != null)) {
            depthUniforms.close();
            depthUniforms = null;
        }

        boolean isNew = depthUniforms == null;

        if (isNew) {
            reliefBlocks = withEdges ? new ReliefBlocks() : null;
            depthUniforms = RenderSystem.getDevice().createBuffer(
                    () -> "Surface depth",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    withEdges ? EDGES_HEAD_BYTES + ReliefBlocks.BYTES : DEPTH_UNIFORM_BYTES
            );
        }

        float end = LightingSettings.surfaceDepthDistance;
        float shadow = LightingSettings.surfaceDepthShadows ? DEPTH_SHADOW * LightingSettings.shadowDarkness : 0.0F;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        UNIFORM_DATA.clear();
        putVec4(DEPTH * LightingSettings.surfaceDepthStrength, end * 2.0F / 3.0F, end, shadow);

        if (withEdges) {
            Vec3 camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.pos;
            reliefBlocks.follow(level, camera.x, camera.y, camera.z);
            putVec4(amongBlocks(camera.x), amongBlocks(camera.y), amongBlocks(camera.z), ReliefBlocks.REACH);

            if (isNew || reliefBlocks.isChanged()) {
                BLOCK_DATA.clear();
                reliefBlocks.write(BLOCK_DATA);
                encoder.writeToBuffer(depthUniforms.slice(EDGES_HEAD_BYTES, ReliefBlocks.BYTES), BLOCK_DATA.flip());
            }
        }

        UNIFORM_DATA.flip();
        encoder.writeToBuffer(depthUniforms.slice(0, UNIFORM_DATA.remaining()), UNIFORM_DATA);
    }

    private static float amongBlocks(double place) {
        return (float) (place - Math.floor(place / ReliefBlocks.SIZE) * ReliefBlocks.SIZE);
    }

    /** Blocks that are different, both ends included. */
    public static void blocksChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (reliefBlocks != null) {
            reliefBlocks.blocksChanged(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    private static void putVec4(float x, float y, float z, float w) {
        UNIFORM_DATA.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
    }

    public static void bind(RenderPass pass) {
        if (atlas != null) {
            pass.setUniform("u_SurfaceShading", uniforms);
            pass.setUniform("u_SurfaceTex", atlas.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
        }

        bindDepth(pass);
    }

    public static void bindDepth(RenderPass pass) {
        if (hasDepth()) {
            pass.setUniform("u_Relief", depthUniforms);
            pass.setUniform("u_ReliefTex", atlas.depthView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        }
    }

    /** Between worlds: lets go of the level and of what only frames of one need. The surfaces are the same in the next one. */
    public static void rest() {
        if (uniforms != null) {
            uniforms.close();
        }

        if (depthUniforms != null) {
            depthUniforms.close();
        }

        uniforms = null;
        depthUniforms = null;
        reliefBlocks = null;
        hasSkySheen = false;
        SkyReflections.show(SkyReflections.NONE);
    }

    /** The surfaces stay if there is no more of them than {@link #MOST_BYTES_KEPT}. */
    public static void worldLeft() {
        isWorldComing = false;
        dropDrawing();

        if (shown == null || !isKept(shown.source)) {
            closeAtlas();
        }
    }

    private static void closeAtlas() {
        if (atlas != null) {
            atlas.close();
        }

        atlas = null;
        shown = null;
    }

    public static void close() {
        rest();
        dropDrawing();
        closeAtlas();
    }
}
