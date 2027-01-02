#version 330
#extension GL_ARB_separate_shader_objects : require
#extension GL_ARB_gpu_shader5 : require

#include <lightwork:post_common.glsl>

// Lays the blurred silhouette over the screen as a glow in the outline colour, screen blended.
// First person: drawn before the hand, so the item itself covers the inside and only the contour
// shows. In the level (LIGHTWORK_OUTLINE_CUT_INTERIOR): drawn over the level, so the items' own visible
// pixels are left out here instead, and each glows in its marker's colour (the glow colour, or a
// trimmed armour piece's trim colour), spread out in ColourSampler, and is as faint as the air and the
// mist leave the item itself (GlowSampler's second value, the part of the glow that shows).

uniform sampler2D GlowSampler;
#ifdef LIGHTWORK_OUTLINE_CUT_INTERIOR
uniform sampler2D ColourSampler;   // the markers' colours spread out, premultiplied by how much of them reached
uniform sampler2D MaskSampler;
uniform sampler2D MaskColourSampler;   // without alpha where a marker only covers others
uniform sampler2D SceneDepthSampler;
#endif

layout(push_constant) uniform OutlineComposite {
    vec4 Glow;     // rgb linear glow colour (in the level, where no marker colour reaches), a intensity
    vec4 Shape;    // x hardness (diffusion below 50 %), y softness (above 50 %), z the mask's clear depth (level)
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    #ifdef LIGHTWORK_OUTLINE_CUT_INTERIOR
    float mask = texture(MaskSampler, texCoord).r;
    float scene = texture(SceneDepthSampler, texCoord).r;
    float nearMask = Shape.z < 0.5 ? mask : 1.0 - mask;
    float nearScene = Shape.z < 0.5 ? scene : 1.0 - scene;
    // Where one part of an item ends in front of another, the mask's coarser pixel may have the one behind. Near something
    // that only covers it may have nothing at all: a strap seen from the side is thinner than its pixels.
    vec4 around = textureGather(MaskSampler, texCoord);
    around = Shape.z < 0.5 ? around : 1.0 - around;
    vec4 apart = abs(around - nearScene);
    vec4 coverReach = nearScene * 0.02 * step(textureGather(MaskColourSampler, texCoord, 3), vec4(0.5));
    bool nextToCover = any(lessThan(apart, coverReach));   // never in the sky, where nothing is drawn and all of them are 0
    bool ownPixel = mask != Shape.z && (nearMask >= nearScene * 0.98 || any(lessThan(apart, vec4(nearScene * 0.005))));
    if (ownPixel || nextToCover) {
        fragColor = vec4(0.0);
        return;
    }
    #endif
    vec2 glowAndShown = texture(GlowSampler, texCoord).rg;
    float glow = glowAndShown.r;
    // The blurred silhouette is about one half at the edge and falls off outward. At 50 % diffusion
    // a square root widens the bright band so the contour reads clearly without a hard rim; softer,
    // it falls off linearly over a wider blur; crisper, it becomes a solid line out to where the
    // blur first reaches.
    float soft = clamp(glow * 2.0, 0.0, 1.0);
    float strength = mix(sqrt(soft), soft, Shape.y);
    strength = mix(strength, smoothstep(0.03, 0.06, glow), Shape.x);
    vec3 colour = Glow.rgb;
    #ifdef LIGHTWORK_OUTLINE_CUT_INTERIOR
    vec4 marked = texture(ColourSampler, texCoord);
    if (marked.a > 0.001) {
        colour = marked.rgb / marked.a;
    }
    strength *= glow > 1.0e-4 ? clamp(glowAndShown.g / glow, 0.0, 1.0) : 0.0;
    #endif
    fragColor = vec4(min(colour * strength * Glow.a, vec3(1.0)), 0.0);
}
