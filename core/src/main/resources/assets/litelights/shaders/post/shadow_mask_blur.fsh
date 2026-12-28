#version 330
#extension GL_ARB_separate_shader_objects : require

#include <litelights:shadow_mask.glsl>

// Soften shadow edges on Blur (shadow_mask.glsl): the picture of what the rays found, blurred once across and once
// down. A lit pixel beside a shadow has no width of its own to blur by, so each pixel first takes the widest blur
// among the neighbours whose own reaches it, and then the shadows of its neighbours as far as that.

uniform sampler2D MaskSampler;

layout(push_constant) uniform ShadowBlur {
    vec4 Step; // xy one pixel along the blur, z the most pixels a blur is wide
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const int REACH = 6;

void main() {
    vec4 own = textureLod(MaskSampler, texCoord, 0.0);
    if (own.a <= 0.0) {
        fragColor = own;
        return;
    }

    // Looked for closer together near the pixel, the first one pixel aside. Evenly apart that would be four, and a blur
    // that is narrower than that, as most are far away or with a low render scale, would never get to a lit spot
    // beside its shadow: the light through a gap between leaves stayed a hard speck.
    float width = own.g;
    for (int i = -REACH; i <= REACH; i++) {
        float along = float(i) / float(REACH);
        float offset = (0.15 + 0.85 * abs(along)) * along * Step.z;
        vec4 other = textureLod(MaskSampler, texCoord + Step.xy * offset, 0.0);
        if (lite_mask_same_surface(own.b, own.a, other.b, other.a) && other.g >= abs(offset)) {
            width = max(width, other.g);
        }
    }
    if (width < 0.5) {
        fragColor = vec4(own.r, width, own.ba);
        return;
    }

    float seen = 0.0;
    float total = 0.0;
    for (int i = -REACH; i <= REACH; i++) {
        float along = float(i) / float(REACH);
        vec4 other = textureLod(MaskSampler, texCoord + Step.xy * (along * width), 0.0);
        if (lite_mask_same_surface(own.b, own.a, other.b, other.a)) {
            float weight = exp(-2.0 * along * along);
            seen += other.r * weight;
            total += weight;
        }
    }
    fragColor = vec4(seen / total, width, own.ba);
}
