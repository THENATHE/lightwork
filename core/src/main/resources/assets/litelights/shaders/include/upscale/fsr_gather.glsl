#ifndef LITELIGHTS_FSR_GATHER_GLSL
#define LITELIGHTS_FSR_GATHER_GLSL

// Reads of single-channel textures four texels at a time, where a pass needs all of a neighbourhood.
// One gather costs the graphics card what one texelFetch does. The passes that include this need
// GL_ARB_texture_gather, which only Vulkan gives without asking; Lightwork runs on nothing else.
//
// The textures have to be read through a clamp-to-edge sampler, so that a texel past the edge is the
// one at the edge, as fsr_clamp_load has it.

// The 2x2 texels around a corner between texels: corner (x, y) has the texels x - 1 and x across.
// In the order (-1, -1), (0, -1), (-1, 0), (0, 0) from the corner.
vec4 fsr_gather_around(sampler2D image, ivec2 corner) {
    return textureGather(image, vec2(corner) / vec2(textureSize(image, 0))).wzxy;
}

// The 3x3 texels around a pixel, row by row from the upper left; the pixel itself is number 4.
float[9] fsr_gather_3x3(sampler2D image, ivec2 pixel) {
    vec4 upperLeft = fsr_gather_around(image, pixel);
    vec4 upperRight = fsr_gather_around(image, pixel + ivec2(1, 0));
    vec4 lowerLeft = fsr_gather_around(image, pixel + ivec2(0, 1));
    vec4 lowerRight = fsr_gather_around(image, pixel + ivec2(1, 1));
    return float[9](upperLeft.x, upperLeft.y, upperRight.y,
                    upperLeft.z, upperLeft.w, upperRight.w,
                    lowerLeft.z, lowerLeft.w, lowerRight.w);
}

#endif
