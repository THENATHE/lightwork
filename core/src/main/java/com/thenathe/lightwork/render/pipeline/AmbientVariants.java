package com.thenathe.lightwork.render.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * The lighting module's variants of Sodium's terrain pipelines: Lightwork's own shader with the ambient hook
 * (shaders/include/hooks/ambient.glsl) compiled in, for Smooth vanilla light and Global Illumination,
 * the relief hook (hooks/relief.glsl), for the depth of textures, or the sun surface and
 * sun tint hooks (hooks/sun_surface.glsl), for what textures and coloured glass make of the sun in Realtime, or several of them.
 * Two more are for plants and everything else with holes, which it draws twice (its {@code CutoutDepth}).
 * The lighting module makes them (its {@code AmbientTerrain}) and marks them with a shader define for each, which is all
 * the two sides share in code.
 */
public final class AmbientVariants {
    /** The same name in the lighting module's {@code AmbientTerrain} and in the hook. */
    public static final String DEFINE = "LIGHTWORK_AMBIENT_HOOK";
    public static final String RELIEF_DEFINE = "LIGHTWORK_RELIEF_HOOK";
    public static final String SUN_SURFACE_DEFINE = "LIGHTWORK_SUN_SURFACE_HOOK";
    public static final String SUN_TINT_DEFINE = "LIGHTWORK_SUN_TINT_HOOK";
    public static final String CUTOUT_FIRST_DEFINE = "LIGHTWORK_CUTOUT_DEPTH_FIRST";
    public static final String CUTOUT_KNOWN_DEFINE = "LIGHTWORK_CUTOUT_DEPTH_KNOWN";

    private AmbientVariants() {
    }

    /**
     * Whether a pipeline is such a variant. One that fails to compile has no fallback: with Sodium's
     * shader in it the terrain would lose Lightwork's look, so the lighting module has to hear of the failure and
     * goes back to the pipeline without the hook.
     */
    public static boolean isOne(RenderPipeline pipeline) {
        var flags = pipeline.getShaderDefines().flags();
        return flags.contains(DEFINE) || flags.contains(RELIEF_DEFINE)
            || flags.contains(SUN_SURFACE_DEFINE) || flags.contains(SUN_TINT_DEFINE)
            || flags.contains(CUTOUT_FIRST_DEFINE) || flags.contains(CUTOUT_KNOWN_DEFINE);
    }
}
