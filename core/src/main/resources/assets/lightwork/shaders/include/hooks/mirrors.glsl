#ifndef LIGHTWORK_HOOK_MIRRORS_GLSL
#define LIGHTWORK_HOOK_MIRRORS_GLSL

// Reflections in ice, puddles, metal, gems, polished stone and stained glass, with the kinds other than Current. Called by the
// terrain fragment shaders after lighting and puddles, in world passes only. Water mirrors in its own hook, as foam lies on top
// of what it shows. Glass whose texture is clear or not at all has no pixels to mirror in where it is clear.
// The vertex shaders include the hooks too, and these are only for fragments (see hooks/water.glsl).
#if defined(LIGHTWORK_REFLECTIONS) && defined(LIGHTWORK_PIXEL_LOCK_GLSL) && defined(LIGHTWORK_MATERIAL_GLSL)
#include <lightwork:reflections/world.glsl>

// How much metal, gems, polished stone and glass mirror. Zero for all others.
float lightwork_smooth_mirror(vec3 position, float facing, int material) {
    float straightOn;
    if (material == LIGHTWORK_MATERIAL_METAL) {
        straightOn = 0.3;
    } else if (material == LIGHTWORK_MATERIAL_CRYSTAL) {
        straightOn = 0.12;
    } else if (material == LIGHTWORK_MATERIAL_POLISHED || material == LIGHTWORK_MATERIAL_GLASS) {
        straightOn = 0.04;
    } else {
        return 0.0;
    }
    // The scratches and dents that the texture shows keep all of these from being perfect mirrors.
    float reflectance = lightwork_fresnel(facing, straightOn) * LightworkWaterParams.x * (material == LIGHTWORK_MATERIAL_GLASS ? 0.9 : 0.6);
    // Far away it would only flicker.
    return reflectance * (1.0 - smoothstep(64.0, 96.0, length(position)));
}

void lightwork_mirrors(inout vec4 color, LightworkSurface surface, vec3 albedo) {
    float reflectance = lightwork_asked_mirror.reflectance;
    vec3 direction = lightwork_asked_mirror.direction;
    vec3 hue = vec3(1.0);
    bool cameraUnderwater = lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER);
    if ((LightworkReflectionFlags.x & LIGHTWORK_REFLECT_ON_SMOOTH) != 0 && lightwork_covered == 0.0 && !cameraUnderwater) {
        vec3 view = normalize(surface.position - lightwork_view_origin());
        int material = lightwork_stored_material(surface.uv);
        // Next to nothing of it is left under a puddle.
        float smoothness = lightwork_smooth_mirror(surface.position, dot(-view, surface.normal), material) * (1.0 - 0.9 * lightwork_puddled) * (1.0 - reflectance);
        if (smoothness > 0.0) {
            direction = reflect(view, surface.normal);
            if (material == LIGHTWORK_MATERIAL_METAL) {
                // metal gives what it mirrors its own colour
                hue = mix(hue, albedo / max(max(albedo.r, albedo.g), max(albedo.b, 0.1)), smoothness / (reflectance + smoothness));
            }
            reflectance += smoothness;
        }
    }
    if (reflectance >= 0.012) {
        vec3 mirrored = hue * lightwork_reflected_world(surface.position, surface.normal, direction, lightwork_mirror_shade(surface.shadow, surface.facing),
            lightwork_water_sky_visibility(surface.lightCoord), cameraUnderwater ? 0.0 : 1.0, lightwork_mirror_steps());
        // Glass and ice that mirror hide what is behind them. Improved Transparency has worked out by now how much of that is seen.
#ifdef OIT_ACCUMULATE
        float alpha = color.a;
#else
        float alpha = mix(color.a, 1.0, reflectance);
#endif
        color.rgb = (color.rgb * color.a * (1.0 - reflectance) + mirrored * reflectance) / max(alpha, 1.0e-3);
        color.a = alpha;
    }
    color.rgb = mix(color.rgb, color.rgb * 1.5 + lightwork_asked_mirror.crest.rgb, lightwork_asked_mirror.crest.a);
}
#endif

#endif
