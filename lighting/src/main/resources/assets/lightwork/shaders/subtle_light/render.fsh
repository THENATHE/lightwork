#version 460
#extension GL_ARB_separate_shader_objects : require

#include <sodium:globals.glsl>
#include <lightwork:pixel_alignment.glsl>
#include <lightwork:light_fog.glsl>
#include <lightwork:water_mask.glsl>
#include <lightwork:covered_sprite.glsl>
#include <lightwork:smooth_gradients.glsl>
#ifdef SURFACE_DEPTH
#include <lightwork:relief.glsl>
#endif

layout(push_constant) uniform SubtleLight {
    vec4 u_Origin;
    vec4 u_Region;
    vec4 u_Flicker;
};

layout(location = 0) in vec3 v_Position;
layout(location = 1) in vec3 v_ViewPosition;
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_Fade;
layout(location = 5) in float v_Flicker;
layout(location = 6) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
layout(location = 7) flat in vec2 v_Tile;
layout(location = 10) in vec3 v_StillPosition;

uniform sampler2D u_BlockTex;
uniform sampler2D u_LightTex;

#include <lightwork:terrain_colour.glsl>

layout(location = 0) out vec4 fragColor;

// A section is a 18x18x18 grid (one block of padding), its layers laid out six to a row
const float GRID_SIZE = 18.0;
const float LAYERS_PER_ROW = 6.0;

const float BRIGHTNESS = 2.0;

vec4 sampleLayer(vec2 texel, float layer) {
    vec2 origin = v_Tile + vec2(mod(layer, LAYERS_PER_ROW), floor(layer / LAYERS_PER_ROW)) * GRID_SIZE;
    return textureLod(u_LightTex, (origin + texel) / vec2(textureSize(u_LightTex, 0)), 0.0);
}

// Colour, and how much it flickers
vec4 sampleLight(vec3 position) {
    // staying half a texel inside keeps the filter off neighbouring layers
    vec3 texel = clamp(position + 1.0, 0.5, GRID_SIZE - 0.5);
    float layer = texel.z - 0.5;
    float base = floor(layer);

    return mix(sampleLayer(texel.xy, base), sampleLayer(texel.xy, min(base + 1.0, GRID_SIZE - 1.0)), layer - base);
}

void main() {
    // derivatives are undefined after a discard
    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_StillPosition);
    vec3 positionDy = dFdy(v_StillPosition);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
    vec4 faceColor = lightwork_ease_corner_shade(v_Color);
    vec4 color = texture(u_BlockTex, v_TexCoord) * faceColor;
    bool isHidden = isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy);
    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);

#ifdef SURFACE_DEPTH
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, v_StillPosition, positionDx, positionDy, normal);
    showRelief(color, depth, u_BlockTex, v_TexCoord, texCoordDx, texCoordDy, faceColor, normal);
#endif

    if (isHidden || isInWaterMask()) {
        discard;
    }

    bool isBuried = coverTerrain(color, faceColor, v_StillPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);

#ifdef RELIEF_EDGES
    // the terrain isn't there
    if (depth.isOpen && !isBuried) {
        discard;
    }
#endif

    // Half a block in front of the surface, which is where its light comes from. Any closer and faces of solid blocks would
    // be lit from inside of them, also when the light is on the other side.
    vec4 light = sampleLight(v_Position + normal * 0.5);
    light.rgb *= BRIGHTNESS * u_Origin.w * (1.0 + light.a * v_Flicker);
    vec3 added = color.rgb * light.rgb * color.a * lightFogFade(v_ViewPosition) * v_Fade;
    fragColor = vec4(lightwork_smooth_gradient(added, 0.25), 0.0);
}
