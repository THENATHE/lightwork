#version 330
#extension GL_ARB_separate_shader_objects : require

// The world's picture stretched from its render size to the window's with plain bilinear filtering
// (Upscaling: Bilinear; render.feature.upscale.Upscaler). Alpha comes along, so a pass after it that
// reads the emissive mark still finds it.

#include <lightwork:smooth_gradients.glsl>

uniform sampler2D InputSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 picture = texture(InputSampler, texCoord);
    fragColor = vec4(lightwork_smooth_gradient(picture.rgb), picture.a);
}
