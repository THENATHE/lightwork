package com.thenathe.lightwork.lighting.ambient;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import com.thenathe.lightwork.api.DerivedPipelines;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.render.SunTint;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.rt.RayTracingSupport;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/**
 * Has Sodium draw terrain with {@link AmbientLight} and the depth of {@link SurfaceShading}. Each of its pipelines gets a
 * second version. That costs no additional draws, and light comes out right under fog, glass and everything else that is
 * done to terrain. With all effects off the pipelines are used as they are. There are two kinds:
 *
 * <ul>
 * <li>Lightwork has put its own shader in the pipeline, which is how it usually is. That shader has places for the
 * effects, {@code hooks/ambient.glsl}, {@code hooks/relief.glsl} and {@code hooks/sun_surface.glsl}, which are switched on by defines. Shadows, water, snow
 * and fog stay Lightwork's.
 * <li>Otherwise, or if Lightwork went back to Sodium's shader because its own didn't compile, the shaders are Sodium's with a
 * few lines added while they are loaded.
 * </ul>
 *
 * <p>If Sodium's shaders have changed so much that the lines have no place, or a driver rejects the result, the effects are
 * off. So they are while another mod has terrain drawn with a shader of its own, whose look would be lost.
 */
public final class AmbientTerrain {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Identifier SHADER = Lighting.id("ambient/sodium_terrain");
    /** The same with what it takes to look up ray traced light, which only some devices can compile. */
    private static final Identifier TRACED_SHADER = Lighting.id("ambient/sodium_terrain_traced");

    /** Switches the hook in Lightwork's shader on. The same name as in its {@code AmbientVariants}. */
    private static final String HOOK = "LIGHTWORK_AMBIENT_HOOK";
    private static final String RELIEF_HOOK = "LIGHTWORK_RELIEF_HOOK";
    private static final String SUN_SURFACE_HOOK = "LIGHTWORK_SUN_SURFACE_HOOK";
    private static final String SUN_TINT_HOOK = "LIGHTWORK_SUN_TINT_HOOK";

    private static final BindGroupLayout COMMON = BindGroupLayout.builder()
            .withUniform("u_Ambient", UniformType.UNIFORM_BUFFER)
            .withUniform("u_AmbientTable", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();
    private static final BindGroupLayout LEVELS = textureLayout("u_AmbientLevels");
    private static final BindGroupLayout BOUNCE = textureLayout("u_AmbientBounce");
    private static final BindGroupLayout TRACED = textureLayout("u_TracedLight");

    /** What a pipeline of Sodium's is drawn with, and whether its shader has Lightwork's hook. */
    private record Effects(boolean hooked, boolean smooth, boolean bounce, boolean traced, boolean depth, boolean edges, String sunOnSurface, boolean tinted, boolean seenOnly) {
        boolean isAmbient() {
            return smooth || bounce;
        }
    }

    /** The variants of Sodium's pipelines, by what they are drawn with. */
    private static final Map<Effects, DerivedPipelines.Kind> KINDS = new HashMap<>();
    /** Those whose textures were counted. */
    private static final Set<RenderPipeline> COUNTED = new HashSet<>();

    private static int mostSamplers;
    private static boolean hasSunOnSurfaces;
    /** As it usually is, for what is compiled before any terrain is drawn. */
    private static boolean hasKnownPlaces = true;

    private AmbientTerrain() {
    }

    private static BindGroupLayout textureLayout(String name) {
        return BindGroupLayout.builder().withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER).build();
    }

    public static boolean isUnavailable() {
        return TerrainShader.isBroken() || TerrainShader.owner() != null;
    }

