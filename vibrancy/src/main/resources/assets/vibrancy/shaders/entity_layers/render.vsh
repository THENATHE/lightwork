#version 330
#extension GL_ARB_separate_shader_objects : require

// the same as in sodium:globals.glsl, whose buffer still has those of the last frame at this point
layout(std140) uniform u_LayerMatrices {
    mat4 u_ProjectionMatrix;
    mat4 u_ModelViewMatrix;
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
#ifdef HAS_COLOR
layout(location = 2) in vec4 Color;
#endif

layout(location = 0) out vec2 v_TexCoord;
layout(location = 1) out vec4 v_Color;
layout(location = 8) flat out int v_Vertex;

void main() {
    v_TexCoord = UV0;
#ifdef HAS_COLOR
    v_Color = Color;
#else
    v_Color = vec4(1.0);
#endif
    v_Vertex = gl_VertexIndex;
    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(Position, 1.0);
}
