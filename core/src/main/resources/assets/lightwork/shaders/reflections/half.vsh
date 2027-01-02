#version 330
#extension GL_ARB_separate_shader_objects : require

// Two triangles over the left or the right half of the target.

void main() {
    vec2 corner = vec2(gl_VertexIndex == 1 || gl_VertexIndex == 2 || gl_VertexIndex == 4, gl_VertexIndex == 2 || gl_VertexIndex == 4 || gl_VertexIndex == 5);
#ifdef LIGHTWORK_RIGHT_HALF
    gl_Position = vec4(corner.x, corner.y * 2.0 - 1.0, 0.0, 1.0);
#else
    gl_Position = vec4(corner.x - 1.0, corner.y * 2.0 - 1.0, 0.0, 1.0);
#endif
}
