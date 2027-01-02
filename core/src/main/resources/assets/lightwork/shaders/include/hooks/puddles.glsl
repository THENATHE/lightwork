#ifndef LIGHTWORK_HOOK_PUDDLES_GLSL
#define LIGHTWORK_HOOK_PUDDLES_GLSL

// Owned by the rain099 stream (puddles, include/weather/puddles.glsl). Called by the terrain
// fragment shaders (vanilla's and Sodium's) after lighting and the water hook, before the
// light-post hook and fog, in world passes only. Leaves every surface that can't hold a puddle
// untouched, and costs one uniform test while there are none.
//
// Only the terrain shaders (they name their atlas sampler in LIGHTWORK_HOST_BLOCK_ATLAS, and include
// pixel lock and the material texture by now) have the real version; it reads the rain tops through
// the water stream's LightworkFluidData, so it adds no texture unit (docs/ARCHITECTURE.md, "Texture units").
#if defined(LIGHTWORK_PIXEL_LOCK_GLSL) && defined(LIGHTWORK_MATERIAL_GLSL) && defined(LIGHTWORK_HOST_BLOCK_ATLAS)
#include <lightwork:late_derivatives.glsl>
#include <lightwork:weather/puddles.glsl>

void lightwork_puddles(inout vec4 color, LightworkSurface surface) {
    if (LightworkPuddles.x <= 0.0) {
        return;
    }
    // Derivatives first, while every invocation is still running the same code.
    vec3 dpdx = lightwork_late_dx(surface.position, 4.0);
    vec3 dpdy = lightwork_late_dy(surface.position, 4.0);
    lightwork_puddle_surface(color, surface, dpdx, dpdy);
}

#else

void lightwork_puddles(inout vec4 color, LightworkSurface surface) {
}

#endif

#endif
