#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:post_common.glsl>
#include <lightwork:skyfog/atmosphere.glsl>

// First step of the glow around outlined things in the level (worn armour, items in hand): for each
// mask pixel, whether it counts (a marker was drawn there, the level doesn't hide it, it is within
// reach) and how far its glow spreads. The spread is the first-person one thinned by the square root of
// how much smaller the item shows from this far away, never wider, never thinner than a pixel or so: OutlineScale.java does the
// same sums, change both together. Depth is reversed here, like the level's: larger is nearer.
//
// A glow is light of its own, laid over the finished picture, so nothing fogs it by itself. It takes
// what its item has: the share of the item that the air (haze, ground mist, storm fog) and the Mist
// field leave to be seen goes out with the pixel, and the composite dims the glow by it. Without it
// the outline of armour that had all but gone into the mist of a rainy day stood clear in front of it.

uniform sampler2D MaskSampler;         // the markers' depth, at Values.x where none was drawn
uniform sampler2D MaskColourSampler;   // their colours, without alpha where the nearest one only covers others
uniform sampler2D SceneDepthSampler;   // the level's depth
uniform sampler2D MistSampler;         // the Mist field's trace of this frame (mist_field.fsh): r what shows through it

layout(push_constant) uniform Prepare {
    vec4 Values;    // x the mask's clear depth, y reach in blocks, z first-person sigma in mask pixels, w reference distance in blocks
    vec4 Limits;    // x the thinnest sigma in mask pixels, y above 0.5 while the Mist field is drawn
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// How much of something at a camera-relative position shows through the air and the mist in front of it.
float shown_through_air(vec3 position) {
    float shown = 1.0;
    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG) && lightwork_feature(LIGHTWORK_FEATURE_HAZE)) {
        shown -= lightwork_air(position, 1.0).a;
    }
    if (Limits.y > 0.5) {
        // The item is what the level shows at this pixel, so the trace ended on it.
        shown *= texture(MistSampler, texCoord).r;
    }
    return clamp(shown, 0.0, 1.0);
}

void main() {
    float mask = texture(MaskSampler, texCoord).r;
    // Shown unless the level has something clearly nearer in front of it.
    if (mask == Values.x || texture(MaskColourSampler, texCoord).a < 0.5 || mask < texture(SceneDepthSampler, texCoord).r * 0.98) {
        fragColor = vec4(0.0);
        return;
    }
    vec3 position = lightwork_position_from_depth(texCoord, mask);
    float distance = length(position);
    if (distance > Values.y) {
        fragColor = vec4(0.0);
        return;
    }
    float scale = distance <= Values.w ? 1.0 : sqrt(Values.w / distance);
    float sigma = max(Values.z * scale, min(Limits.x, Values.z));
    fragColor = vec4(1.0, sigma, shown_through_air(position), 1.0);
}
