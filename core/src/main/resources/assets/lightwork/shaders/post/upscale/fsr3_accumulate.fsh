#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:upscale/fsr3.glsl>
#include <lightwork:smooth_gradients.glsl>

// FSR 3, at the window size: the upscale itself (docs/FSR-DESIGN.md). Each window pixel reprojects
// last frame's upscaled picture, upsamples this frame's jittered render pixels round it with a
// Lanczos kernel, clips the history to their colour box (unless a lock or the luma instability
// says the history knows better), and blends the two by how much each has accumulated. Writes the
// next history (colour and lock) and, without sharpening, the finished picture.
//
// Ported from AMD's FidelityFX SDK 1.1.4, FSR 3.1.4 upscaler (fsr3upscaler/ffx_fsr3upscaler_accumulate.h,
// ffx_fsr3upscaler_upsample.h, ffx_fsr3upscaler_reproject.h, ffx_fsr3upscaler_sample.h), the 32-bit
// path with the reference Lanczos for the history and the approximate one for the upsample, as AMD
// builds it for GPUs without its LUT permutation. Copyright (C) 2024 Advanced Micro Devices, Inc.
// MIT licence; the full text ships in the jar as META-INF/AMD-FidelityFX-LICENSE.txt.
//
// What differs from AMD's compute pass: AMD reads each pixel's new lock from a window-size texture
// that its reactivity pass scattered into, and clears it after; here the lock is gathered from the
// render pixel whose sample lands in this window pixel (fsr_render_pixel_landing_in), which is the
// same value with nothing to clear. LDR input and exposure 1: AMD's HDR tonemap round trip and its
// exposure multiplies are left out.

uniform sampler2D ColorSampler;
uniform sampler2D DilatedMotionSampler;
uniform sampler2D DilatedMasksSampler;
uniform sampler2D HistorySampler;
uniform sampler2D FarthestDepthSampler;
uniform sampler2D LumaInstabilitySampler;
uniform sampler2D LockStrengthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 historyOut;   // RGBA16F: colour, lock
#ifndef FSR3_SHARPEN
layout(location = 1) out vec4 fragColor;    // the window's picture, when RCAS doesn't follow
#endif

struct RectificationBox {
    vec3 center;
    vec3 spread;
    vec3 aabbMin;
    vec3 aabbMax;
    float weight;
};

void box_add(inout RectificationBox box, vec3 color, float weight) {
    vec3 weighted = color * weight;
    box.aabbMin = min(box.aabbMin, color);
    box.aabbMax = max(box.aabbMax, color);
    box.center += weighted;
    box.spread += color * weighted;
    box.weight += weight;
}

// The weighted mean and standard deviation of the box's samples.
void box_finish(inout RectificationBox box) {
    box.weight = abs(box.weight) > FSR_FP32_MIN ? box.weight : 1.0;
    box.center /= box.weight;
    box.spread /= box.weight;
    box.spread = sqrt(abs(box.spread - box.center * box.center));
}

// Lanczos 2 for the four texels round a point t of the way from the second to the third, adding up to
// 1. Written out for all four at once: with s = sin(pi t / 2) and c = cos(pi t / 2), the two sines of
// each are s and c again, and the factors they share fall out of the sum.
vec4 lanczos_weights(float t) {
    t = clamp(t, 1.0e-4, 1.0 - 1.0e-4);
    float s = sin(1.5707963267948966 * t);
    float c = cos(1.5707963267948966 * t);
    vec4 distances = vec4(1.0 + t, t, 1.0 - t, 2.0 - t);
    vec4 weights = vec4(-c, s, c, -s) / (distances * distances);
    return weights / (weights.x + weights.y + weights.z + weights.w);
}

vec4 history_texel(ivec2 pixel, ivec2 size) {
    return texelFetch(HistorySampler, clamp(pixel, ivec2(1), size - 2), 0);
}

// Last frame's picture at uv: AMD's 4x4 reference Lanczos 2, held within the four nearest texels (its
// HistorySample, with Lanczos2 and the clamp to one texel inside the edge).
vec4 history_sample(vec2 uv, ivec2 size) {
    vec2 position = uv * vec2(size) - 0.5;
    // While the camera stands still the picture is wanted right where its texels are, and the filter would
    // give back the one texel.
    vec2 nearest = round(position);
    if (all(lessThan(abs(position - nearest), vec2(1.0 / 512.0)))) {
        return history_texel(ivec2(nearest), size);
    }
    vec4 across = lanczos_weights(fract(position.x));
    vec4 down = lanczos_weights(fract(position.y));
    ivec2 base = ivec2(floor(clamp(position, vec2(0.0), vec2(size - 1))));

    vec4 color = vec4(0.0);
    vec4 lowest = vec4(FSR_FP16_MAX);
    vec4 highest = vec4(-FSR_FP16_MAX);
    for (int row = 0; row < 4; row++) {
        ivec2 second = base + ivec2(0, row - 1);
        vec4 c0 = history_texel(second - ivec2(1, 0), size);
        vec4 c1 = history_texel(second, size);
        vec4 c2 = history_texel(second + ivec2(1, 0), size);
        vec4 c3 = history_texel(second + ivec2(2, 0), size);
        color += (across.x * c0 + across.y * c1 + across.z * c2 + across.w * c3) * down[row];
        if (row == 1 || row == 2) {
            lowest = min(lowest, min(c1, c2));
            highest = max(highest, max(c1, c2));
        }
    }
    return clamp(color, lowest, highest);
}

