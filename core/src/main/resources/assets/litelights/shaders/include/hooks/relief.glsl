#ifndef LITELIGHTS_HOOK_RELIEF_GLSL
#define LITELIGHTS_HOOK_RELIEF_GLSL

// Vibrancy's depth of textures (Surface relief: Deep) on near terrain. Like the ambient hook, only
// variants that Vibrancy makes of Sodium's pipelines have it (LITE_RELIEF_HOOK, its AmbientTerrain),
// and in every other pipeline these functions do nothing and declare nothing.
//
// It changes which texel of the block's texture a pixel shows and how much light gets into the
// hollows. Everything else (materials, snow, puddles, water, fog) stays at the face of the block.
#if defined(LITE_RELIEF_HOOK) && !defined(OIT_ALPHA_ONLY) && !defined(OIT_ACCUMULATE)
#include <vibrancy:relief.glsl>

Relief lite_relief;
#define LITE_RELIEF
#endif

// Right after the texture is read: shows the texel that is seen instead. Call from uniform control
// flow. tint is what the texture's colour was multiplied by.
void lite_relief_surface(inout vec4 color, sampler2D atlas, vec2 uv, vec4 tint, vec3 cameraRelative, vec3 normal) {
#ifdef LITE_RELIEF
    vec2 alongX = dFdx(uv);
    vec2 alongY = dFdy(uv);
    lite_relief = findRelief(uv, alongX, alongY, cameraRelative, dFdx(cameraRelative), dFdy(cameraRelative), normal);
    showRelief(color, lite_relief, atlas, uv, alongX, alongY, tint, normal);
#endif
}

// After leaves and snow were laid on the block, which fill its hollows: before is the colour without them.
void lite_relief_covered(vec3 before, vec3 after) {
#ifdef LITE_RELIEF
    if (lite_is_covered(before, after)) {
        flatten(lite_relief);
    }
#endif
}

// Leaves out what is looked through: a groove that goes around the edge of its block. After leaves and snow, which fill those.
void lite_relief_leave_open() {
#if defined(LITE_RELIEF) && defined(RELIEF_EDGES)
    if (lite_relief.isOpen) {
        discard;
    }
#endif
}

// How much of the sun's or moon's light the relief lets through, 1 where there is none.
float lite_relief_shadow(vec3 normal, vec3 toLight) {
#ifdef LITE_RELIEF
    return reliefShadow(lite_relief, normal, toLight);
#else
    return 1.0;
#endif
}

// The way the surface faces that is seen: the face's, or that of a side of the relief.
vec3 lite_relief_normal(vec3 normal) {
#ifdef LITE_RELIEF
    return lite_relief.isSide ? lite_relief.normal : normal;
#else
    return normal;
#endif
}

#endif
