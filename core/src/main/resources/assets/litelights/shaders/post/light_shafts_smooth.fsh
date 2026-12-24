#version 330
#extension GL_ARB_separate_shader_objects : require

#include <litelights:light_post/rays_composite.glsl>

// Smooths the ray traced sunbeams (light_shafts.fsh), whose every frame looks at other points of the air:
// over the texels next to each other whose surfaces are about as far away, and over the last frames,
// found again from where the camera was. What the last frames had is held to what the new one shows
// around the texel, so a beam goes when the door it came through is closed.

uniform sampler2D ShaftsSampler;
uniform sampler2D HistorySampler;

layout(push_constant) uniform Smooth {
    vec4 Target;   // xy one texel in texture units, z 1 when the history can be used, w weight of the new frame
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Where along the line of sight light in the air counts as being when the camera moves. It is spread over
// all of the line, and most of what can be seen of it is near.
const float LIGHT_DISTANCE = 24.0;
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

    if (Target.z > 0.5) {
        vec3 eye = lite_view_origin();
        vec3 position = eye + lite_view_direction(texCoord) * min(here.a, LIGHT_DISTANCE);
        vec4 before = LiteViewProjectionPrev * vec4(position, 1.0);
        vec2 uv = before.xy / max(before.w, 1.0e-4) * 0.5 + 0.5;
        if (before.w > 0.0 && all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)))) {
            vec4 history = texture(HistorySampler, uv);
            vec3 range = deviation * HISTORY_RANGE;
            vec3 held = clamp(history.rgb, mean - range, mean + range);
            // Behind another surface than before there was another stretch of air.
            float sameSurface = exp(-max(abs(history.a - here.a) - tolerance, 0.0) / tolerance);
            light = mix(light, held, (1.0 - Target.w) * sameSurface);
        }
    }
    fragColor = vec4(light, here.a);
}
