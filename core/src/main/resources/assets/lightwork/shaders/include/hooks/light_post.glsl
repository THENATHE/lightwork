#ifndef LIGHTWORK_HOOK_LIGHT_POST_GLSL
#define LIGHTWORK_HOOK_LIGHT_POST_GLSL

// Owned by the light-post stream. Called for every shaded fragment (terrain, block models,
// entities, items) after lighting and the water hook, before fog, in world passes only.
//
// LightworkFeatureValuesC (see LightPostFrame): x the water's glint tuning, y the glint switches and the
// ground's glint tuning, z night tone strength, w light-ray landing strength.
//
// The vertex shaders include the hooks too (for the vegetation hook), and they can't take screen
// derivatives, which pixel_lock.glsl uses. Every Lightwork fragment shader includes shadow.glsl
// before the hooks, so its include guard tells the two stages apart.
#ifdef LIGHTWORK_SHADOW_GLSL

#include <lightwork:light_post/surface_light.glsl>
#include <lightwork:emissive.glsl>
#ifdef LIGHTWORK_HOST_BLOCK_ATLAS
#include <lightwork:light_post/ore_glint.glsl>
#endif

// The sparkles the surface got here, for whoever adds a reflection of the sun after this (highlights.glsl).
#define LIGHTWORK_KEEPS_GLINT
vec3 lightwork_keptGlint = vec3(0.0);

void lightwork_light_surface(inout vec4 color, LightworkSurface surface) {
    bool emissive = lightwork_material_is_emissive(surface.material);
    bool onBlock = surface.kind == LIGHTWORK_SURFACE_TERRAIN || surface.kind == LIGHTWORK_SURFACE_BLOCK_MODEL;

    if (emissive && lightwork_feature(LIGHTWORK_FEATURE_ENHANCED_LIGHT)) {
        color.rgb = lightwork_enhanced_glow(color.rgb);
    }
    if (!emissive && lightwork_feature(LIGHTWORK_FEATURE_NIGHT_TONE)) {
        color.rgb = lightwork_night_tone(color.rgb, surface.lightCoord, LightworkFeatureValuesC.z);
    }
    if (onBlock && !emissive) {
        if (lightwork_feature(LIGHTWORK_FEATURE_TERRAIN_GLINT) || lightwork_feature(LIGHTWORK_FEATURE_UNDERWATER_GLINT)) {
            lightwork_keptGlint = lightwork_glint(surface);
        }
#ifdef LIGHTWORK_HOST_BLOCK_ATLAS
        if (lightwork_feature(LIGHTWORK_FEATURE_TERRAIN_GLINT)) {
            lightwork_keptGlint += lightwork_ore_glint_on(color.rgb, lightwork_ore_glint(surface));
        }
#endif
        color.rgb += lightwork_keptGlint;
        if (lightwork_feature(LIGHTWORK_FEATURE_RAY_LANDING)) {
            color.rgb += color.rgb * lightwork_ray_landing(surface, LightworkFeatureValuesC.w);
        }
    }

#ifndef OIT_ACCUMULATE
    // Bloom's emissive mask rides in the main target's alpha (emissive.glsl).
    if (emissive && lightwork_feature(LIGHTWORK_FEATURE_BLOOM_MASK) && color.a >= LIGHTWORK_EMISSIVE_OPAQUE) {
        float glow = lightwork_glow_amount(color.rgb);
        if (glow > 0.0) {
            color.a = lightwork_emissive_to_alpha(glow);
        }
    }
#endif
    // On an HDR screen light sources pass white, the brightest most. After the mark, so bloom stays the same.
    if (emissive && LightworkUpscale.y > 0.0) {
        color.rgb *= 1.0 + LightworkUpscale.y * lightwork_glow_amount(color.rgb);
    }
}

#else

void lightwork_light_surface(inout vec4 color, LightworkSurface surface) {
}

#endif

#endif
