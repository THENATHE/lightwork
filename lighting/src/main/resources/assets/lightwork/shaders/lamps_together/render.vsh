#version 330
#extension GL_ARB_separate_shader_objects : require

#include <sodium:globals.glsl>
#include <lightwork:lamps_together.glsl>

layout(location = 0) out vec3 v_Position;
layout(location = 1) out vec3 v_ViewPosition;
layout(location = 2) out vec2 v_TexCoord;
layout(location = 3) out vec4 v_Color;
layout(location = 4) out float v_Fade;
#if defined(TERRAIN) || defined(SHADE_ONLY)
layout(location = 5) out vec2 v_LightCoord;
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
#ifdef HAS_COLOR
layout(location = 2) in vec4 Color;
#endif
#ifdef SHADE_ONLY
layout(location = 3) in ivec2 UV2;
#endif
#endif

// to the last digit what the terrain's own shader has, see terrain_position.glsl
invariant gl_Position;

void main() {
#ifdef TERRAIN
    _vert_init();

    vec3 position = terrainPosition(u_Origin.xyz);

    v_Position = _vert_position + sectionOffset();
    v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;
    v_Color = _vert_color;
    lightwork_pass_corner_shade(_vert_color, gl_VertexIndex);
    v_Fade = sectionFade(u_Surface.x, u_Surface.y);
    v_LightCoord = _vert_tex_light_coord * 256.0 - 8.0;
#else
    vec3 position = Position;

    v_Position = Position;
    v_TexCoord = UV0;
    v_Fade = 1.0;
#ifdef HAS_COLOR
    v_Color = Color;
#else
    v_Color = vec4(1.0);
#endif
#ifdef SHADE_ONLY
    v_LightCoord = vec2(UV2);
#endif
#endif

    v_ViewPosition = position;
#ifdef LAYERS
    v_Vertex = gl_VertexIndex;
#endif
    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0);

#ifdef TERRAIN
    // all of a section goes into one point where no lamp reaches it, which draws nothing
    if ((u_LitSections[_draw_id >> 7u][_draw_id >> 5u & 3u] >> (_draw_id & 31u) & 1u) == 0u) {
        gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
    }
#endif
}
