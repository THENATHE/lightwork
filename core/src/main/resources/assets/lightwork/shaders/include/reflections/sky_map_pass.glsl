#ifndef LIGHTWORK_REFLECTIONS_SKY_MAP_PASS_GLSL
#define LIGHTWORK_REFLECTIONS_SKY_MAP_PASS_GLSL

// Has skyfog/sky.fsh draw the left half of LightworkReflections: the same sky in every direction above the horizon, over
// what the game itself draws there, with the clouds in alpha and without the sun (reflections/sky.glsl says why).

#include <lightwork:reflections/layout.glsl>
#include <lightwork:water/uniforms.glsl>

#define lightwork_sun(direction) vec3(0.0)

uniform sampler2D InClouds;

layout(push_constant) uniform SkyMapValues {
    vec4 CloudMap;  // xy the corner of the clouds' map from above, camera-relative; z its width in blocks; w how far there are clouds
};

vec4 lightwork_finish_sky_map(vec4 sky, vec3 direction) {
    vec3 game = mix(LightworkWaterHorizonColor.rgb, LightworkWaterSkyColor.rgb, smoothstep(0.02, 0.45, direction.y) * LightworkWaterSkyColor.a);
    float cover = 0.0;
    if (LightworkReflectionClouds.x > 0.0 && LightworkReflectionClouds.y > 0.0 && direction.y > 0.01) {
        vec2 place = direction.xz * (LightworkReflectionClouds.x / direction.y);
        vec2 uv = (place - CloudMap.xy) / CloudMap.z;
        if (all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)))) {
            cover = (1.0 - texture(InClouds, uv).r) * (1.0 - smoothstep(CloudMap.w * 0.75, CloudMap.w, length(place)));
        }
    }
    return vec4(sky.rgb + game * (1.0 - sky.a), cover);
}

#endif
