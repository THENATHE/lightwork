// For shaders that draw over the terrain that is on screen. They include sodium:globals.glsl first.
#include <vibrancy:terrain_vertex.glsl>
#include <litelights:terrain_parts.glsl>
#ifdef LITE_TERRAIN_SWAY
#include <litelights:hooks/vegetation.glsl>
#endif

// Where the vertex is on screen, relative to the camera: added up in the same order as in the terrain's own shader and moved
// by the same wind, so that depth matches. Shadows go by where it is without wind, as that is how it casts them.
vec3 terrainPosition(vec3 regionOrigin) {
    vec3 position = (_vert_position + (regionOrigin + sectionOffset())) - u_CameraOffset;
#ifdef LITE_TERRAIN_SWAY
    vec3 unmoved = position;
    position += lite_vegetation_offset(unmoved, _vert_tex_diffuse_coord, _vert_tex_diffuse_coord_bias);
    position += lite_hanging_offset(unmoved);
#endif
    return position;
}
