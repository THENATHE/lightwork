#version 330
#extension GL_ARB_separate_shader_objects : require

#ifdef WRITE_COLOR
layout(location = 0) out vec4 fragColor;
#endif

void main() {
#ifdef WRITE_COLOR
    // leaves light as it is, see NO_TINT in ShadowMap
    fragColor = vec4(1.0, 1.0, 1.0, 0.0);
#endif
}
