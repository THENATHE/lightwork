#ifndef LIGHTWORK_REFLECTIONS_SKY_GLSL
#define LIGHTWORK_REFLECTIONS_SKY_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:water/uniforms.glsl>
#include <lightwork:reflections/layout.glsl>
#include <lightwork:skyfog/celestial.glsl>

// What the Screen-space and Ray Traced reflections have behind everything: the sky as the mod draws it, from
// LightworkReflections. The sun isn't in there but worked out where it is needed, so that shade on the surface can
// leave it out and its edge stays sharp.

// A plain gradient until there is a map, and for what lies under the horizon.
vec3 lightwork_plain_sky(vec3 direction) {
    return mix(LightworkWaterHorizonColor.rgb, LightworkWaterSkyColor.rgb, smoothstep(0.02, 0.45, direction.y) * LightworkWaterSkyColor.a);
}

vec4 lightwork_sky_map(vec3 direction) {
    return textureLod(LightworkReflections, lightwork_sky_map_place(direction) / vec2(textureSize(LightworkReflections, 0)), 0.0);
}

// The sky in a direction, seen from a point: the clouds are near enough to be somewhere else from there.
vec3 lightwork_reflected_sky(vec3 position, vec3 direction) {
    if (textureSize(LightworkReflections, 0).x <= 1) {
        return lightwork_plain_sky(direction);
    }
    vec3 sky = lightwork_sky_map(direction).rgb;
    if (direction.y < 0.0) {
        return sky * mix(1.0, 0.55, smoothstep(0.0, -0.3, direction.y));
    }
    float above = LightworkReflectionClouds.x - position.y;
    if (LightworkReflectionClouds.y > 0.0 && above > 0.0 && direction.y > 0.02) {
        float cover = lightwork_sky_map(normalize(position + direction * (above / direction.y))).a;
        vec3 underside = LightworkReflectionCloudColour.rgb * mix(vec3(0.74, 0.78, 0.86), LightworkHazeColor.rgb * 1.1, 0.35) * 0.8;
        sky = mix(sky, underside, cover * LightworkReflectionClouds.y * smoothstep(0.02, 0.12, direction.y));
    }
    return sky;
}

// The sun in a mirror. Where the game draws its own, which has no shape here, a spot of light stands in for it.
vec3 lightwork_reflected_sun(vec3 direction) {
    float shown = LightworkSunColor.a * LightworkWaterSkyColor.a * (1.0 - 0.85 * LightworkWeather.x);
    if (shown <= 0.0) {
        return vec3(0.0);
    }
    float toSun = max(dot(direction, LightworkSunDirection.xyz), 0.0);
    vec3 glow = LightworkSunColor.rgb * pow(toSun, 48.0) * 0.12;
    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_SKY)) {
        return (lightwork_sun(direction) * 1.6 + glow) * shown;
    }
    return (LightworkSunColor.rgb * pow(toSun, 1400.0 / (LightworkUpscale.w * LightworkUpscale.w)) * 6.0 + glow) * shown;
}

#endif
