#version 330
#extension GL_ARB_separate_shader_objects : require

// Lightwork's sky, drawn over vanilla's sky pass and before the terrain. Output is premultiplied
// (blended with ONE, ONE_MINUS_SRC_ALPHA): alpha 0 adds light over vanilla's sky (sun, moon,
// stars), alpha 1 replaces it (the Realistic sky, the horizon haze).

#include <minecraft:fog.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:post_common.glsl>
#include <lightwork:smooth_gradients.glsl>
#include <lightwork:skyfog/atmosphere.glsl>
#include <lightwork:skyfog/celestial.glsl>
#ifdef LIGHTWORK_SKY_MAP
#include <lightwork:reflections/sky_map_pass.glsl>
#endif

#ifndef LIGHTWORK_SKY_MAP
layout(location = 0) in vec2 clipPosition;
#endif

layout(location = 0) out vec4 fragColor;

// Puts a colour over what is there so far, by coverage, in premultiplied form.
vec4 lightwork_over(vec4 below, vec3 color, float coverage) {
    return vec4(below.rgb * (1.0 - coverage) + color * coverage, below.a * (1.0 - coverage) + coverage);
}

// The Realistic sky: from the horizon colour (the haze, which carries the sunset) up to the
// zenith colour, with a tight bright ring around the sun. Below the horizon it darkens toward the
// ground's own shade of the haze.
vec3 lightwork_realistic_sky(vec3 direction) {
    vec3 horizon = lightwork_horizon_color(direction);
    float up = max(direction.y, 0.0);
    vec3 sky = mix(horizon, LightworkSkyZenith.rgb, smoothstep(0.0, 1.0, pow(up, 0.55)));
    float towardSun = max(dot(direction, LightworkSunDirection.xyz), 0.0);
    sky += LightworkSunGlow.rgb * 0.5 * pow(towardSun, 48.0);
    if (direction.y < 0.0) {
        sky = horizon * mix(1.0, 0.6, smoothstep(0.0, -0.35, direction.y));
    }
    return sky;
}

// How much of the haze colour covers the sky near the horizon: all of it below, fading out by
// about 15 degrees up. Distant land fades to this same colour, so the two meet without a seam.
float lightwork_horizon_band(vec3 direction) {
    return exp(-max(direction.y, 0.0) * 9.0);
}

