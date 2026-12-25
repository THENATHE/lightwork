#ifndef LITELIGHTS_REFLECTIONS_SKY_GLSL
#define LITELIGHTS_REFLECTIONS_SKY_GLSL

#include <litelights:frame.glsl>
#include <litelights:water/uniforms.glsl>
#include <litelights:reflections/layout.glsl>
#include <litelights:skyfog/celestial.glsl>

// What the Screen-space and Ray Traced reflections have behind everything: the sky as the mod draws it, from
// LiteReflections. The sun isn't in there but worked out where it is needed, so that shade on the surface can
// leave it out and its edge stays sharp.

// A plain gradient until there is a map, and for what lies under the horizon.
vec3 lite_plain_sky(vec3 direction) {
    return mix(LiteWaterHorizonColor.rgb, LiteWaterSkyColor.rgb, smoothstep(0.02, 0.45, direction.y) * LiteWaterSkyColor.a);
}

vec4 lite_sky_map(vec3 direction) {
    return textureLod(LiteReflections, lite_sky_map_place(direction) / vec2(textureSize(LiteReflections, 0)), 0.0);
}

// The sky in a direction, seen from a point: the clouds are near enough to be somewhere else from there.
vec3 lite_reflected_sky(vec3 position, vec3 direction) {
    if (textureSize(LiteReflections, 0).x <= 1) {
        return lite_plain_sky(direction);
    }
    vec3 sky = lite_sky_map(direction).rgb;
    if (direction.y < 0.0) {
        return sky * mix(1.0, 0.55, smoothstep(0.0, -0.3, direction.y));
    }
    float above = LiteReflectionClouds.x - position.y;
    if (LiteReflectionClouds.y > 0.0 && above > 0.0 && direction.y > 0.02) {
        float cover = lite_sky_map(normalize(position + direction * (above / direction.y))).a;
        vec3 underside = LiteReflectionCloudColour.rgb * mix(vec3(0.74, 0.78, 0.86), LiteHazeColor.rgb * 1.1, 0.35) * 0.8;
        sky = mix(sky, underside, cover * LiteReflectionClouds.y * smoothstep(0.02, 0.12, direction.y));
    }
    return sky;
}

// The sun in a mirror. Where the game draws its own, which has no shape here, a spot of light stands in for it.
vec3 lite_reflected_sun(vec3 direction) {
    float shown = LiteSunColor.a * LiteWaterSkyColor.a * (1.0 - 0.85 * LiteWeather.x);
    if (shown <= 0.0) {
        return vec3(0.0);
    }
    float toSun = max(dot(direction, LiteSunDirection.xyz), 0.0);
    vec3 glow = LiteSunColor.rgb * pow(toSun, 48.0) * 0.12;
    if (lite_feature(LITE_FEATURE_LITE_SKY)) {
        return (lite_sun(direction) * 1.6 + glow) * shown;
    }
    return (LiteSunColor.rgb * pow(toSun, 1400.0 / (LiteUpscale.w * LiteUpscale.w)) * 6.0 + glow) * shown;
}

#endif