    /** The pipeline to draw with in place of Sodium's {@code pipeline}, or null to leave it. */
    public static CompiledRenderPipeline replace(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        TerrainShader.follow(pipeline.getShaders().values());
        boolean isHooked = isHooked(pipeline, subpass);

        if (!isTranslucent(pipeline)) {
            hasKnownPlaces = isHooked;
        }

        if (CutoutDepth.isDrawing()) {
            return isHooked ? CutoutDepth.first(pipeline, subpass) : null;
        }

        boolean isSeenOnly = isHooked && hasHoles(pipeline) && CutoutDepth.isKnown();

        if (isUnavailable() || !isSeenOnly && (!AmbientLight.isSmooth() && !AmbientLight.hasBounce() && !SurfaceShading.hasDepth() && SurfaceShading.terrainVariant().isEmpty() && !SunTint.isActive())) {
            hasSunOnSurfaces = false;
            return null;
        }

        String sunOnSurface = isHooked && !isTranslucent(pipeline) ? SurfaceShading.terrainVariant() : "";
        var effects = new Effects(isHooked, AmbientLight.isSmooth(), AmbientLight.hasBounce(), AmbientLight.isTraced(), SurfaceShading.hasDepth(), SurfaceShading.hasEdges(), sunOnSurface, isHooked && SunTint.isActive(), isSeenOnly);

        if (!effects.isAmbient() && !effects.depth && sunOnSurface.isEmpty() && !effects.tinted && !effects.seenOnly) {
            return null;
        }

        RenderPipeline variant = KINDS.computeIfAbsent(effects, AmbientTerrain::kind).of(pipeline);
        var compiled = RenderSystem.getCompiledPipelineNullable(variant, subpass);

        if (compiled == null && effects.seenOnly) {
            CutoutDepth.giveUp();
            return replace(pipeline, subpass);
        }

        if (compiled == null && effects.tinted) {
            SunTint.giveUp();
            return replace(pipeline, subpass);
        }

        if (compiled == null && !sunOnSurface.isEmpty()) {
            SurfaceShading.giveUpTerrain();
            return replace(pipeline, subpass);
        }

        if (compiled == null && effects.depth) {
            SurfaceShading.giveUpDepth();
            return replace(pipeline, subpass);
        }

        if (compiled == null && effects.traced) {
            RayTracing.fail(new IllegalStateException("the graphics driver rejected the shader for ray traced global illumination"));
            TracedIllumination.stop();
            return replace(pipeline, subpass);
        }

        if (compiled == null) {
            giveUp("terrain could not be drawn with them on " + RenderSystem.getDevice().getDeviceInfo().name());
            return null;
        }

        if (COUNTED.add(variant)) {
            logSamplers(compiled);
        }

        if (!isTranslucent(pipeline)) {
            hasSunOnSurfaces = !sunOnSurface.isEmpty();
        }

        return compiled;
    }

    private static boolean isTranslucent(RenderPipeline pipeline) {
        return pipeline.getColorTargetStates().stream().anyMatch(target -> target != null && target.blendFunction().isPresent());
    }

    private static boolean hasHoles(RenderPipeline pipeline) {
        return !isTranslucent(pipeline) && pipeline.getShaderDefines().values().containsKey("ALPHA_CUTOUT");
    }

    /** Whether opaque terrain was drawn with what {@link SurfaceShading} makes of the sun and the sky, so that no pass has to add it. */
    public static boolean hasSunOnSurfaces() {
        return hasSunOnSurfaces;
    }

    /**
     * Whether opaque terrain was last drawn with Lightwork's shader, whose vertices are to the last digit where those of
     * {@code terrain_position.glsl} are. What draws over the terrain can then ask for the very same depth.
     */
    public static boolean hasKnownPlaces() {
        return hasKnownPlaces;
    }

    /**
     * Whether the pipeline is drawn with Lightwork's shader. It keeps naming that shader if it didn't compile, but what was
     * compiled in its place has another name.
     */
    private static boolean isHooked(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        return pipeline.getShaders().containsValue(TerrainShader.LIGHTWORK)
                && RenderSystem.getCompiledPipelineNullable(pipeline, subpass) instanceof FrontendRenderPipeline compiled
                && compiled.name().equals(pipeline.getLocation().toString());
    }

    /** The textures a shader can read are limited, and terrain reads more of them than anything else. */
    private static void logSamplers(CompiledRenderPipeline compiled) {
        if (!(compiled instanceof FrontendRenderPipeline pipeline)) {
            return;
        }

        int samplers = 0;

        for (var uniform : pipeline.uniforms()) {
            if (uniform.type() == UniformType.COMBINED_IMAGE_SAMPLER) {
                samplers++;
            }
        }

        if (samplers > mostSamplers) {
            mostSamplers = samplers;
            LOGGER.info("(Lightwork lighting) {} reads {} textures, one of them in its vertex shader. The device allows {} in each",
                    pipeline.name(), samplers, Integer.toUnsignedString(RayTracingSupport.maxSamplersPerStage()));
        }
    }

