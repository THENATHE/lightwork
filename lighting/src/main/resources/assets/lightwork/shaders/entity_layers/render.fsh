#version 330
#extension GL_ARB_separate_shader_objects : require

// What entity_layers.glsl reads. The parts come in the order that the game draws them in, so the last one is on top.
layout(push_constant) uniform EntityLayers {
    vec4 u_Layers; // x: same as in entity_layers.glsl
};

layout(location = 0) in vec2 v_TexCoord;
layout(location = 1) in vec4 v_Color;
layout(location = 8) flat in int v_Vertex;

uniform sampler2D u_BlockTex;

layout(location = 0) out vec4 fragVertex;
layout(location = 1) out vec4 fragColor;

void main() {
    vec4 color = texture(u_BlockTex, v_TexCoord) * v_Color;
    bool isPainted = u_Layers.x > 1.5;

    // paint can be thin, everything else is there or not
    if (color.a < (isPainted ? 0.5 / 255.0 : 0.1)) {
        discard;
    }

    int number = v_Vertex + 1;
    // blending can't be off for only one of the two, and with an alpha of 1 it changes nothing
    fragVertex = vec4(vec3(ivec3(number, number >> 8, number >> 16) & 255) / 255.0, 1.0);
    fragColor = vec4(color.rgb, isPainted ? color.a : 1.0);
}
