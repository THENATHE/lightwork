#version 330
#extension GL_ARB_separate_shader_objects : require
#extension GL_ARB_texture_gather : require

#include <litelights:upscale/fsr3_depth.glsl>
#include <litelights:upscale/fsr_gather.glsl>

// FSR 3, at half the render size: the first level of both of AMD's pyramids, which are built with
// SPD (its single-pass downsampler) in compute (docs/FSR-DESIGN.md).
//
// - Farthest depth, level 1: the mean over each 2x2 of the pixels' depth in metres. AMD's luminance
//   pyramid also carries log luma down to 1x1 for auto exposure; LiteLights' colour is already
//   exposed (sRGB [0, 1]) and FSR's own auto exposure is off, so only this level is ever read.
// - Shading change, level 0: for each pixel, the smallest signed relative difference between this
//   frame's five lumas around it and last frame's five where it was, both sorted, and its sign;
//   the mean of those over each 2x2.
//
// SPD reduces every level as the mean of 2x2 of the level above, so each level here is exactly
// what SPD's level is, without its group-shared memory and atomic counter.
//
// Ported from AMD's FidelityFX SDK 1.1.4, FSR 3.1.4 upscaler (fsr3upscaler/ffx_fsr3upscaler_luma_pyramid.h,
// ffx_fsr3upscaler_shading_change_pyramid.h). Copyright (C) 2024 Advanced Micro Devices, Inc. MIT
// licence; the full text ships in the jar as META-INF/AMD-FidelityFX-LICENSE.txt.

uniform sampler2D DepthSampler;
uniform sampler2D DilatedMotionSampler;
uniform sampler2D CurrentLumaSampler;
uniform sampler2D PreviousLumaSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 farthestDepthOut;   // R16F
layout(location = 1) out vec4 shadingChangeOut;   // RG16F: mean signed difference, mean sign

// A pixel and the four beside it.
const int SET_SIZE = 5;

void compare_swap(inout float samples[SET_SIZE], int i, int j) {
    float low = min(samples[i], samples[j]);
    samples[j] = max(samples[i], samples[j]);
    samples[i] = low;
}

// AMD's sorting network for five.
void sort_set(inout float samples[SET_SIZE]) {
    compare_swap(samples, 0, 3);
    compare_swap(samples, 1, 4);
    compare_swap(samples, 0, 2);
    compare_swap(samples, 1, 3);
    compare_swap(samples, 0, 1);
    compare_swap(samples, 2, 4);
    compare_swap(samples, 1, 2);
    compare_swap(samples, 3, 4);
    compare_swap(samples, 2, 3);
}

// Drops the first of a sorted set, whose last then counts for the place that came free too.
void drop_first(inout float samples[SET_SIZE], bool drops) {
    for (int index = 1; index < SET_SIZE; index++) {
        samples[index - 1] = drops ? samples[index] : samples[index - 1];
    }
}

// AMD's ComputeMinimumDifference: walks both sorted sets together for the pair closest in ratio.
// AMD keeps a place in each set and looks the values up there, which the graphics card does badly;
// here each set moves up instead, and the first of each are the ones to compare.
float minimum_difference(float current[SET_SIZE], float previous[SET_SIZE]) {
    float minimumDifference = FSR_FP16_MAX - 1.0;
    bool same = false;
    sort_set(current);
    sort_set(previous);
    if (min(current[SET_SIZE - 1], previous[SET_SIZE - 1]) <= FSR_FP32_MIN) {
        return 0.0;
    }
    for (int step = 0; step < SET_SIZE; step++) {
        float currentValue = current[0];
        float previousValue = previous[0];
        float difference = currentValue - previousValue;
        same = same || abs(difference) <= FSR_FP16_MIN;
        difference = sign(difference) * (1.0 - fsr_min_divided_by_max(currentValue, previousValue));
        minimumDifference = abs(difference) < abs(minimumDifference) ? difference : minimumDifference;
        drop_first(current, currentValue < previousValue);
        drop_first(previous, current[0] >= previousValue);
    }
    return same ? 0.0 : minimumDifference;
}

// AMD's ComputeDiff for one render pixel, with this frame's lumas around it.
float luma_difference(ivec2 pixel, float current[SET_SIZE]) {
    vec2 motion = texelFetch(DilatedMotionSampler, pixel, 0).xy;
    vec2 uv = (vec2(pixel) + 0.5) / Sizes.xy;
    vec2 reprojected = uv + fsr_previous_jitter() / Sizes.xy + motion;
    if (!fsr_is_uv_inside(reprojected)) {
        return 0.0;
    }
    ivec2 before = ivec2(floor(reprojected * Sizes.xy));
    vec4 upperLeft = max(fsr_gather_around(PreviousLumaSampler, before), FSR_EPSILON);
    vec4 lowerRight = max(fsr_gather_around(PreviousLumaSampler, before + 1), FSR_EPSILON);
    return minimum_difference(current, float[SET_SIZE](upperLeft.w, upperLeft.z, upperLeft.y, lowerRight.y, lowerRight.z));
}

void main() {
    ivec2 corner = ivec2(gl_FragCoord.xy) * 2;
    vec4 depths = fsr_gather_around(DepthSampler, corner + 1);
    float depthSum = fsr_view_depth(depths.x) + fsr_view_depth(depths.y) + fsr_view_depth(depths.z) + fsr_view_depth(depths.w);

    // The four pixels and what is beside them are a square of 4x4 lumas. The jitter is less than half a
    // pixel, so the sample AMD looks up for a pixel is always the pixel's own.
    vec4 upperLeft = max(fsr_gather_around(CurrentLumaSampler, corner), FSR_EPSILON);
    vec4 upperRight = max(fsr_gather_around(CurrentLumaSampler, corner + ivec2(2, 0)), FSR_EPSILON);
    vec4 lowerLeft = max(fsr_gather_around(CurrentLumaSampler, corner + ivec2(0, 2)), FSR_EPSILON);
    vec4 lowerRight = max(fsr_gather_around(CurrentLumaSampler, corner + ivec2(2, 2)), FSR_EPSILON);
    vec4 differences = vec4(
        luma_difference(corner, float[SET_SIZE](upperLeft.w, upperLeft.z, upperRight.z, upperLeft.y, lowerLeft.y)),
        luma_difference(corner + ivec2(1, 0), float[SET_SIZE](upperRight.z, upperLeft.w, upperRight.w, upperRight.x, lowerRight.x)),
        luma_difference(corner + ivec2(0, 1), float[SET_SIZE](lowerLeft.y, lowerLeft.x, lowerRight.x, upperLeft.w, lowerLeft.w)),
        luma_difference(corner + ivec2(1, 1), float[SET_SIZE](lowerRight.x, lowerLeft.y, lowerRight.y, upperRight.z, lowerRight.z)));

    farthestDepthOut = vec4(depthSum * 0.25, 0.0, 0.0, 0.0);
    shadingChangeOut = vec4(dot(differences, vec4(0.25)), dot(sign(differences), vec4(0.25)), 0.0, 0.0);
}
