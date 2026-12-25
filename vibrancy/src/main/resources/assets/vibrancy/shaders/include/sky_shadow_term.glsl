// The sky light counterpart of shadow_term.glsl:
// vec3 skyLightShadow(vec3 position, int flags)
// vec3 skyLightTint(vec3 left, vec3 right, float rightShare) for only what coloured glass and water do to the light
//
// With SHARED_SUN the world has the sun's shadows from LiteLights' shaders, and only the second one is there. The glass can be on
// two maps side by side then, a small step of the light apart, that are blended while it moves from one to the other.
#ifdef SHADOW_MAPS
#include <litelights:frame.glsl>
#include <vibrancy:shadow_map.glsl>

#ifndef SHARED_SUN
uniform sampler2D u_ShadowTex;
uniform sampler2D u_DynamicShadowTex;
uniform sampler2D u_DynamicTintTex;
uniform sampler2D u_DynamicTintDepthTex;
#endif
uniform sampler2D u_TranslucentColorTex;
uniform sampler2D u_TranslucentDepthTex;

const int FLAG_DYNAMIC = 1;
const int FLAG_TRANSLUCENT = 2;
const int FLAG_DYNAMIC_TINT = 4;
// Keeps surfaces from shadowing themselves. Depth goes through the fisheye as well, so this is a thirtieth of a block next to
// the camera and grows with distance like the map's pixels do, to about 0.7 blocks at 64 blocks.
const float SKY_SHADOW_OFFSET = 1e-3;

// Maps are square, side says which of two in the same texture.
vec4 sampleSkyMap(sampler2D map, vec2 coords, int side) {
    ivec2 size = textureSize(map, 0).yy;
    return fetchLinear(map, coords * vec2(size), ivec2(0), size - 1, ivec2(side * size.x, 0));
}

// reversed depth, larger is closer to the light
float depthOf(vec3 shadowPosition) {
    return 1.0 - shadowPosition.z + SKY_SHADOW_OFFSET;
}

vec3 tintOf(sampler2D colorMap, sampler2D depthMap, vec3 shadowPosition, int side) {
    if (sampleSkyMap(depthMap, shadowPosition.xy, side).r > depthOf(shadowPosition)) {
        vec4 tint = sampleSkyMap(colorMap, shadowPosition.xy, side);
        return mix(tint.rgb, vec3(1.0), tint.a);
    }

    return vec3(1.0);
}

vec3 skyLightTint(vec3 left, vec3 right, float rightShare) {
    vec3 light = tintOf(u_TranslucentColorTex, u_TranslucentDepthTex, left, 0);

    if (rightShare > 0.0) {
        light = mix(light, tintOf(u_TranslucentColorTex, u_TranslucentDepthTex, right, 1), rightShare);
    }

    return light;
}

#ifndef SHARED_SUN
vec3 skyLightShadow(vec3 position, int flags) {
    if ((flags & FLAG_DYNAMIC) != 0 && sampleSkyMap(u_DynamicShadowTex, position.xy, 0).r > depthOf(position)) {
        return vec3(0.0);
    }

    if (sampleSkyMap(u_ShadowTex, position.xy, 0).r > depthOf(position)) {
        return vec3(0.0);
    }

    vec3 light = vec3(1.0);

    if ((flags & FLAG_TRANSLUCENT) != 0) {
        light = tintOf(u_TranslucentColorTex, u_TranslucentDepthTex, position, 0);
    }

    if ((flags & FLAG_DYNAMIC_TINT) != 0) {
        light *= tintOf(u_DynamicTintTex, u_DynamicTintDepthTex, position, 0);
    }

    return light;
}
#endif
#endif
