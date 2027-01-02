#ifndef LIGHTWORK_HOOK_WATER_GLSL
#define LIGHTWORK_HOOK_WATER_GLSL

// Owned by the water stream. Called for every shaded terrain and block-model fragment after
// lighting and before fog. Changes color for water, ice and lava surfaces, and adds caustics on
// surfaces under water. Leaves other materials untouched.
//
// Every shader includes the hook files, vertex shaders too (for the vegetation hook), but only the
// terrain and block-model fragment shaders call this one. Those are the shaders that have both the
// material texture and pixel lock included by now; pixel lock uses screen derivatives, which a
// vertex shader can't compile, so its include guard doubles as the "fragment shader" test.
//
// lightwork_water_oit_alpha is the Improved Transparency alpha-only stages' part: those stages skip
// lighting and lightwork_water_surface, but must see the alpha the colour stage gives a water top face.
#if defined(LIGHTWORK_PIXEL_LOCK_GLSL) && defined(LIGHTWORK_MATERIAL_GLSL)
#include <lightwork:water/surface.glsl>

// Whether the hook reads the surface's shadow: the mirrors of water and ice are shaded by it.
bool lightwork_water_reads_shadow(vec2 uv, int material) {
    if (LightworkWaterFlags.x == 0) {
        return false;
    }
    return material == LIGHTWORK_MATERIAL_ICE
        || (lightwork_maybe_fluid_sprite(uv) && (lightwork_is_water_sprite(uv) || lightwork_is_ice_sprite(uv)));
}

// Whether the light under water may ripple on the surface, going by its height alone as lightwork_apply_caustics does first.
bool lightwork_may_have_caustics(LightworkSurface surface) {
    return LightworkWaterFlags.x != 0 && lightwork_water(LIGHTWORK_WATER_CAUSTICS) && surface.position.y <= lightwork_fluid_highest_surface() + 0.5;
}
#else
bool lightwork_water_reads_shadow(vec2 uv, int material) {
    return true;
}

void lightwork_water_surface(inout vec4 color, LightworkSurface surface) {
}

void lightwork_water_oit_alpha(inout vec4 color, LightworkSurface surface) {
}
#endif

#endif
