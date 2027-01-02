#version 330
#extension GL_ARB_separate_shader_objects : require

// The right half of LightworkReflections: the tiles, and what they come to for eight by eight of them.

#include <lightwork:reflections/layout.glsl>

uniform sampler2D InTiles;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(InTiles, 0) - 1;
    if (texel.y < LIGHTWORK_BLOCKS_AT.y) {
        fragColor = texelFetch(InTiles, min(texel - LIGHTWORK_TILES_AT, last), 0);
        return;
    }
    ivec2 from = (texel - LIGHTWORK_BLOCKS_AT) * LIGHTWORK_TILES_PER_BLOCK;
    vec2 depths = vec2(65000.0, 0.0);
    for (int y = 0; y < LIGHTWORK_TILES_PER_BLOCK; y++) {
        for (int x = 0; x < LIGHTWORK_TILES_PER_BLOCK; x++) {
            vec2 tile = texelFetch(InTiles, min(from + ivec2(x, y), last), 0).rg;
            depths = vec2(min(depths.x, tile.x), max(depths.y, tile.y));
        }
    }
    fragColor = vec4(depths, 0.0, 0.0);
}
