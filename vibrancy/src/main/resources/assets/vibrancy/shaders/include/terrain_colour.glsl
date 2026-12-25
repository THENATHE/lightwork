// What terrain looks like, for lights on it: what lies on it, and the water in LiteLights' colours. Its texture is
// u_BlockTex, which has to be declared before this.
#include <litelights:terrain_parts.glsl>
#define LITE_HOST_BLOCK_ATLAS u_BlockTex
#ifdef TRANSLUCENT
#define LITE_SURFACE_COLOUR_WATER
#endif
#include <litelights:surface_colour.glsl>
#include <litelights:corner_shade.glsl>

// Returns whether snow or leaves hide the block. How much of a puddle there is is in lite_puddled. The derivatives are the
// caller's, so that this can be used after an early return.
bool coverTerrain(inout vec4 color, vec4 vertexColor, vec3 viewPosition, vec3 positionDx, vec3 positionDy, vec3 normal, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec2 lightCoord) {
    vec2 atlasTexels = vec2(textureSize(LITE_HOST_BLOCK_ATLAS, 0));
    lite_find_texel(texCoord * atlasTexels, texCoordDx * atlasTexels, texCoordDy * atlasTexels, positionDx, positionDy);
#ifdef TRANSLUCENT
#ifdef LITE_TERRAIN_WATER
    lite_water_colour(color, vertexColor, viewPosition, positionDx, positionDy, normal, texCoord, texCoordDx, texCoordDy);
#endif
#elif defined(LITE_TERRAIN_CAUSTICS)
    lite_surface_colour(color, vertexColor, viewPosition, positionDx, positionDy, normal, texCoord, lightCoord);
#endif
    return lite_covered > 0.0;
}

#ifdef FAUX_PBR
#include <vibrancy:covered_surface.glsl>
#endif
