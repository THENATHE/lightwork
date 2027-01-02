#ifndef LIGHTWORK_WATER_REFLECTION_GLSL
#define LIGHTWORK_WATER_REFLECTION_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:water/uniforms.glsl>
#ifdef LIGHTWORK_REFLECTIONS
#include <lightwork:reflections/world.glsl>
#endif

// What a mirror shows with Simple reflections: the sky's colour above the fog's at the horizon, and the
// sun or moon. Nothing of the world is looked for. The other kinds are in reflections/world.glsl, and
// take their shade from here. Only water and ice call these.

bool lightwork_scene_copy_valid() {
#ifdef LIGHTWORK_REFLECTS_LAST_FRAME
    return false;
#endif
    return textureSize(LightworkScene, 0).x > 1;
}

float lightwork_water_sky_visibility(vec2 lightCoord) {
    return smoothstep(0.35, 0.95, lightCoord.y / 240.0);
}

// The sky a reflected ray sees when it leaves the screen without hitting anything: the sky above
// the fog colour at the horizon.
vec3 lightwork_water_sky_colour(vec3 direction) {
    float up = clamp(direction.y, 0.0, 1.0);
    return mix(LightworkWaterHorizonColor.rgb, LightworkWaterSkyColor.rgb, smoothstep(0.02, 0.45, up) * LightworkWaterSkyColor.a);
}

// The sun's reflection along a reflected ray: the disc, as large as the one in the sky (LightworkUpscale.w), and a wide sheen.
vec3 lightwork_water_sun(vec3 direction) {
#ifdef LIGHTWORK_REFLECTIONS
    return lightwork_reflected_sun(direction);
#endif
    float toSun = max(dot(direction, LightworkSunDirection.xyz), 0.0);
    float sun = pow(toSun, 1400.0 / (LightworkUpscale.w * LightworkUpscale.w)) * 6.0 + pow(toSun, 48.0) * 0.18;
    return LightworkSunColor.rgb * sun * LightworkSunColor.a * LightworkWaterSkyColor.a * (1.0 - 0.85 * LightworkWeather.x);
}

vec3 lightwork_water_sky(vec3 direction) {
    return lightwork_water_sky_colour(direction) + lightwork_water_sun(direction);
}

// Shade on a mirror (water, ice). Seen from near the surface water is mostly reflected sky, so
// unless the reflection is shaded too, a shadow all but vanishes there. A shaded spot reflects the
// sky with the share of sky light a shadow takes from land (Darkness and Extra darkness, the same
// ShadowDepth), cooler with the Relit model as land in shade is, and shows none of the sun's
// reflection. Objects the reflection finds on screen keep their own light. visibility is the
// shadow lookup (1 lit), facing how much the surface faces the light. Returns the sky's
// multiplier in rgb and the sun's in a.
vec4 lightwork_mirror_shade(float visibility, float facing) {
    float strength = LightworkShadowParams.x * LightworkShadowFade.y;
    if (!lightwork_world_pass() || !lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) || strength <= 0.0) {
        return vec4(1.0);
    }
    float missing = clamp((1.0 - visibility) * facing, 0.0, 1.0);
    float sky = 1.0 - LightworkShadowParams.y * strength * missing;
    vec3 tint = vec3(1.0);
    if (lightwork_feature(LIGHTWORK_FEATURE_ENHANCED_SHADOWS)) {
        tint = mix(vec3(1.0), LightworkAmbientColor.rgb, missing * strength);
    }
    return vec4(tint * sky, 1.0 - missing);
}

// The sky and sun on a mirror, shaded (see lightwork_mirror_shade).
vec3 lightwork_water_shaded_sky(vec3 direction, vec4 shade) {
    return lightwork_water_sky_colour(direction) * shade.rgb + lightwork_water_sun(direction) * shade.a;
}

#endif
