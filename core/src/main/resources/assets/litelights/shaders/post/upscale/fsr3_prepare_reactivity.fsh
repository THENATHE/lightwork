#version 330
#extension GL_ARB_separate_shader_objects : require
#extension GL_ARB_texture_gather : require

#include <litelights:upscale/fsr3_depth.glsl>
#include <litelights:upscale/fsr_gather.glsl>

// FSR 3, at the render size: how far each pixel's history can be trusted (docs/FSR-DESIGN.md).
// Writes AMD's four dilated masks (reactive, disocclusion, shading change, accumulation), the
// next accumulation, and the strength of a new lock on thin features.
//
// Ported from AMD's FidelityFX SDK 1.1.4, FSR 3.1.4 upscaler (fsr3upscaler/ffx_fsr3upscaler_prepare_reactivity.h).
// Copyright (C) 2024 Advanced Micro Devices, Inc. MIT licence; the full text ships in the jar as
// META-INF/AMD-FidelityFX-LICENSE.txt.
//
// What differs from AMD's compute pass:
// - Disocclusion. AMD compares this pixel's depth with the "reconstructed previous depth", which
//   its first pass scatters with atomics: the nearest depth of whatever reprojects onto each
//   texel. Here the surface's own depth as last frame's camera saw it is compared with last
//   frame's dilated depth, gathered at the same bilinear footprint with AMD's thresholds. For the
//   camera motion that is all LiteLights' motion vectors carry, both ask whether something nearer
//   stood there last frame; this one also catches the trail a moving mob leaves, which AMD's
//   reconstruction misses without per-object motion.
// - New locks. AMD scatters each pixel's lock strength into the window pixel its sample lands in.
//   Here it is written at the render pixel (lockStrengthOut) and fsr3_accumulate.fsh gathers it
//   from the one render pixel that lands in each window pixel, which is the same value.
// - AMD's transparency and composition mask, which nothing here draws, isn't read.

uniform sampler2D DilatedDepthSampler;
uniform sampler2D PreviousDilatedDepthSampler;
uniform sampler2D DilatedMotionSampler;
uniform sampler2D ReactiveMaskSampler;
uniform sampler2D ShadingChangeSampler;
uniform sampler2D PreviousAccumulationSampler;
uniform sampler2D CurrentLumaSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 dilatedMasksOut;    // RGBA8: reactive, disocclusion, shading change, accumulation
layout(location = 1) out vec4 accumulationOut;    // R8: accumulation for the next frame
layout(location = 2) out vec4 lockStrengthOut;    // R8: strength of a new lock, 0 when below 1 %

// AMD's constant for the depth separation that counts as a different surface.
const float DEPTH_SEPARATION = 1.37e-05;

float disocclusion(vec2 uv, vec2 motion, float nearestDeviceDepth, float viewDepthNow) {
    if (!fsr_previous_depth_valid()) {
        return 0.0;
    }
    float threshold = fsr_reconstructed_depth_motion_threshold(min(viewDepthNow, FSR_FP16_MAX));
    motion *= float(fsr_4k_velocity(motion) > threshold);
    ivec2 renderSize = fsr_render_size();
    // The same point as last frame's camera saw it: the depth to look for in last frame's depths.
    float expected = fsr_previous_position_of(uv, nearestDeviceDepth).z;

    FsrBilinear footprint = fsr_bilinear(uv + motion, renderSize);
    float result = 0.0;
    float weightSum = 0.0;
    bool potential = true;
    for (int index = 0; index < 4 && potential; index++) {
        ivec2 texel = fsr_clamp_load(footprint.basePixel, fsr_bilinear_offset(index), renderSize);
        float weight = footprint.weights[index];
        if (weight > FSR_RECONSTRUCTED_DEPTH_BILINEAR_WEIGHT_THRESHOLD) {
            float before = fsr_previous_view_depth(texelFetch(PreviousDilatedDepthSampler, texel, 0).r);
            float difference = expected - before;
            potential = potential && difference > FSR_FP32_MIN;
            if (potential) {
                float halfViewportDiagonal = length(Sizes.xy * 0.5);
                float required = DEPTH_SEPARATION * halfViewportDiagonal * max(expected, before);
                result += clamp(required / difference, 0.0, 1.0) * weight;
                weightSum += weight;
            }
        }
    }
    return potential && weightSum > 0.0 ? clamp(1.0 - result / weightSum, 0.0, 1.0) : 0.0;
}

// AMD's ComputeMotionDivergence: how much the motion here disagrees with the motion where it came from.
// AMD reads at the reprojected pixel unclamped, where an out-of-range read gives 0 in its APIs; GLSL
// leaves that undefined, so the read is clamped. A still pixel scores 0, as AMD's velocity factor
// makes it, without dividing by its zero velocity.
float motion_divergence(vec2 uv, vec2 motion, float viewDepthNow) {
    float velocity = fsr_4k_velocity(motion);
    if (velocity <= 0.0) {
        return 0.0;
    }
    ivec2 reprojectedPixel = clamp(ivec2((uv + motion) * Sizes.xy), ivec2(0), fsr_render_size() - 1);
    float reprojectedDepth = fsr_view_depth(texelFetch(DilatedDepthSampler, reprojectedPixel, 0).r);
    vec2 reprojectedMotion = texelFetch(DilatedMotionSampler, reprojectedPixel, 0).xy;
    float reprojectedVelocity = fsr_4k_velocity(reprojectedMotion);
    float distanceFactor = fsr_min_divided_by_max(reprojectedDepth, viewDepthNow);
    float velocityFactor = clamp(velocity / 10.0, 0.0, 1.0);
    return (1.0 - clamp(reprojectedVelocity / velocity, 0.0, 1.0)) * distanceFactor * velocityFactor;
}

