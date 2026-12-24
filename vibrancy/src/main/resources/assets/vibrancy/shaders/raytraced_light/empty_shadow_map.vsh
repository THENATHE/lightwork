#version 330
#extension GL_ARB_separate_shader_objects : require

// One triangle that covers the whole side, as far away as it can be
void main() {
    gl_Position = vec4(float((gl_VertexIndex << 1) & 2) * 2.0 - 1.0, float(gl_VertexIndex & 2) * 2.0 - 1.0, 0.0, 1.0);
}
