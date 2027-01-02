#version 330
#extension GL_ARB_separate_shader_objects : require

// The view out of a Layered cloud (render.feature.clouds.LayeredDraw): one full-screen draw while the camera is in one,
// laying over each pixel the cloud between the eye and whatever is seen there, or where the line of sight leaves the
// cloud. Alpha (bloom's mask) is kept.

#include <lightwork:post_common.glsl>
#include <lightwork:clouds/near_clouds.glsl>

uniform sampler2D SceneDepth;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    // From the near plane on: a face nearer than that is cut away, and what it stood for begins here.
    vec3 start = lightwork_position_from_depth(texCoord, 1.0);
    float inCloud = lightwork_near_solid(start);
    if (inCloud <= 0.0) {
        discard;
    }
    // Reversed depth: the sky is 0.
    float depth = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    float end = depth <= 0.0 ? NEAR_REACH : length(lightwork_position_from_depth(texCoord, depth) - start);
    vec3 direction = lightwork_view_direction(texCoord);
    fragColor = vec4(lightwork_near_colour(direction), lightwork_near_hides(start, direction, end, 1.0) * inCloud);
}
