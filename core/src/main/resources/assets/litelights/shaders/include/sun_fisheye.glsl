#ifndef LITELIGHTS_SUN_FISHEYE_GLSL
#define LITELIGHTS_SUN_FISHEYE_GLSL

// How the maps of a Realtime sun (api.SunShadows) spend their texels: whoever draws one and whoever
// reads it goes through this. Takes -1..1 and returns -1..1, giving the camera's surroundings most
// of the map: at a size of 4096 and a reach of 256 blocks, a block has 128 texels next to the
// camera, 15 at a distance of 32 blocks and half a one at the edge.
const float LITE_SUN_FISHEYE_POWER = 15.0;

vec3 lite_sun_fisheye(vec3 position) {
    vec3 away = abs(position);
    return sign(position) * (((1.0 + LITE_SUN_FISHEYE_POWER) * away) / (1.0 + LITE_SUN_FISHEYE_POWER * away));
}

// The way back, from a place on the map.
vec3 lite_sun_unfisheye(vec3 mapped) {
    return mapped / (1.0 + LITE_SUN_FISHEYE_POWER - LITE_SUN_FISHEYE_POWER * abs(mapped));
}

// How much larger a texel is at this position than one that was spread evenly.
float lite_sun_fisheye_texel(vec2 position) {
    float stretch = 1.0 + LITE_SUN_FISHEYE_POWER * max(abs(position.x), abs(position.y));
    return stretch * stretch / (1.0 + LITE_SUN_FISHEYE_POWER);
}

#endif
