#ifndef LITELIGHTS_REFLECTIONS_SKY_MAP_PASS_GLSL
#define LITELIGHTS_REFLECTIONS_SKY_MAP_PASS_GLSL

// Has skyfog/sky.fsh draw the left half of LiteReflections: the same sky in every direction above the horizon, over
// what the game itself draws there, with the clouds in alpha and without the sun (reflections/sky.glsl says why).

#include <litelights:reflections/layout.glsl>
#include <litelights:water/uniforms.glsl>

#define lite_sun(direction) vec3(0.0)

uniform sampler2D InClouds;

layout(push_constant) uniform SkyMapValues {
    vec4 CloudMap;  // xy the corner of the clouds' map from above, camera-relative; z its width in blocks; w how far there are clouds
};

vec4 lite_finish_sky_map(vec4 sky, vec3 direction) {
    vec3 game = mix(LiteWaterHorizonColor.rgb, LiteWaterSkyColor.rgb, smoothstep(0.02, 0.45, direction.y) * LiteWaterSkyColor.a);
    float cover = 0.0;
    if (LiteReflectionClouds.x > 0.0 && LiteReflectionClouds.y > 0.0 && direction.y > 0.01) {
        vec2 place = direction.xz * (LiteReflectionClouds.x / direction.y);
        vec2 uv = (place - CloudMap.xy) / CloudMap.z;
        if (all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)))) {
            cover = (1.0 - texture(InClouds, uv).r) * (1.0 - smoothstep(CloudMap.w * 0.75, CloudMap.w, length(place)));
        }
    }
    return vec4(sky.rgb + game * (1.0 - sky.a), cover);
}

#endif
