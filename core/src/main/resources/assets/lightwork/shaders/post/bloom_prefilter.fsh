#version 330
#extension GL_ARB_separate_shader_objects : require
#extension GL_ARB_texture_gather : require

#include <lightwork:post_common.glsl>

// First bloom step: the level, down to a quarter of the screen in each direction, keeping only
// emissive pixels (the mask in alpha, from glowing, lava and fire materials) and the very
// brightest pixels of the sky (the sun and moon). Each output texel reads its 4x4 block of screen pixels one by one:
// filtered reads would average marked and unmarked alpha and lose small lights like torches.
//
// Water drawn over lava replaces the lava's mark with its own alpha. Water's copy of the opaque
// scene (taken before translucent terrain) still has the lava's colour and mark; the alpha now in
// the scene says how much of it shows through. Translucent surfaces blend their alpha "over", so
// with the opaque alpha a0 and the alpha now a, the share still visible is (1 - a) / (1 - a0),
// through any number of layers. That share of the lava's own colour is the part that glows.

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D OpaqueColorSampler;   // water's scene copy: rgb is the opaque colour
uniform sampler2D OpaqueAlphaSampler;   // the opaque scene's alpha (1 for the sky)

layout(push_constant) uniform BloomPrefilter {
    vec4 Source;    // x 1 when the opaque copy exists this frame, y 1 when Soft highlights keeps light above white, z luminance threshold,
                    // w weight of merely bright pixels
};

// The light that bloom spreads, which is the same whether the picture can pass white or not. With HDR a
// light above white keeps its hue; with Soft highlights it is cut off as in an 8-bit picture.
vec3 lightwork_up_to_white(vec3 light) {
    if (Source.y > 0.5) {
        return clamp(light, vec3(0.0), vec3(1.0));
    }
    return light / max(max(light.r, max(light.g, light.b)), 1.0);
}

// The glow of an emissive pixel that something translucent now covers, or 0. Only a pixel with
// depth can be one; its depth is read once the opaque copy shows a mark there.
vec3 lightwork_glow_behind(ivec2 pixel, float opaqueAlpha, float alphaNow) {
    float emissive = lightwork_emissive_from_alpha(opaqueAlpha, true);
    if (emissive <= 0.0 || texelFetch(DepthSampler, pixel, 0).r <= 0.0) {
        return vec3(0.0);
    }
    float shownThrough = clamp((1.0 - alphaNow) / (1.0 - opaqueAlpha), 0.0, 1.0);
    vec3 light = texelFetch(OpaqueColorSampler, pixel, 0).rgb;
    return lightwork_srgb_to_linear(lightwork_up_to_white(light)) * emissive * shownThrough;
}

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 size = textureSize(SceneSampler, 0);
    ivec2 corner = ivec2(gl_FragCoord.xy) * 4;
    vec3 sum = vec3(0.0);
    for (int square = 0; square < 4; square++) {
        ivec2 upperLeft = corner + ivec2(square & 1, square >> 1) * 2;
        // the opaque alpha of 2x2 pixels at once, the lower left first and then round it
        vec4 opaqueAlphas = Source.x > 0.5
            ? textureGather(OpaqueAlphaSampler, vec2(upperLeft + 1) / vec2(textureSize(OpaqueAlphaSampler, 0)))
            : vec4(1.0);
        for (int index = 0; index < 4; index++) {
            ivec2 pixel = min(upperLeft + ivec2((index + 1 >> 1) & 1, 1 - (index >> 1)), size - 1);
            vec4 scene = texelFetch(SceneSampler, pixel, 0);
            float luma = lightwork_luma(Source.y > 0.5 ? lightwork_up_to_white(scene.rgb) : scene.rgb);
            // The depth only matters for a pixel whose alpha may be a mark (or the cleared sky) or
            // that is bright enough to glow as the sky; the rest can neither glow nor be the sky's light.
            bool hasDepth = true;
            if (scene.a < LIGHTWORK_EMISSIVE_ALPHA_LIMIT || luma > Source.z) {
                hasDepth = texelFetch(DepthSampler, pixel, 0).r > 0.0;
            }
            float emissive = lightwork_emissive_from_alpha(scene.a, hasDepth);
            // Only the sky's brightest pixels (the sun and moon) glow without a mask, so sunlit snow
            // and white wool don't. Luminance, not the brightest channel: a pale blue sky has blue
            // near 1 but isn't a light.
            float bright = hasDepth ? 0.0 : smoothstep(Source.z, 1.0, luma) * Source.w;
            if (emissive <= 0.0 && Source.x > 0.5) {
                sum += lightwork_glow_behind(pixel, opaqueAlphas[index], scene.a);
            }
            float glow = max(emissive, bright);
            if (glow > 0.0) {
                sum += lightwork_srgb_to_linear(lightwork_up_to_white(scene.rgb)) * glow;
            }
        }
    }
    fragColor = vec4(sum / 16.0, 1.0);
}
