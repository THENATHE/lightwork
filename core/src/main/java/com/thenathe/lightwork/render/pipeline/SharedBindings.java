package com.thenathe.lightwork.render.pipeline;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;

/**
 * The names Lightwork binds on every render pass, and the bind group layout that declares them.
 * The layout is added to every render pipeline as it is built (see RenderPipelineBuilderMixin), so
 * any shader, ours or a phase-2 feature's, can use these uniforms without changing pipeline
 * definitions. Pipelines whose shaders don't use them pay nothing: only uniforms a shader actually
 * reads get a binding.
 */
public final class SharedBindings {
    public static final String FRAME = "LightworkFrame";
    /** The sun's grid ray shadows after their blur (render.gridrays.ShadowMaskPass); a placeholder without the blur. */
    public static final String SOFT_SHADOWS = "LightworkSoftShadows";
    public static final String MATERIALS = "LightworkMaterials";
    /** The Layered clouds' shade for surfaces drawn after them (render.feature.clouds.LayeredDraw); white without it. */
    public static final String CLOUD_SHADE = "LightworkCloudShadow";
    /** Vanilla's sky picture with Improved Fog, which the land's far edge fades into (hooks/sky_fog.glsl); a placeholder without it. */
    public static final String SKY_PICTURE = "LightworkSkyPicture";

    /** What the block textures let through of the light, for rays to the sun; a placeholder without them. */
    public static final String TRACED_ATLAS = "LightworkTracedAtlas";

    public static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
        .withUniform(FRAME, UniformType.UNIFORM_BUFFER)
        .withUniform(SOFT_SHADOWS, UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform(MATERIALS, UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform(CLOUD_SHADE, UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform(SKY_PICTURE, UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform(TRACED_ATLAS, UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    private SharedBindings() {
    }
}
