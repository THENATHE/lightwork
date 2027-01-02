#ifndef LIGHTWORK_SURFACE_GLSL
#define LIGHTWORK_SURFACE_GLSL

#include <lightwork:frame.glsl>

// Everything a fragment shader knows about the surface it is shading, handed to the feature hooks.
struct LightworkSurface {
    vec3 position;        // camera-relative
    vec3 normal;          // unit, world orientation, facing the camera
    vec2 uv;              // texture coordinate (block atlas for terrain and block models)
    vec2 textureTexels;   // size of the bound texture in texels, for pixel lock
    vec2 lightCoord;      // vanilla UV2 as floats, 0..240 block and sky light
    int material;         // LIGHTWORK_MATERIAL_*, LIGHTWORK_MATERIAL_DEFAULT for entities
    float shadow;         // 1 lit, 0 shadowed (sun and mob maps combined)
    float facing;         // how much the surface faces the shadow-casting light, 0..1
    int kind;             // LIGHTWORK_SURFACE_*
};

// The light the host shaded this fragment with (the lightmap and the shadow), without the texture,
// the vertex colour's tint or its ambient occlusion: set by the terrain and block-model hosts before
// the hooks run, negative where a host doesn't say. The swash's foam is lit by it, so foam over a
// tinted block (a grass block's top is grey in the atlas, its green the vertex colour) is as bright
// as over sand.
vec3 lightwork_given_light = vec3(-1.0);

// What lies on the surface, for effects that belong to the block underneath, such as the glimmer of
// stone: 1 where snow or leaves do (set by the terrain shaders), and how much of it is under a puddle's water
// (weather/puddles.glsl). Terrain only, 0 elsewhere.
float lightwork_covered = 0.0;
float lightwork_puddled = 0.0;

// Whether snow or leaves changed the colour of a block, before and after them.
bool lightwork_is_covered(vec3 before, vec3 after) {
    vec3 change = abs(after - before);
    return max(change.r, max(change.g, change.b)) > 0.02;
}

const int LIGHTWORK_SURFACE_TERRAIN = 0;
const int LIGHTWORK_SURFACE_BLOCK_MODEL = 1;
const int LIGHTWORK_SURFACE_ENTITY = 2;
const int LIGHTWORK_SURFACE_ITEM = 3;

#endif
