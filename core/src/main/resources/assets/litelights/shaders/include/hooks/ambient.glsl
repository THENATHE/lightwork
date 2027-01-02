#ifndef LITELIGHTS_HOOK_AMBIENT_GLSL
#define LITELIGHTS_HOOK_AMBIENT_GLSL

// Vibrancy's Smooth vanilla light and Global Illumination on near terrain, from its light volume and,
// with Ray Traced, the light kept on surfaces. Vibrancy draws Sodium's terrain with variants of the
// pipelines that have LITE_AMBIENT_HOOK and what is on (SMOOTH_LIGHT, BOUNCED_LIGHT, TRACED_LIGHT)
// defined and the volume's textures bound (its AmbientTerrain). In every other pipeline these
// functions do nothing and declare nothing.
//
// Only the lookup is Vibrancy's. The host keeps the light model, so shadows, water, snow and fog are
// drawn as without it. Uses nothing of LiteLights', so the vanilla main calls it too.
#if defined(LITE_AMBIENT_HOOK) && !defined(OIT_ALPHA_ONLY)

layout(location = 9) in vec3 v_AmbientPosition;
layout(location = 10) flat in vec3 v_AmbientTile;

#include <vibrancy:ambient_lookup.glsl>

#endif

// Before the lightmap is read: moves the light coordinate (0..240) to the smooth light's, and returns
// how much stronger block light is there than the lightmap has it.
float lite_ambient_coord(inout vec2 lightCoord, vec3 cameraRelative, vec3 normal) {
#if defined(LITE_AMBIENT_HOOK) && defined(SMOOTH_LIGHT) && !defined(OIT_ALPHA_ONLY)
    float blockGain;
    lightCoord = roundLight((lightCoord + 8.0) / 256.0, normal, cameraRelative, blockGain) * 256.0 - 8.0;
    return blockGain;
#else
    return 1.0;
#endif
}

#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT) && !defined(OIT_ALPHA_ONLY)
vec3 lite_keptBounce;
#endif

// Before the shadows: reads the bounced light that lite_ambient_bounce adds after them. That is three numbers to keep
// through the sun's ray, where all it takes to look them up is eight.
void lite_read_ambient_bounce(vec3 cameraRelative, vec3 normal) {
#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT) && !defined(OIT_ALPHA_ONLY)
    lite_keptBounce = bouncedLight(normal, cameraRelative);
#endif
}

#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT) && !defined(OIT_ALPHA_ONLY)
// How much of the sky's cool tint the shade here gives up to what bounces into it (lite_shade_neutral in lighting.glsl).
float lite_ambient_neutral_shade() {
    return neutralShade(lite_keptBounce);
}
#endif

// After the shadows have taken their part: adds bounced light, more of it the darker the place is, so
// it fills shadows and leaves what is lit. facing is lite_light_facing: sides turned away from the light get theirs as well.
vec3 lite_ambient_bounce(vec3 light, vec3 normal, float facing) {
#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT) && !defined(OIT_ALPHA_ONLY)
    return addBouncedLight(light, lite_keptBounce, normal, facing);
#else
    return light;
#endif
}

#endif
