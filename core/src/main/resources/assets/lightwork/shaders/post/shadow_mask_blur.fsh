#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:shadow_mask.glsl>

// Soften shadow edges on Blur (shadow_mask.glsl): the picture of what the rays found, blurred once across and once
// down. A lit pixel beside a shadow has no width of its own to blur by, so each pixel first takes the widest blur
// among the neighbours whose own reaches it, and then the shadows of its neighbours as far as that.
//
// In the distance (lightwork_mask_distant) the blur is at least a little wider than a pixel of the screen and of the picture, also
// where the edge itself is narrower: neighbours there have sent their rays to other places, and together they know more.

uniform sampler2D MaskSampler;

layout(push_constant) uniform ShadowBlur {
    vec4 Step; // xy one pixel along the blur, z the most pixels a blur is wide, w the slack of lightwork_mask_same_surface
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const int REACH = 6;
// The least a blur in the distance reaches to each side, in pixels of the screen and in those of the picture.
const float LEAST_ON_SCREEN = 2.5;
const float LEAST_IN_PICTURE = 1.5;

// What own.b is multiplied by for how far away the surface of this pixel is at one further along the blur, if it goes on
// that far: 1 / (1 + offset * slope). A pixel of a picture smaller than the screen is so large that the ground at the
// next one can lie blocks further away than lightwork_mask_same_surface lets pass, and the blur would stop there. So it does in
// the distance on any picture.
float slope = 0.0;
float distant = 0.0;

void findSlope(float facing) {
    int axis = lightwork_mask_axis(facing);
    if (axis > 2) {
        return;
    }
    // How far along that axis the sight through a pixel gets for each block in front of the camera. That changes evenly
    // across the screen, and the surface is as far away as it takes to get to it.
    vec2 clip = texCoord * 2.0 - 1.0;
    float here = LightworkInverseViewProjection[0][axis] * clip.x + LightworkInverseViewProjection[1][axis] * clip.y + LightworkInverseViewProjection[3][axis];
    float change = 2.0 * (LightworkInverseViewProjection[0][axis] * Step.x + LightworkInverseViewProjection[1][axis] * Step.y);
    slope = abs(here) > 1.0e-5 ? change / here : 0.0;
}

bool isSameSurface(vec4 own, vec4 other, float offset) {
    float further = 1.0 + offset * slope;
    return further > 0.0 && lightwork_mask_same_kind(own.a, other.a, distant) && lightwork_mask_same_depth(own.b / further, other.b, Step.w);
}

void main() {
    vec4 own = textureLod(MaskSampler, texCoord, 0.0);
    if (own.a <= 0.0) {
        fragColor = own;
        return;
    }

    vec2 size = vec2(textureSize(MaskSampler, 0));
    distant = lightwork_mask_distant(own.b);
    if (size.x < LightworkScreen.x || distant > 0.0) {
        findSlope(own.a);
    }

    // Looked for closer together near the pixel, the first one pixel aside. Evenly apart that would be four, and a blur
    // that is narrower than that, as most are far away or with a low render scale, would never get to a lit spot
    // beside its shadow: the light through a gap between leaves stayed a hard speck.
    float width = max(own.g, distant * max(LEAST_ON_SCREEN * size.y * LightworkScreen.w, LEAST_IN_PICTURE));
    for (int i = -REACH; i <= REACH; i++) {
        float along = float(i) / float(REACH);
        float offset = (0.15 + 0.85 * abs(along)) * along * Step.z;
        vec4 other = textureLod(MaskSampler, texCoord + Step.xy * offset, 0.0);
        if (isSameSurface(own, other, round(offset)) && other.g >= abs(offset)) {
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
        if (isSameSurface(own, other, round(along * width))) {
            float weight = exp(-2.0 * along * along);
            seen += other.r * weight;
            total += weight;
        }
    }
    fragColor = vec4(seen / total, width, own.ba);
}
