#ifndef LIGHTWORK_SUN_FISHEYE_GLSL
#define LIGHTWORK_SUN_FISHEYE_GLSL

// How the lighting module's maps of the sky's light (its SkyShadowMapProvider) spend their texels: whoever draws
// one and whoever reads it goes through this. Takes -1..1 and returns -1..1, giving the camera's surroundings most
// of the map: at a size of 4096 and a reach of 256 blocks, a block has 128 texels next to the
// camera, 15 at a distance of 32 blocks and half a one at the edge.
const float LIGHTWORK_SUN_FISHEYE_POWER = 15.0;

vec3 lightwork_sun_fisheye(vec3 position) {
    vec3 away = abs(position);
    return sign(position) * (((1.0 + LIGHTWORK_SUN_FISHEYE_POWER) * away) / (1.0 + LIGHTWORK_SUN_FISHEYE_POWER * away));
}

#endif
