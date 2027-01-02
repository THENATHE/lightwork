#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:light_post/rays_composite.glsl>
#include <lightwork:smooth_gradients.glsl>

// Adds the light rays (drawn at a quarter, half or full resolution) to the level. The pipeline screen-blends the result
// (source times one minus the destination, plus the destination), so rays never push past white.

uniform sampler2D RaysSampler;
uniform sampler2D DepthSampler;

layout(push_constant) uniform Composite {
    vec4 Source;    // xy one rays texel in texture units, z 1 to show air rays only along shaded view lines, w how they are filtered (LIGHTWORK_RAYS_*)
    vec4 Light;     // rgb colour of the scattered light
    mat4 Kept;      // the camera the beams were worked out for (light_post/rays_composite.glsl)
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    LightworkRaysPlace place = lightwork_rays_place(Kept, texCoord, texture(DepthSampler, texCoord).r);
    vec3 added = lightwork_rays_to_add(RaysSampler, place, Source.xy, Light.rgb, Source.z > 0.5, Source.w);
    fragColor = vec4(lightwork_smooth_gradient(added), 0.0);
}
