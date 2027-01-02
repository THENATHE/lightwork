// What terrain looks like, for lights on it: what lies on it, and the water in Lightwork's colours. Its texture is
// u_BlockTex, which has to be declared before this.
#include <lightwork:terrain_parts.glsl>
#define LIGHTWORK_HOST_BLOCK_ATLAS u_BlockTex
#ifdef TRANSLUCENT
#define LIGHTWORK_SURFACE_COLOUR_WATER
#endif
#include <lightwork:surface_colour.glsl>
#include <lightwork:corner_shade.glsl>

// Returns whether snow or leaves hide the block. How much of a puddle there is is in lightwork_puddled. The derivatives are the
// caller's, so that this can be used after an early return.
bool coverTerrain(inout vec4 color, vec4 vertexColor, vec3 viewPosition, vec3 positionDx, vec3 positionDy, vec3 normal, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec2 lightCoord) {
    vec2 atlasTexels = vec2(textureSize(LIGHTWORK_HOST_BLOCK_ATLAS, 0));
    lightwork_find_texel(texCoord * atlasTexels, texCoordDx * atlasTexels, texCoordDy * atlasTexels, positionDx, positionDy);
#ifdef TRANSLUCENT
#ifdef LIGHTWORK_TERRAIN_WATER
    lightwork_water_colour(color, vertexColor, viewPosition, positionDx, positionDy, normal, texCoord, texCoordDx, texCoordDy);
#endif
#elif defined(LIGHTWORK_TERRAIN_CAUSTICS)
    lightwork_surface_colour(color, vertexColor, viewPosition, positionDx, positionDy, normal, texCoord, lightCoord);
#endif
    return lightwork_covered > 0.0;
}

#ifdef FAUX_PBR
#include <lightwork:covered_surface.glsl>
#endif
