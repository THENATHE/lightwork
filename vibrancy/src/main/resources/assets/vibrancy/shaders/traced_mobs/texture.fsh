#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_TexCoord;

uniform sampler2D u_BlockTex;

layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = textureLod(u_BlockTex, v_TexCoord, 0.0);
}
