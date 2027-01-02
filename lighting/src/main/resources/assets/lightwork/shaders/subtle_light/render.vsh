#version 330
#extension GL_ARB_separate_shader_objects : require

#include <sodium:globals.glsl>
#include <lightwork:terrain_position.glsl>
#include <lightwork:section_fade.glsl>
#include <lightwork:corner_shade_vertex.glsl>

layout(push_constant) uniform SubtleLight {
    vec4 u_Origin; // region origin relative to the camera's block, w: brightness
    vec4 u_Region; // its age and id
    vec4 u_Flicker; // region origin on x and z, time in seconds, strength
};

layout(location = 0) out vec3 v_Position;
layout(location = 1) out vec3 v_ViewPosition;
layout(location = 2) out vec2 v_TexCoord;
layout(location = 3) out vec4 v_Color;
layout(location = 4) out float v_Fade;
layout(location = 5) out float v_Flicker;
layout(location = 6) out vec2 v_LightCoord;
layout(location = 7) flat out vec2 v_Tile;
layout(location = 10) out vec3 v_StillPosition; // where it is without wind, relative to the camera

// Where each section's tile starts in the light atlas, numbered like Sodium's times of when they were built
uniform isamplerBuffer u_Tiles;

vec2 tileOrigin() {
    int tile = texelFetch(u_Tiles, int(u_Region.y) * 256 + int(_draw_id)).r;
    return vec2(tile & 0xFFFF, tile >> 16);
}

void main() {
    _vert_init();

    vec3 position = terrainPosition(u_Origin.xyz);

    v_Position = _vert_position;
    v_ViewPosition = position;
    v_StillPosition = _vert_position + (u_Origin.xyz + sectionOffset()) - u_CameraOffset;
    v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;
    v_Color = _vert_color;
    lightwork_pass_corner_shade(_vert_color, gl_VertexIndex);
    v_LightCoord = _vert_tex_light_coord * 256.0 - 8.0;
    v_Tile = tileOrigin();
    v_Fade = sectionFade(u_Region.x, u_Region.y);

    // the same for everything close together, but not for lights a few blocks apart
    vec3 regionPosition = _vert_position + sectionOffset();
    float phase = dot(regionPosition + vec3(u_Flicker.x, 0.0, u_Flicker.y), vec3(0.83, 0.57, 0.71));
    float wave = sin(u_Flicker.z * 7.3 + phase) + sin(u_Flicker.z * 11.9 + phase * 1.7) + sin(u_Flicker.z * 17.1 + phase * 2.3);
    v_Flicker = wave / 3.0 * u_Flicker.w;

    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0);
}
