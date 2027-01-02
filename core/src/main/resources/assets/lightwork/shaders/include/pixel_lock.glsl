#ifndef LIGHTWORK_PIXEL_LOCK_GLSL
#define LIGHTWORK_PIXEL_LOCK_GLSL

#include <lightwork:frame.glsl>

// Pixel lock: an effect on a surface is looked up at the centre of the texture texel it lies in, so
// it is constant across that texel and reads as part of the pixel art. On a block the texels are the
// ones of the texture drawn there, whatever their size: an ore at 32 beside a stone at 16 is locked
// to 32. Water has one grid for everything on it (lightwork_water_grid). Only shadows and the sunbeams'
// landing can be switched to smooth (LIGHTWORK_LOCK_*).
//
// All positions are camera-relative.

// The texel under this fragment, set by lightwork_find_texel (every
// host that locks to it asks through lightwork_shadow_position): the fragment's own place in the bound texture in
// texels, the world distance one texel covers along u and along v, and how many texels a screen pixel spans in
// the direction it spans fewest. What follows from these is worked out where it is asked for, as whatever is kept here
// takes registers from the first call to the last in every shader that draws the land.
vec2 lightwork_texelPlace = vec2(0.0);
vec3 lightwork_texelU = vec3(0.0);
vec3 lightwork_texelV = vec3(0.0);
float lightwork_texelsPerPixel = 0.0;

// Texture coordinate and position both run evenly over a flat face, so their screen derivatives say
// exactly how one moves with the other. uvDx and uvDy are in texels. The lamps' passes have the same
// in alignPixel (lightwork:pixel_alignment.glsl), without the limit on the move and for one position at
// a time.
void lightwork_find_texel(vec2 texel, vec2 uvDx, vec2 uvDy, vec3 posDx, vec3 posDy) {
    lightwork_texelPlace = texel;
    lightwork_texelsPerPixel = min(length(uvDx), length(uvDy));
    float determinant = uvDx.x * uvDy.y - uvDx.y * uvDy.x;
    if (abs(determinant) < 1.0e-10) {
        // One texel all over, or a face seen exactly edge on.
        lightwork_texelU = vec3(0.0);
        lightwork_texelV = vec3(0.0);
        return;
    }
    lightwork_texelU = (posDx * uvDy.y - posDy * uvDx.y) / determinant;
    lightwork_texelV = (posDy * uvDx.x - posDx * uvDy.x) / determinant;
}

// The texel's place in the bound texture.
ivec2 lightwork_texel() {
    return ivec2(floor(lightwork_texelPlace));
}

// The way from the fragment to the texel's centre.
vec3 lightwork_to_texel_centre() {
    vec2 toCentre = floor(lightwork_texelPlace) + 0.5 - lightwork_texelPlace;
    vec3 move = lightwork_texelU * toCentre.x + lightwork_texelV * toCentre.y;
    // Derivatives lose their meaning on faces seen almost edge on; no texel's centre is a block away.
    return move / max(1.0, length(move));
}

// Texels to a block of the texture under this fragment, for patterns that count texels across blocks.
// Derivatives are too rough to count a fine texture's texels exactly, so it is the nearest of the sizes
// packs come in: 16, 24, 32, 48, 64 and so on.
float lightwork_block_grid() {
    float texelLength = length(lightwork_texelU);
    if (texelLength < 1.0e-6) {
        return 16.0;
    }
    float texels = clamp(1.0 / texelLength, 1.0, 4096.0);
    float powerOfTwo = exp2(floor(log2(texels)));
    float ratio = texels / powerOfTwo;
    return powerOfTwo * (ratio < 1.25 ? 1.0 : ratio < 1.75 ? 1.5 : 2.0);
}

// Three random numbers, 0 to 1, for a whole-number place in the world: the same on every pixel of
// it, whatever is in place says about its neighbours. More numbers for the same place come with
// another salt.
vec3 lightwork_place_random(ivec3 place, ivec3 part, int salt) {
    uvec3 v = uvec3(place) * 1664525u + uvec3(part) * 1013904223u + uint(salt) * 2654435769u;
    // PCG3D (Jarzynski and Olano, "Hash Functions for GPU Rendering", JCGT 2020).
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    return vec3(v >> 8u) / 16777216.0;
}

// --- Water's grid -------------------------------------------------------------------------------

// Texels to a block of everything on top of water: the still water texture's in the packs in use,
// and on falling water's faces the flowing texture's (LightworkFeatureValuesD.x, PackResolution). Everything
// on the water shares it, and so does what the water leaves on the beach beside it, so foam keeps
// its pixels where it crosses from one to the other.
float lightwork_water_grid() {
    return float(int(LightworkFeatureValuesD.x + 0.5) & 4095);
}

// On a face of water: as above, unless the texture is laid several blocks wide or squeezed
// (Big Water's), which shows as twice as many or half as many texels as there should be, or more.
float lightwork_water_grid(vec3 axisNormal) {
    float grid = abs(axisNormal.y) > 0.5 ? lightwork_water_grid() : float(int(LightworkFeatureValuesD.x + 0.5) >> 12);
    float texelLength = length(lightwork_texelU);
    if (texelLength < 1.0e-6) {
        return grid;
    }
    float factor = log2(1.0 / (texelLength * grid));
    return abs(factor) < 0.75 ? grid : max(1.0, round(grid * exp2(round(factor))));
}

#endif
