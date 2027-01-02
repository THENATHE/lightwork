#version 330
#extension GL_ARB_separate_shader_objects : require

// How near and how far the copied scene is in each tile of the screen, for the reflections that follow a ray over it
// (include/reflections/screen_trace.glsl).

uniform sampler2D InScene;

// Enough for a picture 32768 pixels wide.
const int LARGEST_TILE = 64;

layout(push_constant) uniform TileValues {
    int TileSize;
};

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 from = ivec2(gl_FragCoord.xy) * TileSize;
    ivec2 last = textureSize(InScene, 0) - 1;
    float nearest = 65000.0;
    float farthest = 0.0;
    for (int y = 0; y < TileSize && y < LARGEST_TILE; y++) {
        for (int x = 0; x < TileSize && x < LARGEST_TILE; x++) {
            float depth = texelFetch(InScene, min(from + ivec2(x, y), last), 0).a;
            nearest = min(nearest, depth);
            farthest = max(farthest, depth);
        }
    }
    fragColor = vec4(nearest, farthest, 0.0, 0.0);
}
