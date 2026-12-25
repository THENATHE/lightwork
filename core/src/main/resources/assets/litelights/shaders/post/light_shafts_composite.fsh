#version 330
#extension GL_ARB_separate_shader_objects : require

#include <litelights:light_post/rays_composite.glsl>
#include <litelights:smooth_gradients.glsl>

// Adds the smoothed ray traced sunbeams and lamp shafts to the level, screen-blended like the other
// qualities (light_rays_composite.fsh). They have their colours already.

uniform sampler2D ShaftsSampler;
uniform sampler2D DepthSampler;

layout(push_constant) uniform Composite {
    vec4 Source;    // xy one shafts texel in texture units
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 light = lite_rays_filtered(ShaftsSampler, DepthSampler, texCoord, Source.xy);
    fragColor = vec4(lite_smooth_gradient(lite_linear_to_srgb(min(light, vec3(1.0)))), 0.0);
}
