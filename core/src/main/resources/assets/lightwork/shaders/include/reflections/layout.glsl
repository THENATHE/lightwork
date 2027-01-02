#ifndef LIGHTWORK_REFLECTIONS_LAYOUT_GLSL
#define LIGHTWORK_REFLECTIONS_LAYOUT_GLSL

// Where things are in LightworkReflections, the one texture the Screen-space and Ray Traced reflections add
// (render.feature.reflections.ReflectionMaps draws it):
//
//   left half    the sky above the horizon, folded into a square: rgb without the sun, a how much cloud
//   right half   how near and how far the opaque scene is in each tile of the screen (rg, in blocks of view
//                depth), and under that the same for eight by eight tiles
const int LIGHTWORK_SKY_MAP_SIZE = 512;
const ivec2 LIGHTWORK_TILES_AT = ivec2(512, 0);
const ivec2 LIGHTWORK_TILES_SIZE = ivec2(512, 384);
const ivec2 LIGHTWORK_BLOCKS_AT = ivec2(512, 384);
const int LIGHTWORK_TILES_PER_BLOCK = 8;

// The upper half of an octahedron, turned by 45 degrees so that it fills the square.
vec2 lightwork_sky_map_place(vec3 direction) {
    vec3 up = vec3(direction.x, max(direction.y, 0.0), direction.z);
    vec2 folded = up.xz / max(abs(up.x) + up.y + abs(up.z), 1.0e-5);
    vec2 place = folded.x * 0.5 + 0.5 + vec2(folded.y, -folded.y) * 0.5;
    // half a texel from the edge, beyond which the tiles are
    return 0.5 + place * float(LIGHTWORK_SKY_MAP_SIZE - 1);
}

vec3 lightwork_sky_map_direction(vec2 texel) {
    vec2 place = (texel - 0.5) / float(LIGHTWORK_SKY_MAP_SIZE - 1) * 2.0 - 1.0;
    vec2 folded = vec2(place.x + place.y, place.x - place.y) * 0.5;
    return normalize(vec3(folded.x, 1.0 - abs(folded.x) - abs(folded.y), folded.y));
}

#endif