void main() {
    // The same line of sight the level is drawn with, view bobbing and nausea included.
    #ifdef LIGHTWORK_SKY_MAP
    vec3 direction = lightwork_sky_map_direction(gl_FragCoord.xy);
    #else
    vec3 direction = lightwork_view_direction(clipPosition * 0.5 + 0.5);
    #endif
    vec4 sky = vec4(0.0);
    bool ownFog = lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG);
    bool end = LightworkCameraBlock.w == LIGHTWORK_DIMENSION_END;

    if (lightwork_feature(LIGHTWORK_FEATURE_REALISTIC_SKY)) {
        sky = vec4(ownFog ? lightwork_realistic_sky(direction) : mix(FogColor.rgb, LightworkSkyZenith.rgb, smoothstep(0.0, 1.0, pow(max(direction.y, 0.0), 0.55))), 1.0);
    }

    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_SKY)) {
        // Rain hides the sky's lights, as it does in vanilla.
        float clear = 1.0 - LightworkWeather.x;
        vec3 lights = lightwork_sun(direction) + lightwork_moon(direction);
        float starlight = LightworkSkyZenith.a * clear;
        if (starlight > 0.0) {
            vec3 stars = lightwork_stars(direction);
            if (LightworkTime.z <= 0.0) {
                if (lightwork_feature(LIGHTWORK_FEATURE_SHOOTING_STARS)) {
                    stars += lightwork_shooting_star(direction);
                }
                if (lightwork_feature(LIGHTWORK_FEATURE_METEOR_SHOWER)) {
                    stars += lightwork_meteor_shower(direction);
                }
            }
            // Stars don't show through the sun and moon squares.
            lights += stars * starlight * step(dot(lights, vec3(1.0)), 0.0);
        }
        // Below the horizon there is only ground.
        float aboveHorizon = smoothstep(-0.02, 0.01, direction.y);
        sky.rgb += lights * clear * aboveHorizon;
        if (LightworkTime.z > 0.0) {
            // Previewed falling stars and meteor showers show even while it really rains, like the
            // other sky events. The shower's flag is only set while it is the one previewed.
            vec3 previewed = vec3(0.0);
            if (lightwork_feature(LIGHTWORK_FEATURE_METEOR_SHOWER)) {
                previewed = lightwork_meteor_shower(direction);
            } else if (lightwork_feature(LIGHTWORK_FEATURE_SHOOTING_STARS)) {
                previewed = lightwork_shooting_star(direction);
            }
            sky.rgb += previewed * max(LightworkSkyZenith.a, 0.5) * aboveHorizon;
        }
    }

    if (end) {
        if (LightworkEndTint.a > 0.0) {
            float azimuth = atan(direction.z, direction.x);
            float time = LightworkTime.y;
            float height = direction.y - 0.12 - 0.05 * sin(azimuth * 2.0 + time * 0.03);
            float band = exp(-height * height / 0.032);
            float waves = 0.55 + 0.45 * sin(azimuth * 5.0 + time * 0.07 + 1.5 * sin(azimuth * 3.0 - time * 0.05));
            float pulse = 0.8 + 0.2 * sin(time * 0.4);
            vec3 aura = mix(vec3(0.42, 0.18, 0.62), vec3(0.16, 0.46, 0.55), 0.5 + 0.5 * sin(azimuth * 2.0 - time * 0.02));
            sky.rgb += aura * band * waves * pulse * LightworkEndTint.a * 0.75;
        }
        if (ownFog && lightwork_feature(LIGHTWORK_FEATURE_HAZE)) {
            sky = lightwork_over(sky, LightworkHazeColor.rgb, 0.7 * exp(-abs(direction.y) * 6.0));
        }
    } else if (ownFog) {
        sky = lightwork_over(sky, lightwork_horizon_color(direction), lightwork_horizon_band(direction));
        // A storm hides the sky itself.
        sky = lightwork_over(sky, LightworkStormFog.rgb, LightworkSkyInfo.w);
    } else if (lightwork_feature(LIGHTWORK_FEATURE_REALISTIC_SKY)) {
        // Vanilla fog: meet vanilla's fog colour at the horizon instead.
        sky = lightwork_over(sky, FogColor.rgb, lightwork_horizon_band(direction));
        // There is no storm cover without Lightwork's fog, so this is only a Dynamic cloud the
        // camera is inside, closing the sky to its colour as vanilla's fog closes the land.
        sky = lightwork_over(sky, LightworkStormFog.rgb, LightworkSkyInfo.w);
    }

    if (!end) {
        // Lightning lights the cloud deck from within; through the gaps the sky glows with it.
        sky.rgb += lightwork_flash_sky(direction);
    }

    if (lightwork_feature(LIGHTWORK_FEATURE_SKY_OCCLUDER)) {
        // Since 26.4 vanilla closes the sky with its sky occluder, drawn just before this layer,
        // which fades it into the fog colour between two angles: from 1 to 8 degrees below the
        // horizon in the open, from 40 down to 20 degrees above it under water, and from 15 down to
        // 10 below the world's floor. This layer fades out over the same band so the occluder shows
        // through.
        sky *= 1.0 - lightwork_sky_occluded(direction);
    }
    #ifdef LIGHTWORK_SKY_MAP
    fragColor = lightwork_finish_sky_map(sky, direction);
    #else
    fragColor = vec4(lightwork_smooth_gradient(sky.rgb), sky.a);
    #endif
}
