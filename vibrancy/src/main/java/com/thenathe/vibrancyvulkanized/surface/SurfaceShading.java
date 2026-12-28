package com.thenathe.vibrancyvulkanized.surface;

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
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.LightReport;
import com.thenathe.litelights.api.LightSettings.PartState;
import com.thenathe.litelights.api.SkyReflections;
import com.thenathe.vibrancyvulkanized.SurfaceDepth;
import com.thenathe.vibrancyvulkanized.SurfaceKind;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.ambient.AmbientTerrain;
import com.thenathe.vibrancyvulkanized.ambient.TerrainShader;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.typho.vibrancy.SkyLight;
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
    private static SurfaceAtlas atlas;

    // what the atlas was made from
    private static GpuTextureView blockTexture;
    private static BlockStateModelSet models;
    private static Map<Identifier, SurfaceFiles.Change> changes;
    private static Sliders sliders;

    private static Sliders wantedSliders;
    private static long slidersChanged;

    private static boolean isBroken;
    private static boolean isDepthBroken;
    private static boolean areEdgesBroken;
    private static boolean isTerrainBroken;
    private static boolean hasSkySheen;

    private SurfaceShading() {
    }

    /** The settings that go into the atlas. */
    private record Sliders(float softness, Map<SurfaceKind, Float> relief, Map<SurfaceKind, Float> roughness) {
        static Sliders chosen() {
            return new Sliders(chosenSoftness(), Map.copyOf(VibrancySettings.reliefOfKind), Map.copyOf(VibrancySettings.roughnessOfKind));
        }

        boolean isChosen() {
            return softness == chosenSoftness() && relief.equals(VibrancySettings.reliefOfKind) && roughness.equals(VibrancySettings.roughnessOfKind);
        }
    }

    /** Whether surfaces reflect the sky at the moment, which doesn't need the sun or the moon to shine. */
    public static boolean hasSkySheen() {
        return hasSkySheen;
    }

    private static boolean isShiny() {
        return VibrancySettings.fauxPbrEnabled && atlas != null;
    }

    /** Glass and water have no relief. */
    private static boolean isRaked(boolean translucent) {
        return VibrancySettings.rakingLightEnabled && atlas != null && !translucent;
    }

    private static boolean isBumpy(boolean translucent) {
        return VibrancySettings.surfaceDepth == SurfaceDepth.BUMPS && atlas != null && !translucent;
    }

    private static boolean wantsDepth() {
        // lights have to fall on the same picture that the terrain shows
        return VibrancySettings.surfaceDepth == SurfaceDepth.PARALLAX && !isDepthBroken && !AmbientTerrain.isUnavailable();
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
        return VibrancySettings.fauxPbrEnabled && isBroken ? failed("shine") : PartState.READY;
    }

    public static PartState reliefState() {
        boolean wantsAny = VibrancySettings.rakingLightEnabled || VibrancySettings.surfaceDepth != SurfaceDepth.OFF;

        if (wantsAny && isBroken) {
            return failed("relief");
        }

        if (VibrancySettings.surfaceDepth != SurfaceDepth.PARALLAX) {
            return PartState.READY;
        }

        Component reason = TerrainShader.unavailableReason();
        return reason != null ? new PartState.NotWorking(reason.getString()) : isDepthBroken ? failed("depth") : PartState.READY;
    }

    public static PartState edgesState() {
        return VibrancySettings.surfaceDepthEdges && areEdgesBroken ? failed("edges") : PartState.READY;
    }

    private static PartState failed(String part) {
        return new PartState.Failed("config.vibrancy.surfaces.failed." + part, SurfaceShading::retry);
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
            LOGGER.error("(Vibrancy) Faux PBR and the relief of textures are not available on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** When terrain can't be drawn with depth. The other effects don't need it, and without edges it may work. */
    public static void giveUpDepth() {
        if (hasEdges()) {
            areEdgesBroken = true;
            reliefBlocks = null;
            LOGGER.error("(Vibrancy) The relief of textures ends at the edges of blocks on {}", RenderSystem.getDevice().getDeviceInfo().name());
            return;
        }

        if (!isDepthBroken) {
            isDepthBroken = true;
            LOGGER.error("(Vibrancy) Textures can't have depth on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** When land can't be drawn with the sun on its textures. The sky's reflection is then added by a pass of its own again. */
    public static void giveUpTerrain() {
        if (!isTerrainBroken) {
            isTerrainBroken = true;
            LOGGER.error("(Vibrancy) Textures can't have side light and highlights of the sun in Grid with sunlight on {}", RenderSystem.getDevice().getDeviceInfo().name());
        }
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    public static void retry() {
        isBroken = false;
        isTerrainBroken = false;
        isDepthBroken = false;
        areEdgesBroken = false;
    }

    /** For everything that happens outside of render passes. Called after {@link SkyLight#prepare}. */
    public static void prepare() {
        boolean isWanted = VibrancySettings.fauxPbrEnabled || VibrancySettings.rakingLightEnabled || VibrancySettings.surfaceDepth != SurfaceDepth.OFF;

        if (isBroken || !isWanted) {
            close();
            return;
        }

        updateAtlas();
        writeUniforms();
    }

    /** How much of the slopes comes from shapes. Without any relief shiny surfaces keep the texture's own grain. */
    private static float chosenSoftness() {
        if (VibrancySettings.rakingLightEnabled && VibrancySettings.surfaceDepth != SurfaceDepth.BUMPS) {
            return VibrancySettings.rakingLightSoftness;
        }

        return VibrancySettings.surfaceDepth == SurfaceDepth.OFF ? 0.0F : 1.0F;
    }

    private static boolean keepsSliders() {
        if (sliders.isChosen()) {
            return true;
        }

        if (wantedSliders == null || !wantedSliders.isChosen()) {
            wantedSliders = Sliders.chosen();
            slidersChanged = System.nanoTime();
        }

        return System.nanoTime() - slidersChanged < SLIDER_DELAY;
    }

    private static void updateAtlas() {
        var minecraft = Minecraft.getInstance();
        var blocks = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        var currentTexture = blocks.getTexture().textureView();
        var currentModels = minecraft.getModelManager().getBlockStateModelSet();

        boolean isCurrent = blockTexture == currentTexture && models == currentModels && changes == SurfaceFiles.changes();

        if (atlas != null && isCurrent && keepsSliders() && (atlas.depthView() != null) == wantsDepth()) {
            return;
        }

        long start = System.nanoTime();

        if (atlas != null) {
            atlas.close();
        }

        sliders = Sliders.chosen();
        atlas = new SurfaceAtlas(blocks, sliders.softness, wantsDepth());
        blockTexture = currentTexture;
        models = currentModels;
        changes = SurfaceFiles.changes();
        LOGGER.info("(Vibrancy) Worked out the surfaces of all blocks in {} ms", (System.nanoTime() - start) / 1_000_000);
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
        putVec4(VibrancySettings.fauxPbrStrength, VibrancySettings.rakingLightStrength, 0.0F, 0.0F);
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
                        VibrancySettings.fauxPbrStrength,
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
        boolean withEdges = VibrancySettings.surfaceDepthEdges && !areEdgesBroken && level != null;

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

        float end = VibrancySettings.surfaceDepthDistance;
        float shadow = VibrancySettings.surfaceDepthShadows ? DEPTH_SHADOW * VibrancySettings.shadowDarkness : 0.0F;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        UNIFORM_DATA.clear();
        putVec4(DEPTH * VibrancySettings.surfaceDepthStrength, end * 2.0F / 3.0F, end, shadow);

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

    public static void close() {
        if (atlas != null) {
            atlas.close();
        }

        if (uniforms != null) {
            uniforms.close();
        }

        if (depthUniforms != null) {
            depthUniforms.close();
        }

        atlas = null;
        uniforms = null;
        depthUniforms = null;
        reliefBlocks = null;
        blockTexture = null;
        models = null;
        changes = null;
        hasSkySheen = false;
        SkyReflections.show(SkyReflections.NONE);
    }
}
