#ifndef LITELIGHTS_WIND_GLSL
#define LITELIGHTS_WIND_GLSL

// The wind that grass, plants and leaves sway in (hooks/vegetation.glsl), as a function of a place and the time.
// Apart from the vertex shaders, which move what sways, the pass that sends shadow rays once the world is drawn
// (post/shadow_mask.fsh) asks it where a leaf or a plant it sees stands without wind.

#include <litelights:frame.glsl>

// LiteFeatureValuesD.y: the wind's heading in radians, from particles-weather's Wind, so plants lean
// the way the rain and dust blow. It turns slowly and never jumps.
// LiteFeatureValuesD.z: which sway switches are on (bits below), 0 when none is.
// LiteFeatureValuesD.w: amplitude scale, 1 normally (QA raises it to make the anchoring obvious).
const int LITE_SWAY_GRASS = 1;
const int LITE_SWAY_PLANTS = 2;
const int LITE_SWAY_LEAVES = 4;

// Beyond this the motion is under a pixel at 1440p, so it fades out and far vertices skip the work.
const float LITE_SWAY_FADE_START = 64.0;
const float LITE_SWAY_FADE_END = 96.0;

// Tips of short grass move about 1.5 texture pixels in calm weather; leaves about half a pixel.
const float LITE_SWAY_PLANT_AMPLITUDE = 0.09;
const float LITE_SWAY_LEAF_AMPLITUDE = 0.035;

// The wind repeats every 256 blocks and every hour. Every spatial frequency below is a whole number
// of cycles per 256 blocks and every time frequency a whole number of cycles per hour, so wrapping
// the world position to 256 and the clock to 3600 s (LiteTime.y) never shows as a jump.
const float LITE_WIND_PERIOD_BLOCKS = 256.0;
const float LITE_WIND_PERIOD_SECONDS = 3600.0;
const float LITE_TAU = 6.28318530718;

vec2 lite_wind_wave(vec2 cyclesPerPeriod) {
    return cyclesPerPeriod * (LITE_TAU / LITE_WIND_PERIOD_BLOCKS);
}

vec3 lite_wind_wave3(vec3 cyclesPerPeriod) {
    return cyclesPerPeriod * (LITE_TAU / LITE_WIND_PERIOD_BLOCKS);
}

float lite_wind_rate(float cyclesPerHour) {
    return cyclesPerHour * (LITE_TAU / LITE_WIND_PERIOD_SECONDS);
}

// The prevailing wind: the world's wind direction, and gust bands that roll across the land at
// four to five blocks a second. Returns xy = direction, z = gust strength 0.1..1.
vec3 lite_wind_gust(vec2 worldXZ, float seconds) {
    float heading = LiteFeatureValuesD.y;
    vec2 direction = vec2(cos(heading), sin(heading));
    float wave = 0.6 * sin(dot(lite_wind_wave(vec2(5.0, 2.0)), worldXZ) - lite_wind_rate(378.0) * seconds)
        + 0.4 * sin(dot(lite_wind_wave(vec2(3.0, 7.0)), worldXZ) - lite_wind_rate(429.0) * seconds);
    return vec3(direction, 0.55 + 0.45 * wave);
}

// How grass and plants bend, per block of height: a lean with the wind that swings back and forth,
// plus a smaller sideways flutter. Their wavelengths (about ten blocks) put neighbouring plants
// out of step while the corners of one plant move nearly together, so its texture barely
// stretches. Horizontal only.
vec3 lite_wind_plant(vec3 world, float seconds) {
    vec3 gust = lite_wind_gust(world.xz, seconds);
    vec2 across = vec2(-gust.y, gust.x);
    float swing = sin(dot(lite_wind_wave(vec2(19.0, 13.0)), world.xz) + lite_wind_rate(1260.0) * seconds);
    float flutter = sin(dot(lite_wind_wave(vec2(-17.0, 23.0)), world.xz) + lite_wind_rate(1776.0) * seconds);
    vec2 bend = gust.xy * gust.z * (0.55 + 0.45 * swing) + across * gust.z * 0.2 * flutter;
    return vec3(bend.x, 0.0, bend.y);
}

// How leaves move: a gentle three-dimensional shimmer that depends on height too, so a canopy
// ripples rather than sliding as one piece.
vec3 lite_wind_leaves(vec3 world, float seconds) {
    vec3 gust = lite_wind_gust(world.xz, seconds);
    float along = sin(dot(lite_wind_wave3(vec3(23.0, 17.0, 31.0)), world) + lite_wind_rate(917.0) * seconds);
    float lift = sin(dot(lite_wind_wave3(vec3(-19.0, 37.0, 27.0)), world) + lite_wind_rate(1318.0) * seconds);
    float across = sin(dot(lite_wind_wave3(vec3(29.0, -23.0, -41.0)), world) + lite_wind_rate(1121.0) * seconds);
    vec2 horizontal = gust.xy * (0.4 + 0.6 * along) + vec2(-gust.y, gust.x) * 0.5 * across;
    return vec3(horizontal.x, 0.4 * lift, horizontal.y) * gust.z;
}

// How strongly things sway at a place, by how far it is from the camera and by the weather.
float lite_sway_strength(vec3 cameraRelative) {
    float fade = 1.0 - smoothstep(LITE_SWAY_FADE_START, LITE_SWAY_FADE_END, length(cameraRelative));
    // A little stronger in rain, more again in thunder.
    float weather = 1.0 + 0.35 * LiteWeather.x + 0.35 * LiteWeather.y;
    return fade * weather * LiteFeatureValuesD.w;
}

// How far the wind moves a plant that stands at a place, camera-relative, for each block of its height.
vec3 lite_plant_lean(vec3 cameraRelative) {
    vec3 world = vec3(LiteCameraBlock.xyz & ivec3(255)) + lite_block_local(cameraRelative);
    return lite_wind_plant(world, LiteTime.y) * (LITE_SWAY_PLANT_AMPLITUDE * lite_sway_strength(cameraRelative));
}

// How far the wind has moved a point of a leaf block that stands at a place without it, camera-relative.
vec3 lite_leaf_sway(vec3 cameraRelative) {
    if ((int(LiteFeatureValuesD.z) & LITE_SWAY_LEAVES) == 0) {
        return vec3(0.0);
    }
    float strength = lite_sway_strength(cameraRelative);
    if (strength <= 0.0) {
        return vec3(0.0);
    }
    vec3 world = vec3(LiteCameraBlock.xyz & ivec3(255)) + lite_block_local(cameraRelative);
    return lite_wind_leaves(world, LiteTime.y) * (LITE_SWAY_LEAF_AMPLITUDE * strength);
}

#endif