    /** Resource packs can replace the shaders, so what didn't work with the last ones may do now. */
    public static void retry() {
        TerrainShader.setBroken(false);
        CutoutDepth.retry();
    }

    private static void giveUp(String reason) {
        if (!TerrainShader.isBroken()) {
            TerrainShader.setBroken(true);
            LOGGER.error("(Lightwork lighting) Smooth vanilla light and global illumination are not available: {}", reason);
        }
    }

    private static DerivedPipelines.Kind kind(Effects effects) {
        return DerivedPipelines.kind(DerivedPipelines.Role.STANDS_IN, pipeline -> create(pipeline, effects));
    }

    private static RenderPipeline create(RenderPipeline pipeline, Effects effects) {
        ShaderDefines defines = pipeline.getShaderDefines();
        var flags = new LinkedHashSet<>(defines.flags());
        var layouts = new ArrayList<>(pipeline.getBindGroupLayouts());
        var suffix = new StringBuilder("/lighting_ambient");

        if (effects.isAmbient()) {
            layouts.add(COMMON);

            if (effects.hooked) {
                flags.add(HOOK);
            }
        }

        if (effects.smooth) {
            flags.add("SMOOTH_LIGHT");
            layouts.add(LEVELS);
            suffix.append("_smooth");
        }

        if (effects.bounce) {
            flags.add("BOUNCED_LIGHT");
            layouts.add(BOUNCE);
            suffix.append("_bounce");
        }

        if (effects.traced) {
            flags.add("TRACED_LIGHT");
            layouts.add(TRACED);
            suffix.append("_traced");
        }

        if (effects.depth) {
            flags.add(effects.hooked ? RELIEF_HOOK : SurfaceShading.DEPTH_DEFINE);
            layouts.add(SurfaceShading.DEPTH_LAYOUT);
            SurfaceShading.configureEdges(flags);
            suffix.append(SurfaceShading.depthVariant(false));
        }

        if (!effects.sunOnSurface.isEmpty()) {
            flags.add(SUN_SURFACE_HOOK);
            SurfaceShading.configureTerrain(flags, layouts);
            suffix.append("_sun").append(effects.sunOnSurface);
        }

        if (effects.tinted) {
            flags.add(SUN_TINT_HOOK);
            SunTint.addLayouts(layouts);
            suffix.append("_tint");
        }

        if (effects.seenOnly) {
            flags.add(CutoutDepth.KNOWN_DEFINE);
            suffix.append("_seen");
        }

        var shaders = new LinkedHashMap<>(pipeline.getShaders());

        if (!effects.hooked) {
            shaders.replaceAll((type, shader) -> effects.traced ? TRACED_SHADER : SHADER);
        }

        return new RenderPipeline(
                pipeline.getLocation().withSuffix(suffix.toString()),
                shaders,
                new ShaderDefines(defines.values(), flags),
                layouts,
                pipeline.getColorTargetStates().toArray(ColorTargetState[]::new),
                effects.seenOnly ? CutoutDepth.KNOWN_DEPTH : pipeline.getDepthStencilState(),
                pipeline.getPolygonMode(),
                pipeline.isCull(),
                pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new),
                pipeline.getPrimitiveTopology(),
                pipeline.pushConstantSize()
        );
    }

    public static void bind(RenderPass pass) {
        if (AmbientLight.isSmooth() || AmbientLight.hasBounce()) {
            AmbientLight.bind(pass);
        }

        SurfaceShading.bind(pass);
        SunTint.bind(pass);
    }

    /**
     * Called when the game looks up a shader. {@code find} returns the source of another one, or null. So does this if the
     * shader isn't one of ours.
     */
    public static String source(Identifier id, ShaderType type, BiFunction<Identifier, ShaderType, String> find) {
        if (!id.equals(SHADER) && !id.equals(TRACED_SHADER)) {
            return null;
        }

        String source = find.apply(TerrainShader.SODIUM, type);
        String patched = type == ShaderType.VERTEX ? SodiumShaderPatch.vertex(source) : SodiumShaderPatch.fragment(source);

        if (patched == null) {
            giveUp("this version of Sodium has different shaders");
            return null;
        }

        return id.equals(TRACED_SHADER) ? SodiumShaderPatch.withAddresses(patched) : patched;
    }
}
