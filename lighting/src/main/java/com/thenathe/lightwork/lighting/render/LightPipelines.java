package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.WorldPipelines;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.ambient.AmbientTerrain;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.minecraft.client.renderer.BindGroupLayouts;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * All pipelines, created when first used. Where one can be had for a vertex format, passing null gets the version for
 * terrain.
 */
public final class LightPipelines {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final BindGroupLayout BLOCK_TEXTURE = sampler("u_BlockTex");
    private static final BindGroupLayout MATERIAL_TEXTURE = sampler("u_MaterialTex");
    private static final BindGroupLayout LIGHT_TEXTURE = sampler("u_LightTex");
    private static final BindGroupLayout ENTITY_LIGHT_TEXTURE = sampler("u_EntityLightTex");
    private static final BindGroupLayout FLOOR_TEXTURE = sampler("u_FloorTex");
    private static final BindGroupLayout SODIUM_GLOBALS = BindGroupLayout.builder().withUniform("u_Globals", UniformType.UNIFORM_BUFFER).build();
    private static final BindGroupLayout SECTION_TIMES = BindGroupLayout.builder()
            .withUniform("u_SectionTimeInfo", UniformType.TEXEL_BUFFER, GpuFormat.R32_SINT)
            .build();

    private static final BindGroupLayout SUBTLE_LIGHT_TILES = BindGroupLayout.builder()
            .withUniform("u_Tiles", UniformType.TEXEL_BUFFER, GpuFormat.R32_SINT)
            .build();

