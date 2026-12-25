#ifndef LITELIGHTS_SMOOTH_GRADIENTS_GLSL
#define LITELIGHTS_SMOOTH_GRADIENTS_GLSL

#include <litelights:frame.glsl>

// Smooth gradients: without HDR the picture has 8 bits a channel, so a slow fade in the dark comes out as wide flat
// bands with an edge between them. Moving each pixel by up to half a step before it is rounded turns the edge into a
// fine mix of the two shades that is right on average. It has to happen wherever a finer colour is written into the
// picture: once it is rounded, no later pass can tell where in the band a pixel was.
//
// What is on a step already stays there (black, white, a copied pixel), so passes that follow each other don't add up.
// The pattern stays where it is on the screen, as one that changes would flicker.

// Interleaved gradient noise (Jimenez 2014), -0.5 to 0.5, a third apart in the three channels, so they don't all go up
// in the same pixels. Light that is added on top of light takes another phase, or their grain would add up.
vec3 lite_grain(float phase) {
    float noise = 52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)));
    return fract(vec3(noise) + vec3(0.0, 1.0 / 3.0, 2.0 / 3.0) + phase) - 0.5;
}

// LiteUpscale.z is one step of the picture (SmoothGradients.STEP), or 0 with the setting off, in half floats and outside the world.
vec3 lite_smooth_gradient(vec3 color, float phase) {
    return color + lite_grain(phase) * LiteUpscale.z;
}

vec3 lite_smooth_gradient(vec3 color) {
    return lite_smooth_gradient(color, 0.0);
}

// For light of which nothing under half a step is drawn, so that its shadows needn't be looked up there.
vec3 lite_smooth_light(vec3 light, float phase) {
    float brightest = max(light.r, max(light.g, light.b));
    return brightest < 0.5 / 255.0 ? light : lite_smooth_gradient(light, phase);
}

#endif
