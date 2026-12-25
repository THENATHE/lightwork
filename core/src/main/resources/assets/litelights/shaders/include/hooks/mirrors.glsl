#ifndef LITELIGHTS_HOOK_MIRRORS_GLSL
#define LITELIGHTS_HOOK_MIRRORS_GLSL

// Reflections in ice, puddles, metal, gems, polished stone and stained glass, with the kinds other than Current. Called by the
// terrain fragment shaders after lighting and puddles, in world passes only. Water mirrors in its own hook, as foam lies on top
// of what it shows. Glass whose texture is clear or not at all has no pixels to mirror in where it is clear.
// The vertex shaders include the hooks too, and these are only for fragments (see hooks/water.glsl).
#if defined(LITE_REFLECTIONS) && defined(LITELIGHTS_PIXEL_LOCK_GLSL) && defined(LITELIGHTS_MATERIAL_GLSL)
#include <litelights:reflections/world.glsl>

// How much metal, gems, polished stone and glass mirror. Zero for all others.
float lite_smooth_mirror(vec3 position, float facing, int material) {
    float straightOn;
    if (material == LITE_MATERIAL_METAL) {
        straightOn = 0.3;
    } else if (material == LITE_MATERIAL_CRYSTAL) {
        straightOn = 0.12;
    } else if (material == LITE_MATERIAL_POLISHED || material == LITE_MATERIAL_GLASS) {
        straightOn = 0.04;
    } else {
        return 0.0;
    }
    // The scratches and dents that the texture shows keep all of these from being perfect mirrors.
    float reflectance = lite_fresnel(facing, straightOn) * LiteWaterParams.x * (material == LITE_MATERIAL_GLASS ? 0.9 : 0.6);
    // Far away it would only flicker.
    return reflectance * (1.0 - smoothstep(64.0, 96.0, length(position)));
}

void lite_mirrors(inout vec4 color, LiteSurface surface, vec3 albedo) {
    float reflectance = lite_asked_mirror.reflectance;
    vec3 direction = lite_asked_mirror.direction;
    vec3 hue = vec3(1.0);
    bool cameraUnderwater = lite_feature(LITE_FEATURE_CAMERA_UNDERWATER);
    if ((LiteReflectionFlags.x & LITE_REFLECT_ON_SMOOTH) != 0 && lite_covered == 0.0 && !cameraUnderwater) {
        vec3 view = normalize(surface.position - lite_view_origin());
        int material = lite_stored_material(surface.uv);
        // Next to nothing of it is left under a puddle.
        float smoothness = lite_smooth_mirror(surface.position, dot(-view, surface.normal), material) * (1.0 - 0.9 * lite_puddled) * (1.0 - reflectance);
        if (smoothness > 0.0) {
            direction = reflect(view, surface.normal);
            if (material == LITE_MATERIAL_METAL) {
                // metal gives what it mirrors its own colour
                hue = mix(hue, albedo / max(max(albedo.r, albedo.g), max(albedo.b, 0.1)), smoothness / (reflectance + smoothness));
            }
            reflectance += smoothness;
        }
    }
    if (reflectance >= 0.012) {
        vec3 mirrored = hue * lite_reflected_world(surface.position, surface.normal, direction, lite_mirror_shade(surface.shadow, surface.facing),
            lite_water_sky_visibility(surface.lightCoord), cameraUnderwater ? 0.0 : 1.0, lite_mirror_steps());
        // Glass and ice that mirror hide what is behind them. Improved Transparency has worked out by now how much of that is seen.
#ifdef OIT_ACCUMULATE
        float alpha = color.a;
#else
        float alpha = mix(color.a, 1.0, reflectance);
#endif
        color.rgb = (color.rgb * color.a * (1.0 - reflectance) + mirrored * reflectance) / max(alpha, 1.0e-3);
        color.a = alpha;
    }
    color.rgb = mix(color.rgb, color.rgb * 1.5 + lite_asked_mirror.crest.rgb, lite_asked_mirror.crest.a);
}
#endif

#endif
