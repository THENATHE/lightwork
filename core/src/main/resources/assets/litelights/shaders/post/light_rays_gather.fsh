#version 330
#extension GL_ARB_separate_shader_objects : require

#include <litelights:light_post/rays_composite.glsl>

// Gathers the interleaved walk of the Ultra sunbeams (light_rays.fsh) over frames. Each frame a
// pixel has every second slice of its view line, the ones between them the frame after, and the mean of
// the two is what walking them all gives. The sums are gathered before the composite looks at how much
// of the line is shaded: that isn't a straight line, and gathering behind it (what a temporal
// anti-aliasing did on its own) settles on other beams.

uniform sampler2D RaysSampler;
uniform sampler2D HistorySampler;

layout(push_constant) uniform Gather {
    vec4 Target;   // x 1 when the history can be used, y weight of the new frame
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Where along the line of sight the lit air counts as being when the camera moves: most of what is seen of it is near.
const float LIGHT_DISTANCE = 24.0;
// How far past what the texels around it hold the history may be, as a share of their spread.
const float HISTORY_SLACK = 1.0;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(RaysSampler, 0) - 1;
    vec4 here = texelFetch(RaysSampler, pixel, 0);
    // Without a history, or behind another surface than before, the texels beside it have the other slices.
    vec4 left = texelFetch(RaysSampler, clamp(pixel - ivec2(1, 0), ivec2(0), last), 0);
    vec4 right = texelFetch(RaysSampler, clamp(pixel + ivec2(1, 0), ivec2(0), last), 0);
    vec4 below = texelFetch(RaysSampler, clamp(pixel - ivec2(0, 1), ivec2(0), last), 0);
    vec4 above = texelFetch(RaysSampler, clamp(pixel + ivec2(0, 1), ivec2(0), last), 0);
    float tolerance = 0.05 * min(here.a, 4096.0) + 0.3;
    vec4 match = exp(-abs(vec4(left.a, right.a, below.a, above.a) - here.a) / tolerance);
    float matches = dot(match, vec4(1.0));
    vec3 beside = left.rgb * match.x + right.rgb * match.y + below.rgb * match.z + above.rgb * match.w;
    vec3 sums = matches > 0.05 ? (here.rgb + beside / matches) * 0.5 : here.rgb;

    if (Target.x > 0.5) {
        vec3 position = lite_view_origin() + lite_view_direction(texCoord) * min(here.a, LIGHT_DISTANCE);
        vec4 before = LiteViewProjectionPrev * vec4(position, 1.0);
        vec2 uv = before.xy / max(before.w, 1.0e-4) * 0.5 + 0.5;
        if (before.w > 0.0 && all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)))) {
            // Held still, the history is the texel's own: reading between texels would soften it frame by frame.
            vec2 moved = uv * vec2(last + 1) - gl_FragCoord.xy;
            bool still = dot(moved, moved) < 0.75;
            vec4 history = still ? texelFetch(HistorySampler, pixel, 0) : texture(HistorySampler, uv);
            vec3 low = min(min(min(left.rgb, right.rgb), min(below.rgb, above.rgb)), here.rgb);
            vec3 high = max(max(max(left.rgb, right.rgb), max(below.rgb, above.rgb)), here.rgb);
            vec3 slack = (high - low) * HISTORY_SLACK;
            // Light that changes while the camera is still catches up within a few frames by itself.
            vec3 held = still ? history.rgb : clamp(history.rgb, low - slack, high + slack);
            float sameSurface = exp(-max(abs(history.a - here.a) - tolerance, 0.0) / tolerance);
            sums = mix(sums, mix(held, here.rgb, Target.y), sameSurface);
        }
    }
    fragColor = vec4(sums, here.a);
}
