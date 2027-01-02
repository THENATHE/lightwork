#version 460
#extension GL_ARB_separate_shader_objects : require

// Smooths far land whose blocks are about as small as a pixel (render.feature.farterrain.land.FarSmoothing). There a pixel shows
// one of many blocks, a snowy top here and a rock's side there, and another one as soon as the view moves by part of a pixel, so
// distant land sparkled in motion. Here each pixel takes in those round it. Reads a copy of the target and its depth, the far
// water's included; every pixel that stays as it is is discarded, and the alpha (the emissive mask) is written back as it was.

#include <lightwork:post_common.glsl>
#include <lightwork:smooth_gradients.glsl>

layout(push_constant) uniform FarSmoothValues {
    vec4 FarBlocks;             // x where far land starts (horizontal blocks), y how many pixels a block spans one block away, z the fewest pixels a block of far land spans, as they grow with the distance; w unused
};

uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// From none at LIGHTWORK_FAR_LARGE_BLOCK pixels to a block (FarSmoothing.LARGE_BLOCK) to all the way at LIGHTWORK_FAR_SMALL_BLOCK, and
// from there to LIGHTWORK_FAR_TINY_BLOCK it reaches out from one pixel to two.
const float LIGHTWORK_FAR_LARGE_BLOCK = 3.0;
const float LIGHTWORK_FAR_SMALL_BLOCK = 1.5;
const float LIGHTWORK_FAR_TINY_BLOCK = 1.0;
const int LIGHTWORK_FAR_MOST_REACH = 2;
// TAA and FSR 3 gather the land over many frames themselves, each of them drawn aside by part of a pixel, so with them blocks
// may be this much smaller before they need smoothing, and one pixel out is enough.
const float LIGHTWORK_FAR_GATHERED = 2.0;

bool lightwork_far_gathered() {
    return LightworkJitter.xy != vec2(0.0);
}

// How many pixels wide far land's blocks are where a pixel has this depth, as far as smoothing goes.
float lightwork_far_block_pixels(float depth) {
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    float ndcZ = depth;
#else
    float ndcZ = depth * 2.0 - 1.0;
#endif
    // The inverse matrix's last row gives one over the distance.
    float nearness = LightworkInverseViewProjection[2][3] * ndcZ + LightworkInverseViewProjection[3][3];
    return max(FarBlocks.y * nearness, FarBlocks.z) * (lightwork_far_gathered() ? LIGHTWORK_FAR_GATHERED : 1.0);
}

float lightwork_far_smoothing(float blockPixels) {
    return 1.0 - smoothstep(LIGHTWORK_FAR_SMALL_BLOCK, LIGHTWORK_FAR_LARGE_BLOCK, blockPixels);
}

// Every pixel counts by how much it is smoothed itself, so neither the sky nor land close by runs into the land behind.
vec3 lightwork_far_smoothed(ivec2 pixel, float blockPixels) {
    float wide = lightwork_far_gathered() ? 0.0 : 1.0 - smoothstep(LIGHTWORK_FAR_TINY_BLOCK, LIGHTWORK_FAR_SMALL_BLOCK, blockPixels);
    int reach = wide > 0.0 ? LIGHTWORK_FAR_MOST_REACH : 1;
    float shares[3] = float[](1.0, mix(0.5, 0.8, wide), 0.4 * wide);
    ivec2 last = textureSize(SceneDepth, 0) - 1;
    vec3 total = vec3(0.0);
    float weights = 0.0;
    for (int y = -LIGHTWORK_FAR_MOST_REACH; y <= LIGHTWORK_FAR_MOST_REACH; y++) {
        for (int x = -LIGHTWORK_FAR_MOST_REACH; x <= LIGHTWORK_FAR_MOST_REACH; x++) {
            if (max(abs(x), abs(y)) > reach) {
                continue;
            }
            ivec2 at = clamp(pixel + ivec2(x, y), ivec2(0), last);
            float depth = texelFetch(SceneDepth, at, 0).r;
            if (depth <= 0.0) {
                continue;
            }
            float weight = shares[abs(x)] * shares[abs(y)] * lightwork_far_smoothing(lightwork_far_block_pixels(depth));
            total += texelFetch(SceneColor, at, 0).rgb * weight;
            weights += weight;
        }
    }
    return total / max(weights, 1.0e-4);
}

// The depth of the land round a pixel of sky that is part of a crack between two faces, one or two pixels long: land on all
// sides but for one pixel at most. 0 for the open sky.
float lightwork_far_crack_depth(ivec2 pixel) {
    ivec2 last = textureSize(SceneDepth, 0) - 1;
    float furthest = 1.0;
    int sky = 0;
    for (int i = 0; i < 9; i++) {
        float depth = texelFetch(SceneDepth, clamp(pixel + ivec2(i % 3, i / 3) - 1, ivec2(0), last), 0).r;
        if (depth > 0.0) {
            furthest = min(furthest, depth);
        } else {
            sky++;
        }
    }
    return sky <= 2 ? furthest : 0.0;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(SceneDepth, pixel, 0).r;
    bool crack = depth <= 0.0;
    if (crack) {
        depth = lightwork_far_crack_depth(pixel);
    }
    if (depth <= 0.0) {
        discard;
    }
    float blockPixels = lightwork_far_block_pixels(depth);
    float smoothing = lightwork_far_smoothing(blockPixels);
    if (smoothing <= 0.0 || length(lightwork_position_from_depth(texCoord, depth).xz) < FarBlocks.x) {
        discard;
    }
    vec4 scene = texelFetch(SceneColor, crack ? max(pixel - ivec2(1, 0), ivec2(0)) : pixel, 0);
    fragColor = vec4(lightwork_smooth_gradient(mix(scene.rgb, lightwork_far_smoothed(pixel, blockPixels), smoothing)), scene.a);
}