float dilated_reactive_mask(ivec2 pixel) {
    // the four squares of 2x2 around the pixel's corners are its 3x3
    vec4 most = max(max(fsr_gather_around(ReactiveMaskSampler, pixel), fsr_gather_around(ReactiveMaskSampler, pixel + ivec2(1, 0))),
                    max(fsr_gather_around(ReactiveMaskSampler, pixel + ivec2(0, 1)), fsr_gather_around(ReactiveMaskSampler, pixel + 1)));
    return max(max(most.x, most.y), max(most.z, most.w)) * fsr_reactiveness_scale();
}

float shading_change(vec2 uv) {
    vec2 changeUv = fsr_clamp_uv(uv - fsr_jitter() / Sizes.xy, fsr_shading_change_size());
    return clamp(textureLod(ShadingChangeSampler, changeUv, 0.0).r * fsr_shading_change_scale(), 0.0, 1.0);
}

// AMD's UpdateAccumulation: writes the next frame's accumulation and returns this frame's.
float update_accumulation(vec2 uv, vec2 motion, float disoccluded, float shadingChange) {
    vec2 reprojected = uv + motion;
    float accumulation = 0.0;
    if (fsr_is_uv_inside(reprojected)) {
        vec2 previousUv = fsr_clamp_uv(reprojected, fsr_render_size());
        accumulation = clamp(textureLod(PreviousAccumulationSampler, previousUv, 0.0).r, 0.0, 1.0);
    }
    accumulation = mix(accumulation, 0.0, shadingChange);
    accumulation = mix(accumulation, min(fsr_min_disocclusion_accumulation(), accumulation), disoccluded);
    accumulation *= float(round(accumulation * 100.0) > 1.0);
    accumulationOut = vec4(clamp(accumulation + fsr_accumulation_added_per_frame(), 0.0, 1.0), 0.0, 0.0, 0.0);
    return accumulation;
}

// AMD's ComputeThinFeatureConfidence: a one-pixel ridge or valley of luma that no 2x2 corner of the
// 3x3 explains, which is what a thin feature looks like while it is being undersampled.
float thin_feature_confidence(ivec2 pixel) {
    //  1 2 3
    //  4 0 5
    //  6 7 8
    float rows[9] = fsr_gather_3x3(CurrentLumaSampler, pixel);
    float center = rows[4];
    vec4 first = vec4(rows[0], rows[1], rows[2], rows[3]);
    vec4 last = vec4(rows[5], rows[6], rows[7], rows[8]);
    vec4 smallest = min(first, last);
    vec4 largest = max(first, last);
    float lumaMin = min(center, min(min(smallest.x, smallest.y), min(smallest.z, smallest.w)));
    float lumaMax = max(center, max(max(largest.x, largest.y), max(largest.z, largest.w)));
    // A flat 3x3 has no ridge (AMD's 0 / 0 comparison falls through to the same answer).
    if (lumaMax - lumaMin <= 0.0) {
        return 0.0;
    }

    float threshold = 0.9 * (lumaMax - lumaMin);
    bvec4 firstSimilar = lessThan(abs(first - center), vec4(threshold));
    bvec4 lastSimilar = lessThan(abs(last - center), vec4(threshold));
    smallest = min(mix(first, vec4(FSR_FP32_MAX), firstSimilar), mix(last, vec4(FSR_FP32_MAX), lastSimilar));
    largest = max(mix(first, vec4(0.0), firstSimilar), mix(last, vec4(0.0), lastSimilar));
    float dissimilarMin = min(min(smallest.x, smallest.y), min(smallest.z, smallest.w));
    float dissimilarMax = max(max(largest.x, largest.y), max(largest.z, largest.w));
    bool ridge = center > dissimilarMax || center < dissimilarMin;
    // A whole 2x2 corner like the centre means an edge or a flat area, not a thin feature.
    bool cornerAlike = firstSimilar.y && (firstSimilar.x && firstSimilar.w || firstSimilar.z && lastSimilar.x)
        || lastSimilar.z && (firstSimilar.w && lastSimilar.y || lastSimilar.x && lastSimilar.w);
    if (!ridge || cornerAlike) {
        return 0.0;
    }
    return 1.0 - lumaMin / lumaMax;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 uv = (vec2(pixel) + 0.5) / Sizes.xy;
    vec2 motion = texelFetch(DilatedMotionSampler, pixel, 0).xy;
    float nearestDeviceDepth = texelFetch(DilatedDepthSampler, pixel, 0).r;
    float viewDepthNow = fsr_view_depth(nearestDeviceDepth);

    float disoccluded = disocclusion(uv, motion, nearestDeviceDepth, viewDepthNow);
    float shadingChange = max(dilated_reactive_mask(pixel), shading_change(uv));
    float reactiveness = motion_divergence(uv, motion, viewDepthNow);
    float accumulation = update_accumulation(uv, motion, disoccluded, shadingChange);

    dilatedMasksOut = vec4(reactiveness, disoccluded, shadingChange, accumulation);
    float lockStrength = thin_feature_confidence(pixel);
    lockStrengthOut = vec4(lockStrength > 1.0 / 100.0 ? lockStrength : 0.0, 0.0, 0.0, 0.0);
}
