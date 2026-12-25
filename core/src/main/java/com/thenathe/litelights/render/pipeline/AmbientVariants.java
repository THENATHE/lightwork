package com.thenathe.litelights.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * Vibrancy's variants of Sodium's terrain pipelines: LiteLights' own shader with the ambient hook
 * (shaders/include/hooks/ambient.glsl) compiled in, for Smooth vanilla light and Global Illumination,
 * the relief hook (hooks/relief.glsl), for the depth of textures, or the sun surface and
 * sun tint hooks (hooks/sun_surface.glsl), for what textures and coloured glass make of the sun in Realtime, or several of them.
 * Vibrancy makes them (its {@code AmbientTerrain}) and marks them with a shader define for each, which is all
 * the two sides share in code.
 */
public final class AmbientVariants {
    /** The same name in Vibrancy's {@code AmbientTerrain} and in the hook. */
    public static final String DEFINE = "LITE_AMBIENT_HOOK";
    public static final String RELIEF_DEFINE = "LITE_RELIEF_HOOK";
    public static final String SUN_SURFACE_DEFINE = "LITE_SUN_SURFACE_HOOK";
    public static final String SUN_TINT_DEFINE = "LITE_SUN_TINT_HOOK";

    private AmbientVariants() {
    }

    /**
     * Whether a pipeline is such a variant. One that fails to compile has no fallback: with Sodium's
     * shader in it the terrain would lose LiteLights' look, so Vibrancy has to hear of the failure and
     * goes back to the pipeline without the hook.
     */
    public static boolean isOne(RenderPipeline pipeline) {
        var flags = pipeline.getShaderDefines().flags();
        return flags.contains(DEFINE) || flags.contains(RELIEF_DEFINE)
            || flags.contains(SUN_SURFACE_DEFINE) || flags.contains(SUN_TINT_DEFINE);
    }
}
