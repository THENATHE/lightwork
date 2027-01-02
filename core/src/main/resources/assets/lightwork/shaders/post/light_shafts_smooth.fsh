#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:light_post/rays_composite.glsl>

// Smooths the ray traced sunbeams (light_shafts.fsh), whose every frame looks at other points of the air:
// over the texels next to each other whose surfaces are about as far away, and over the last frames,
// found again from where the camera was. What the last frames had is held to what the new one shows
// around the texel, so a beam goes when the door it came through is closed.

uniform sampler2D ShaftsSampler;
uniform sampler2D ShadeSampler;    // y how many frames are joined at a texel, this one included (light_shafts.fsh)
uniform sampler2D HistorySampler;

layout(push_constant) uniform Smooth {
    vec4 Target;   // x 1 when the history can be used, y how far it may stray where the picture stands still, as a share of itself, z the same where it moves
    mat4 Kept;     // the camera of the last time (light_post/rays_composite.glsl)
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// How far from the mean the history may be, in standard deviations.
const float HISTORY_RANGE = 1.5;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(ShaftsSampler, 0) - 1;
    vec4 here = texelFetch(ShaftsSampler, pixel, 0);
    float tolerance = 0.05 * min(here.a, 4096.0) + 0.3;

    vec3 sum = vec3(0.0);
    vec3 squares = vec3(0.0);
    float weights = 0.0;
    vec3 near = vec3(0.0);
    float nearWeights = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec4 value = texelFetch(ShaftsSampler, clamp(pixel + ivec2(x, y), ivec2(0), last), 0);
            float match = exp(-abs(value.a - here.a) / tolerance);
            sum += value.rgb * match;
            squares += value.rgb * value.rgb * match;
            weights += match;
            if (abs(x) <= 1 && abs(y) <= 1) {
                float tent = match * float((2 - abs(x)) * (2 - abs(y)));
                near += value.rgb * tent;
                nearWeights += tent;
            }
        }
    }
    vec3 light = near / nearWeights;
    vec3 mean = sum / weights;
    vec3 deviation = sqrt(max(squares / weights - mean * mean, vec3(0.0)));

    if (Target.x > 0.5) {
        vec3 air = lightwork_view_origin() + lightwork_view_direction(texCoord) * min(here.a, LIGHTWORK_RAYS_AIR_DISTANCE);
        vec3 found = lightwork_rays_before(Kept, air, last + 1);
        if (found.z >= 0.0) {
            bool still = found.z > 0.5;
            vec4 history = still ? texelFetch(HistorySampler, pixel, 0) : texture(HistorySampler, found.xy);
            // Spread over many frames, a beam is missing around a texel in some of them, and holding the
            // history to those would dim it.
            vec3 range = deviation * HISTORY_RANGE + history.rgb * (still ? Target.y : Target.z);
            vec3 held = clamp(history.rgb, mean - range, mean + range);
            float joined = max(texelFetch(ShadeSampler, pixel, 0).y, 1.0);
            light = mix(held, light, 1.0 / joined);
        }
    }
    fragColor = vec4(light, here.a);
}
