#version 330
#extension GL_ARB_separate_shader_objects : require

// First step of the glow around an item in the hotbar or on a screen (GlowSheet.java): which pixels
// are the item's, from the picture the game has drawn of it, and how far each spreads. The same
// values as outline_level_prepare.fsh writes, for the same spread; nothing stands in front of the
// item here, and no air dims it.

uniform sampler2D ItemSampler;

layout(push_constant) uniform Prepare {
    vec4 Around;    // xy where this place begins in the picture's texture, zw how much of it the place spans
    vec4 Item;      // xy the picture's lowest corner in its texture, zw the highest
    vec4 Values;    // x sigma in pixels
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 at = Around.xy + texCoord * Around.zw;
    bool inside = all(greaterThan(at, Item.xy)) && all(lessThan(at, Item.zw));
    if (!inside || textureLod(ItemSampler, at, 0.0).a < 0.1) {
        fragColor = vec4(0.0);
        return;
    }
    fragColor = vec4(1.0, Values.x, 1.0, 1.0);
}