    // drawn on top of geometry that is already there, the bias makes up for rounding differences
    private static final DepthStencilState LIGHT_DEPTH = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 4.0F);
    // For light that comes from everywhere. It would add up where a face lies barely behind another, such as along the edges
    // of a model, so this only allows for as much as rounding makes out.
    private static final DepthStencilState EVEN_LIGHT_DEPTH = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 0.0F, 8.0F);
    // Terrain is moved in the same way as when it was drawn, so its depth is the same but for rounding. Overlays lie a hair above
    // the block they are on, and with more room than this the block would be lit through them.
    private static final DepthStencilState TERRAIN_LIGHT_DEPTH = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 0.0F, 4.0F);
    /**
     * Only what is on screen of the terrain, for shaders that put it exactly where it was drawn ({@link AmbientTerrain#hasKnownPlaces}).
     * With the one above, the holes in leaves and grass pass as well where something further away is seen through them, and
     * the whole shader runs for light that ends up nowhere.
     */
    private static final DepthStencilState SAME_TERRAIN_DEPTH = new DepthStencilState(CompareOp.EQUAL, false);
    private static final ColorTargetState ADDITIVE = new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE));
    /** Light on top of what is there, of which the alpha says how much is left. */
    private static final ColorTargetState ADDITIVE_WITH_SHADE = new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE));

    private static final ColorTargetState DARKENING = new ColorTargetState(new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE));

    /** The same with a part for each colour. */
    private static final ColorTargetState TINTING = new ColorTargetState(new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_COLOR, BlendFactor.ZERO, BlendFactor.ONE));

    // Brightens what is there without going past white. Sky light covers most of the screen, and pale blocks in the sun would
    // lose their texture otherwise.
    private static final ColorTargetState SCREEN = new ColorTargetState(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ONE));

    private static final RenderPipeline EMPTY_SHADOW_MAP = createEmptyShadowMap(false);
    private static final RenderPipeline EMPTY_TINT_MAP = createEmptyShadowMap(true);

    // the game and Sodium have one object for each format, and comparing two means going through all of their elements
    private static final Map<VertexFormat, Map<Variant, RenderPipeline>> pipelines = new IdentityHashMap<>();
    /** Rejected by the driver. The game only remembers those that worked and would compile these again for every draw. */
    private static final Set<RenderPipeline> failed = new HashSet<>();

    private LightPipelines() {
    }

    /**
     * What tells the pipelines of one vertex format apart. Asked for with every light, so it is made of what is there anyway
     * and only becomes text for the name of a new pipeline. {@code type} is what the shader is made for, such as a source of
     * shadows.
     */
    public record Variant(String shader, String type, boolean isTranslucent, boolean hasSphericalFog, String shading) {
        public Variant(String shader, String type) {
            this(shader, type, false, false, "");
        }

        @Override
        public String toString() {
            return type.toLowerCase(Locale.ROOT) + (isTranslucent ? "_translucent" : "") + (hasSphericalFog ? "_spherical_fog" : "") + shading;
        }
    }

    private static BindGroupLayout sampler(String name) {
        return BindGroupLayout.builder().withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER).build();
    }

    private static VertexFormat terrainFormat() {
        return ChunkMeshFormats.getCurrent().getVertexFormat();
    }

    private static VertexFormat orTerrain(@Nullable VertexFormat format) {
        return format == null ? terrainFormat() : format;
    }

    private static @Nullable RenderPipeline find(Variant variant, VertexFormat format) {
        Map<Variant, RenderPipeline> variants = pipelines.get(format);
        return variants == null ? null : variants.get(variant);
    }

    /** For when {@link #find} has none. What every pipeline has in common, to be finished with {@link #add}. */
    private static RenderPipeline.Builder start(Variant variant, VertexFormat format) {
        boolean isTerrain = format.equals(terrainFormat());
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Lighting.id(variant.shader + "/" + variant + "/" + (isTerrain ? "terrain" : "entity_" + format.getVertexSize())))
                .withVertexShader(Lighting.id(variant.shader))
                .withFragmentShader(Lighting.id(variant.shader))
                .withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withBindGroupLayout(BLOCK_TEXTURE);

        if (isTerrain) {
            builder.withShaderDefine("TERRAIN");
        } else if (format.contains("Color")) {
            builder.withShaderDefine("HAS_COLOR");
        }

        return builder;
    }

    private static RenderPipeline add(Variant variant, VertexFormat format, RenderPipeline.Builder builder) {
        RenderPipeline pipeline = builder.build();
        pipelines.computeIfAbsent(format, key -> new HashMap<>()).put(variant, pipeline);
        return pipeline;
    }

    /** For the shaders with {@code entity_layers.glsl}, which is for models that aren't translucent. */
    private static void leaveOutLayersBelow(RenderPipeline.Builder builder, boolean translucent) {
        if (!translucent) {
            builder.withShaderDefine("LAYERS");
            builder.withBindGroupLayout(EntityLayers.getBindGroupLayout());
        }
    }

    /** What all lights need to match the surface that is already drawn. */
    private static void matchSurface(RenderPipeline.Builder builder, boolean translucent) {
        builder.withBindGroupLayout(SODIUM_GLOBALS);
        builder.withDepthStencilState(LIGHT_DEPTH);

        if (translucent) {
            builder.withShaderDefine("TRANSLUCENT");
        }

        if (hasSphericalFog()) {
            builder.withShaderDefine("USE_SPHERICAL_FOG");
        }
    }

    /** For the shaders with {@code covered_sprite.glsl}. */
    private static void leaveOutCovered(RenderPipeline.Builder builder, boolean translucent) {
        if (!translucent) {
            builder.withBindGroupLayout(CoveredSprite.getBindGroupLayout());
        }
    }

    /** Whether a draw with {@code lamps_together/render.vsh} can go by {@link #SAME_TERRAIN_DEPTH}. */
    private static boolean hasSameDepth(@Nullable VertexFormat format, boolean translucent) {
        return format == null && !translucent && AmbientTerrain.hasKnownPlaces();
    }

    private static void matchTerrain(RenderPipeline.Builder builder, boolean translucent) {
        builder.withBindGroupLayout(SECTION_TIMES);

        if (translucent) {
            builder.withBindGroupLayout(BindGroupLayouts.WATER_MASK_SAMPLER);
        } else {
            builder.withDepthStencilState(TERRAIN_LIGHT_DEPTH);
        }
    }

    // changes with one of Sodium's settings
    private static boolean hasSphericalFog() {
        return SodiumClientMod.options().performance.useSphericalRenderFog;
    }

    private static Variant surfaceVariant(String shader, String type, boolean translucent, String shading) {
        return new Variant(shader, type, translucent, hasSphericalFog(), shading);
    }

    /** Textures of entities have no surface data. */
    private static String shading(@Nullable VertexFormat format, boolean translucent) {
        return format == null ? SurfaceShading.variant(translucent) : "";
    }

    /**
     * The light of all lamps at once, see {@link LampsTogether}. {@code isEightBits} is whether the picture is stored that way, so
     * that the light has to be rounded like that. {@code hasShade} is for taking from the game's own light what the shadows of the
     * lamps do along with it, which only terrain can. With {@code isCoarse} it runs once for two by two pixels, see {@link CoarseShading}.
     */
    static RenderPipeline lampsTogether(@Nullable VertexFormat format, boolean translucent, boolean isEightBits, boolean hasShade, LampShadows shadows, boolean isCoarse) {
        String type = (isEightBits ? "eight_bits" : "default") + (hasShade ? "_shades" : "") + shadows.suffix + (isCoarse ? "_coarse" : "")
                + (hasSameDepth(format, translucent) ? "_same_depth" : "");
        Variant variant = surfaceVariant("lamps_together/render", type, translucent, shading(format, translucent));
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = startLamps(variant, format, translucent, shadows);

        if (isEightBits) {
            builder.withShaderDefine("EIGHT_BITS");
        }

        if (hasShade) {
            builder.withShaderDefine("SHADES");
            builder.withBindGroupLayout(LIGHT_TEXTURE);
            builder.withColorTargetState(ADDITIVE_WITH_SHADE);
        }

        if (isCoarse) {
            builder.withShaderDefine("COARSE");
        }

        RenderPipeline pipeline = add(variant, vertexFormat, builder);

        if (isCoarse) {
            CoarseShading.use(pipeline.getLocation().toString());
        }

        return pipeline;
    }

    /** The same for all lamps that move, see {@link MovingLamps}. */
    static RenderPipeline movingLamps(@Nullable VertexFormat format, boolean translucent, LampShadows shadows) {
        String type = "moving" + shadows.suffix + (hasSameDepth(format, translucent) ? "_same_depth" : "");
        Variant variant = surfaceVariant("lamps_together/render", type, translucent, shading(format, translucent));
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = startLamps(variant, format, translucent, shadows);
        builder.withShaderDefine("MOVING");
        builder.withBindGroupLayout(LIGHT_TEXTURE);
        return add(variant, vertexFormat, builder);
    }

    /** What the light of lamps on a surface always needs. */
    private static RenderPipeline.Builder startLamps(Variant variant, @Nullable VertexFormat format, boolean translucent, LampShadows shadows) {
        RenderPipeline.Builder builder = start(variant, orTerrain(format));
        matchSurface(builder, translucent);
        leaveOutCovered(builder, translucent);
        findLamps(builder, shadows);
        // the game draws many entity models without culling
        builder.withCull(format == null);
        builder.withColorTargetState(ADDITIVE);
        builder.withPushConstantSize(lampConstants(format, shadows));

        if (format == null) {
            matchTerrain(builder, translucent);

            if (hasSameDepth(format, translucent)) {
                builder.withDepthStencilState(SAME_TERRAIN_DEPTH);
            }

            SurfaceShading.configure(builder, translucent, BlendFactor.ONE);
        } else {
            leaveOutLayersBelow(builder, translucent);
        }

        return builder;
    }

    /**
     * What the shadows of lamps take from the game's own light on mobs. Its alpha is what is left of the colour that is there.
     * The format has to have the game's light in it.
     */
    static RenderPipeline lampShade(VertexFormat format, LampShadows shadows) {
        Variant variant = surfaceVariant("lamps_together/render", "shade_only" + shadows.suffix, false, "");
        RenderPipeline existing = find(variant, format);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, format);
        matchSurface(builder, false);
        leaveOutCovered(builder, false);
        findLamps(builder, shadows);
        builder.withShaderDefine("SHADE_ONLY");
        builder.withBindGroupLayout(LIGHT_TEXTURE);
        // hidden sides of a model must not reach past its outline, they would draw a dark line there
        builder.withCull(true);
        builder.withColorTargetState(DARKENING);
        builder.withDepthStencilState(EVEN_LIGHT_DEPTH);
        leaveOutLayersBelow(builder, false);
        builder.withPushConstantSize(lampConstants(format, shadows));
        return add(variant, format, builder);
    }

    private static int lampConstants(@Nullable VertexFormat format, LampShadows shadows) {
        return ((format == null ? 5 : 3) + (shadows == LampShadows.HARDWARE_RAYS ? 1 : 0)) * PushConstants.VEC4;
    }

    /**
     * For a light that moves and that the game's own light already has in it, on anything that isn't translucent. What is on
     * screen is multiplied with what its shadows leave.
     */
    public static RenderPipeline dynamicLight(LightShadowProvider shadows, @Nullable VertexFormat format) {
        Variant variant = surfaceVariant("dynamic_light/render", shadows.getShaderDefine(), false, "");
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        matchSurface(builder, false);
        leaveOutCovered(builder, false);

        if (format == null) {
            matchTerrain(builder, false);
        } else {
            leaveOutLayersBelow(builder, false);
        }

        castShadows(builder, shadows);
        builder.withBindGroupLayout(LIGHT_TEXTURE);
        builder.withBindGroupLayout(FLOOR_TEXTURE);
        builder.withPushConstantSize((shadows.hasShadowData() ? 6 : 5) * PushConstants.VEC4);
        builder.withCull(format == null);
        builder.withColorTargetState(TINTING);
        return add(variant, vertexFormat, builder);
    }

    /** For shaders that look up all lamps at once, and whether each of them is seen. */
    private static void findLamps(RenderPipeline.Builder builder, LampShadows shadows) {
        builder.withBindGroupLayout(MATERIAL_TEXTURE);

        switch (shadows) {
            case ANSWERS, SOFTENED_ANSWERS, TINTED_ANSWERS, SOFTENED_TINTED_ANSWERS -> {
                builder.withShaderDefine("LAMP_ANSWERS");

                if (shadows.areSoftened()) {
                    builder.withShaderDefine("LAMP_SOFT");
                }

                if (shadows.areTinted()) {
                    builder.withShaderDefine("LAMP_TINTS");
                }

                builder.withBindGroupLayout(LampsTogether.getAnswersLayout());
            }
            case GRID_RAYS -> builder.withBindGroupLayout(LampsTogether.getListsLayout());
            case HARDWARE_RAYS -> {
                builder.withFragmentShader(Lighting.id("lamps_together/render_ray_query"));
                builder.withShaderDefine("RAY_QUERY");
                builder.withBindGroupLayout(LampsTogether.getTracedLayout());
            }
        }
    }

    /** What a light that is drawn by itself needs to know about its shadows. */
    private static void castShadows(RenderPipeline.Builder builder, LightShadowProvider shadows) {
        builder.withFragmentShader(Lighting.id(shadows.getFragmentShader()));
        builder.withShaderDefine(shadows.getShaderDefine());
        builder.withBindGroupLayout(EntityShadowMaps.getBindGroupLayout());
        builder.withBindGroupLayout(shadows.getBindGroupLayout());

        if (shadows.hasShadowData()) {
            builder.withShaderDefine("SHADOW_DATA");
        }
    }

    public static RenderPipeline blockLightShadowMap(boolean writeColor, @Nullable VertexFormat format) {
        Variant variant = new Variant("raytraced_light/shadow_map", writeColor ? "color" : "depth");
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        builder.withShaderDefine("EVEN_DEPTH");

        if (writeColor) {
            builder.withShaderDefine("WRITE_COLOR");
            builder.withColorTargetState(ColorTargetState.DEFAULT);
        }

        builder.withCull(true);
        builder.withDepthStencilState(DepthStencilState.DEFAULT);
        builder.withPushConstantSize(2 * PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    /** Draws over a side of a map as if there was nothing in it, with a single triangle and no vertices. */
    static RenderPipeline emptyShadowMap(boolean hasColor) {
        return hasColor ? EMPTY_TINT_MAP : EMPTY_SHADOW_MAP;
    }

    private static RenderPipeline createEmptyShadowMap(boolean hasColor) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Lighting.id("raytraced_light/empty_shadow_map/" + (hasColor ? "color" : "depth")))
                .withVertexShader(Lighting.id("raytraced_light/empty_shadow_map"))
                .withFragmentShader(Lighting.id("raytraced_light/empty_shadow_map"))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true));

        if (hasColor) {
            builder.withShaderDefine("WRITE_COLOR");
            builder.withColorTargetState(ColorTargetState.DEFAULT);
        }

        return builder.build();
    }

    public static RenderPipeline subtleLight(boolean translucent) {
        Variant variant = surfaceVariant("subtle_light/render", "default", translucent, SurfaceShading.depthVariant(translucent));
        VertexFormat vertexFormat = terrainFormat();
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        matchSurface(builder, translucent);
        leaveOutCovered(builder, translucent);
        matchTerrain(builder, translucent);
        builder.withBindGroupLayout(LIGHT_TEXTURE);
        builder.withBindGroupLayout(SUBTLE_LIGHT_TILES);
        builder.withCull(true);
        builder.withColorTargetState(ADDITIVE);
        SurfaceShading.configureDepth(builder, translucent);
        builder.withPushConstantSize(3 * PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    public static RenderPipeline skyLight(SkyShadowProvider shadows, @Nullable VertexFormat format, boolean translucent) {
        Variant variant = surfaceVariant("sky_light/render", shadows.getShaderDefine(), translucent, shading(format, translucent));
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        matchSurface(builder, translucent);
        leaveOutCovered(builder, translucent);

        if (format == null) {
            matchTerrain(builder, translucent);
        }

        builder.withShaderDefine(shadows.getShaderDefine());
        builder.withBindGroupLayout(shadows.getBindGroupLayout());
        builder.withCull(format == null);
        builder.withColorTargetState(SCREEN);

        if (format == null) {
            SurfaceShading.configure(builder, translucent, BlendFactor.ONE_MINUS_DST_COLOR);
        } else {
            leaveOutLayersBelow(builder, translucent);
        }

        builder.withPushConstantSize(PushConstants.MAT4 + 3 * PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    /** What terrain reflects of the sky, for when there is no light from it to be drawn along with. */
    public static RenderPipeline skySheen(boolean translucent) {
        Variant variant = surfaceVariant("sky_light/render", "sheen_only", translucent, shading(null, translucent));
        VertexFormat vertexFormat = terrainFormat();
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        matchSurface(builder, translucent);
        leaveOutCovered(builder, translucent);
        matchTerrain(builder, translucent);
        builder.withShaderDefine("SHEEN_ONLY");
        builder.withCull(true);
        builder.withColorTargetState(SCREEN);
        SurfaceShading.configure(builder, translucent, BlendFactor.ONE_MINUS_DST_COLOR);
        builder.withPushConstantSize(PushConstants.MAT4 + 3 * PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    /** Bounced light in colour. There is no terrain version, that has it in its own shader. */
    public static RenderPipeline entityIllumination(VertexFormat format, boolean translucent) {
        Variant variant = surfaceVariant("entity_illumination/render", "default", translucent, "");
        RenderPipeline existing = find(variant, format);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, format);
        matchSurface(builder, translucent);
        builder.withDepthStencilState(EVEN_LIGHT_DEPTH);
        builder.withBindGroupLayout(LIGHT_TEXTURE);
        builder.withBindGroupLayout(ENTITY_LIGHT_TEXTURE);
        leaveOutLayersBelow(builder, translucent);
        builder.withCull(false);
        builder.withColorTargetState(ADDITIVE);
        builder.withPushConstantSize(PushConstants.VEC4);
        return add(variant, format, builder);
    }

    public static RenderPipeline skyLightShadowMap(boolean writeColor, @Nullable VertexFormat format) {
        Variant variant = new Variant("sky_light/shadow_map", writeColor ? "color" : "depth");
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        builder.withFragmentShader(Lighting.id("raytraced_light/shadow_map"));

        if (writeColor) {
            builder.withShaderDefine("WRITE_COLOR");
            builder.withColorTargetState(ColorTargetState.DEFAULT);
        }

        builder.withCull(false); // incomplete chunks at edge of render distance
        builder.withDepthStencilState(DepthStencilState.DEFAULT);
        builder.withPushConstantSize(PushConstants.MAT4 + PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    /** Writes only depth, for lights on translucent surfaces that the game keeps out of the depth buffer. */
    public static RenderPipeline surfaceDepth(@Nullable VertexFormat format) {
        Variant variant = surfaceVariant("surface_depth/render", "default", true, "");
        VertexFormat vertexFormat = orTerrain(format);
        RenderPipeline existing = find(variant, vertexFormat);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, vertexFormat);
        matchSurface(builder, true);

        if (format == null) {
            builder.withBindGroupLayout(BindGroupLayouts.WATER_MASK_SAMPLER);
        }

        builder.withCull(format == null);
        builder.withDepthStencilState(DepthStencilState.DEFAULT);
        builder.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE));
        builder.withPushConstantSize(PushConstants.VEC4);
        return add(variant, vertexFormat, builder);
    }

    /** Which part of a model is on top in every pixel, and the colour of all parts there. See {@link EntityLayers}. */
    static RenderPipeline entityLayers(VertexFormat format) {
        Variant variant = new Variant("entity_layers/render", "default");
        RenderPipeline existing = find(variant, format);

        if (existing != null) {
            return existing;
        }

        RenderPipeline.Builder builder = start(variant, format);
        builder.withBindGroupLayout(EntityLayers.getMatrixLayout());
        builder.withCull(false);
        builder.withDepthStencilState(DepthStencilState.DEFAULT);
        // the same for both, as the game doesn't ask the device for independentBlend. The first has an alpha of 1
        builder.withColorTargetState(0, new ColorTargetState(BlendFunction.TRANSLUCENT));
        builder.withColorTargetState(1, new ColorTargetState(BlendFunction.TRANSLUCENT));
        builder.withPushConstantSize(PushConstants.VEC4);
        return add(variant, format, builder);
    }

    /** What nearly every world lights its terrain and its mobs with. */
    public static List<RenderPipeline> usualOnes() {
        List<RenderPipeline> usual = new ArrayList<>();

        if (LightingSettings.enabled && LightingSettings.subtleLightsEnabled) {
            usual.add(subtleLight(false));
            usual.add(subtleLight(true));
        }

        if (LightingSettings.enabled && LightingSettings.raytracedLightsEnabled) {
            GridRays.TorchShadows chosen = GridRays.torchShadows();
            boolean isCoarse = chosen.coarseLight() && CoarseShading.isAvailable();
            boolean hasHardwareRays = LightingSettings.hardwareRayTracing && !LightingSettings.gridRaysOnly && RayTracing.unavailableReason() == null;
            LampShadows answers = LampShadows.answers(chosen.softEdges(), hasHardwareRays && chosen.hardwareRaysToo());
            LampShadows onMobs = chosen.mobsRead() ? answers : hasHardwareRays && chosen.hardwareRaysToo() ? LampShadows.HARDWARE_RAYS : LampShadows.GRID_RAYS;
            usual.add(lampsTogether(null, false, true, true, answers, isCoarse));
            usual.add(lampsTogether(null, false, true, true, LampShadows.GRID_RAYS, false));
            usual.add(lampsTogether(null, true, true, false, LampShadows.GRID_RAYS, false));
            // the first mob beside a lamp
            usual.add(lampShade(DefaultVertexFormat.ENTITY, onMobs));
            usual.add(lampsTogether(DefaultVertexFormat.ENTITY, false, true, false, onMobs, false));
        }

        return usual;
    }

    /** The same for passes that go over the whole screen. */
    public static List<WorldPipelines.InOwnPass> usualOnesOverTheScreen() {
        return LampRays.usualOnes();
    }

    /** Returns false if the driver rejected the pipeline, in which case whatever needed it is left out. */
    public static boolean use(RenderPass pass, RenderPipeline pipeline) {
        if (failed.contains(pipeline)) {
            return false;
        }

        var compiled = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());

        if (compiled == null) {
            if (SurfaceShading.isUsedBy(pipeline)) {
                SurfaceShading.giveUp();
            }

            failed.add(pipeline);
            LOGGER.error("(Lightwork lighting) Pipeline {} could not be compiled on {}, the lights that need it are disabled", pipeline.getLocation(), RenderSystem.getDevice().getDeviceInfo().name());
            return false;
        }

        pass.setPipeline(compiled);
        return true;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    public static void retry() {
        failed.clear();
        LampsTogether.retry();
        MovingLamps.retry();
    }
}
