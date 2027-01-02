#ifndef LITELIGHTS_LIGHT_POST_RAYS_SKY_GLSL
#define LITELIGHTS_LIGHT_POST_RAYS_SKY_GLSL

#include <litelights:depth_surface.glsl>

// Whether what a line of sight ends on, at this depth and camera-relative position, is the sky or a cloud. Clouds are in the
// level's depth like land. Of the world only mountain tops and what is built up there are as high, and the grid knows those;
// far land of that height lies past the grid and counts as cloud.
bool lite_rays_end_in_sky(float depth, vec3 position, vec3 direction) {
    if (depth <= 0.0) {
        return true;
    }
#ifdef LITE_GRID_RAYS
    return position.y > LiteWeather.w - 1.0 && lite_block_at(lite_block_local(position + direction * 0.05)) >= GRID_FIRST_CLEAR;
#else
    return false;
#endif
}

#endif
