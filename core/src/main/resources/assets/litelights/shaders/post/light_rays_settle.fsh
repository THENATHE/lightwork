#version 330
#extension GL_ARB_separate_shader_objects : require

#include <litelights:light_post/rays_composite.glsl>

// Takes the dither out of the sunbeams (light_rays.fsh) in every quality but Ultra: each texel becomes
// the mean of the 5 x 5 around it, which between them have all of its steps. Texels whose view line ended on
// something much nearer or further count for little, so beams don't spill over silhouettes. Here it is done once
// for each texel of what is mostly a smaller picture, and the composite only has to blend the four around a pixel.

uniform sampler2D RaysSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(RaysSampler, 0) - 1;
    float here = texelFetch(RaysSampler, pixel, 0).a;
    float tolerance = 0.05 * min(here, 4096.0) + 0.3;
    vec4 sum = vec4(0.0);
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec4 value = texelFetch(RaysSampler, clamp(pixel + ivec2(x, y), ivec2(0), last), 0);
            sum += vec4(value.rgb, 1.0) * exp(-abs(value.a - here) / tolerance);
        }
    }
    fragColor = vec4(sum.rgb / sum.w, here);
}