// The window pixel's new lock: from the render pixel whose sample lands in it, if one does.
float new_lock(ivec2 windowPixel) {
    ivec2 renderPixel = fsr_render_pixel_landing_in(windowPixel);
    return renderPixel.x < 0 ? 0.0 : texelFetch(LockStrengthSampler, renderPixel, 0).r;
}

// Some graphics cards round down when they write half floats. The history is written again in every frame, and
// wherever it isn't one flat colour that made it darker by a quarter of a step of the picture.
vec3 nearest_half(vec3 color) {
    vec3 unit = exp2(floor(log2(max(color, vec3(1.0 / 16384.0)))) - 10.0);
    return floor(color / unit + 0.5) * unit;
}

void main() {
    ivec2 windowPixel = ivec2(gl_FragCoord.xy);
    ivec2 renderSize = fsr_render_size();
    ivec2 upscaleSize = fsr_upscale_size();

    // AMD's InitPassData.
    vec2 windowUv = (vec2(windowPixel) + 0.5) / Sizes.zw;
    vec2 jitteredRenderUv = windowUv + fsr_jitter() / Sizes.xy;
    vec2 renderSampleUv = fsr_clamp_uv(jitteredRenderUv, renderSize);
    vec2 motion = texelFetch(DilatedMotionSampler, ivec2(windowUv * Sizes.xy), 0).xy;
    float velocity = fsr_4k_velocity(motion);
    vec2 reprojectedUv = windowUv + motion;
    bool existingSample = fsr_is_uv_inside(reprojectedUv);
    float lumaInstability = textureLod(LumaInstabilitySampler, fsr_clamp_uv(windowUv, renderSize), 0.0).r;
    float farthestDepth = textureLod(FarthestDepthSampler, fsr_clamp_uv(jitteredRenderUv, renderSize / 2), 0.0).r;
    bool newSample = !existingSample || fsr_frame_index() == 0.0;
    vec4 masks = textureLod(DilatedMasksSampler, renderSampleUv, 0.0);
    float reactive = clamp(masks[FSR_REACTIVE], 0.0, 1.0);
    float disoccluded = clamp(masks[FSR_DISOCCLUSION], 0.0, 1.0);
    float shadingChange = clamp(masks[FSR_SHADING_CHANGE], 0.0, 1.0);
    float accumulation = clamp(masks[FSR_ACCUMULATION], 0.0, 1.0);
    accumulation *= float(round(accumulation * 100.0) > 1.0);

    vec3 historyColor = vec3(0.0);
    float lock = 0.0;
    if (existingSample && !newSample) {
        // AMD's ReprojectHistoryColor (history size = upscale size; it never changes without a reset).
        vec4 reprojected = history_sample(reprojectedUv, upscaleSize);
        historyColor = fsr_rgb_to_ycocg(reprojected.rgb);
        lock = reprojected.a;
    }

    // AMD's UpdateLockStatus.
    lock *= float(!newSample);
    float lifetimeDecreaseFactor = max(shadingChange, max(reactive, disoccluded));
    lock = max(0.0, lock - lifetimeDecreaseFactor * FSR_LOCK_MAX);
    float lockContribution = clamp(clamp(lock - FSR_LOCK_THRESHOLD, 0.0, 1.0) * (FSR_LOCK_MAX - FSR_LOCK_THRESHOLD), 0.0, 1.0);
    float newLockIntensity = new_lock(windowPixel) * (1.0 - max(shadingChange * 0.0, reactive));
    lock = max(0.0, min(lock + newLockIntensity, FSR_LOCK_MAX));
    lock = max(0.0, lock - (0.1 / fsr_jitter_sequence_length()) * (1.0 - lifetimeDecreaseFactor));
    lock *= float(fsr_is_uv_inside(windowUv - motion));

    // AMD's ComputeBaseAccumulationWeight.
    float historyWeight = min(accumulation,
        mix(accumulation, 0.15, clamp(max(0.0, velocity * fsr_velocity_factor()) / 0.5, 0.0, 1.0)));

    // AMD's ComputeUpsampledColorAndWeight: the 3x3 render pixels round this window pixel.
    vec2 outputPosition = (vec2(windowPixel) + 0.5) * fsr_downscale_factor();
    ivec2 inputPixel = ivec2(floor(outputPosition));
    vec2 unjitteredInput = (vec2(inputPixel) + 0.5) - fsr_jitter();
    vec2 baseOffset = unjitteredInput - outputPosition;
    bool initialSample = accumulation == 0.0;

    float kernelBiasMax = min(1.99, 1.0 + (1.0 / fsr_downscale_factor().x - 1.0));
    float kernelBiasMin = max(1.0, (1.0 + kernelBiasMax) * 0.3);
    float kernelBiasWeight = min(1.0 - disoccluded * 0.5, min(1.0 - shadingChange, clamp(historyWeight * 5.0, 0.0, 1.0)));
    float kernelBias = mix(kernelBiasMin, kernelBiasMax, kernelBiasWeight);

    // Distances, weights and whether a sample is on the screen are the same along each row and column.
    vec3 squaredAcross = baseOffset.x + vec3(-1.0, 0.0, 1.0);
    vec3 squaredDown = baseOffset.y + vec3(-1.0, 0.0, 1.0);
    squaredAcross *= squaredAcross;
    squaredDown *= squaredDown;
    vec3 onScreenAcross = vec3(inputPixel.x > 0, 1.0, inputPixel.x < renderSize.x - 1);
    vec3 onScreenDown = vec3(inputPixel.y > 0, 1.0, inputPixel.y < renderSize.y - 1);
    vec3 boxAcross = exp(-2.3 * squaredAcross) * onScreenAcross;
    vec3 boxDown = exp(-2.3 * squaredDown) * onScreenDown;

    vec3 upsampledColor = vec3(0.0);
    float upsampledWeight = 0.0;
    RectificationBox box = RectificationBox(vec3(0.0), vec3(0.0), vec3(FSR_FP16_MAX), vec3(-FSR_FP16_MAX), 0.0);
    for (int row = 0; row < 3; row++) {
        for (int column = 0; column < 3; column++) {
            ivec2 samplePixel = inputPixel + ivec2(column, row) - 1;
            vec3 sampleColor = fsr_rgb_to_ycocg(max(vec3(0.0),
                texelFetch(ColorSampler, clamp(samplePixel, ivec2(0), renderSize - 1), 0).rgb));
            float weight = onScreenAcross[column] * onScreenDown[row]
                * fsr_lanczos2_approx_sq((squaredAcross[column] + squaredDown[row]) * kernelBias * kernelBias);
            upsampledColor += sampleColor * weight;
            upsampledWeight += weight;
            box_add(box, sampleColor, boxAcross[column] * boxDown[row]);
        }
    }
    box_finish(box);
    upsampledWeight *= float(upsampledWeight > FSR_EPSILON);
    if (upsampledWeight > FSR_EPSILON) {
        upsampledColor /= upsampledWeight;
        upsampledWeight *= FSR_AVERAGE_LANCZOS_WEIGHT_PER_FRAME;
        upsampledColor = clamp(upsampledColor, box.aabbMin, box.aabbMax);
    }
    if (initialSample) {
        upsampledColor = box.center;
        upsampledWeight = 1.0;
        historyWeight = 0.0;
    }

    // AMD's RectifyHistory.
    float boxScaleT = max(clamp(velocity / 20.0, 0.0, 1.0),
                      max(clamp(0.75 - farthestDepth / 20.0, 0.0, 1.0),
                      max(1.0 - accumulation,
                      max(sqrt(reactive), shadingChange))));
    vec3 scaledSpread = box.spread * vec3(1.7, 1.0, 1.0) * mix(3.0, 1.0, boxScaleT);
    vec3 clampedSpread = max(scaledSpread, vec3(1.193e-7));
    vec3 transformedHistory = (historyColor - box.center) / clampedSpread;
    if (length(transformedHistory) > 1.0) {
        vec3 clippedHistory = normalize(transformedHistory) * scaledSpread + box.center;
        float historyContribution = max(lumaInstability, lockContribution) * accumulation * (1.0 - disoccluded);
        historyColor = mix(clippedHistory, historyColor, clamp(historyContribution, 0.0, 1.0));
    }

    // AMD's Accumulate.
    historyWeight *= float(historyWeight > FSR_FP16_MIN);
    historyWeight = max(FSR_EPSILON, historyWeight + upsampledWeight);
    float alpha = clamp(upsampledWeight / historyWeight, 0.0, 1.0);
    historyColor = fsr_ycocg_to_rgb(mix(historyColor, upsampledColor, alpha));
    historyColor = max(historyColor, vec3(0.0));

    historyOut = vec4(nearest_half(historyColor), lock);
#ifndef FSR3_SHARPEN
    fragColor = vec4(lightwork_smooth_gradient(historyColor), 1.0);
#endif
}
