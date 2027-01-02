// What a ray through the block grid finds between a surface and a lamp.
#include <lightwork:grid_rays.glsl>

// Where the light that is looked at is, relative to the corner of the camera's block. Whoever asks for
// its shadow sets it first: grid rays go by places in the world, and everything else about a light by the way from it.
vec3 g_LightInGrid;
// The room around that light without anything in it that casts a shadow (lightwork_grid_lamp_is_clear). Only a shader
// that knows it of its lamps sets it.
int g_LightClear = 0;
// 0 for a lamp, which is in a block. 1 for a light that something carries, and 2 where whoever carries it casts no
// shadow from it (lightwork_grid_carried_light).
float g_LightCarried = 0.0;

// What a ray through the block grid finds between the surface and the light that is looked at.
float gridLightSeen(vec3 lightToFrag, vec3 normal) {
    vec3 point = g_LightInGrid + lightToFrag + normal * GRID_LIFT;
#if !defined(TERRAIN) && !defined(SURFACE_FROM_DEPTH)
    // a mob's own boxes in the grid don't shade it. A pass that goes by the depth has found out by itself what is a mob.
    lightwork_gridOnMover = true;
#endif
    return g_LightCarried > 0.5
            ? lightwork_grid_carried_light(g_LightInGrid, point, g_LightCarried > 1.5)
            : lightwork_grid_lamp(g_LightInGrid, point, g_LightClear);
}
