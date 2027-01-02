#version 330
#extension GL_ARB_separate_shader_objects : require

#include <sodium:globals.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:sun_fisheye.glsl>
#include <lightwork:sky_light.glsl>

layout(location = 0) out vec3 v_ShadowPosition;
layout(location = 1) out vec3 v_ViewPosition;
layout(location = 2) out vec2 v_TexCoord;
layout(location = 3) out vec4 v_Color;
layout(location = 4) out float v_SkyLevel;
layout(location = 5) out float v_Fade;
#ifdef TERRAIN
layout(location = 6) out vec2 v_LightCoord;
layout(location = 10) out vec3 v_StillPosition; // where it is without wind, relative to the camera
#endif

#ifdef LAYERS
layout(location = 8) flat out int v_Vertex; // for entity_layers.glsl
#endif

#ifdef TERRAIN
#include <lightwork:terrain_position.glsl>
#include <lightwork:section_fade.glsl>
#include <lightwork:corner_shade_vertex.glsl>
#else
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in ivec2 UV2;
#ifdef HAS_COLOR
layout(location = 3) in vec4 Color;
#endif

// Entities are drawn into the shadow map themselves, this keeps rounded shapes from shading themselves in stripes
const float ENTITY_SHADOW_OFFSET = 0.06;
#endif

void main() {
#ifdef TERRAIN
    _vert_init();

    vec3 blockPosition = _vert_position + (u_Origin.xyz + sectionOffset());
    vec3 position = terrainPosition(u_Origin.xyz);

    v_StillPosition = blockPosition - u_CameraOffset;

    v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;
    v_Color = _vert_color;
    lightwork_pass_corner_shade(_vert_color, gl_VertexIndex);
    v_LightCoord = _vert_tex_light_coord * 256.0 - 8.0;
    v_SkyLevel = clamp(v_LightCoord.y / 240.0, 0.0, 1.0);
    v_Fade = sectionFade(u_LightDir.w, u_LightColor.w);
#else
    vec3 position = Position;
    vec3 blockPosition = position + u_CameraOffset + u_LightDir.xyz * ENTITY_SHADOW_OFFSET;

    v_TexCoord = UV0;
    v_SkyLevel = clamp(float(UV2.y) / 240.0, 0.0, 1.0);
    v_Fade = 1.0;
#ifdef HAS_COLOR
    v_Color = Color;
#else
    v_Color = vec4(1.0);
#endif
#endif

    v_ShadowPosition = lightwork_sun_fisheye((u_SkyMat * vec4(blockPosition, 1.0)).xyz) * 0.5 + 0.5;
    v_ViewPosition = position;
#ifdef LAYERS
    v_Vertex = gl_VertexIndex;
#endif
    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0);
}
