// For shaders that draw over the terrain that is on screen. They include sodium:globals.glsl first.
#include <lightwork:terrain_vertex.glsl>
#include <lightwork:terrain_parts.glsl>
#ifdef LIGHTWORK_TERRAIN_SWAY
#include <lightwork:hooks/vegetation.glsl>
#endif

// Where the vertex is on screen, relative to the camera: added up in the same order as in the terrain's own shader and moved
// by the same wind, so that depth matches. Shadows, snow and the like go by where it is without wind.
vec3 terrainPosition(vec3 regionOrigin) {
    vec3 position = (_vert_position + (regionOrigin + sectionOffset())) - u_CameraOffset;
#ifdef LIGHTWORK_TERRAIN_SWAY
    vec3 unmoved = position;
    position += lightwork_vegetation_offset(unmoved, _vert_tex_diffuse_coord, _vert_tex_diffuse_coord_bias);
    position += lightwork_hanging_offset(unmoved);
#endif
    return position;
}
