#ifndef LIGHTWORK_CORNER_SHADE_VERTEX_GLSL
#define LIGHTWORK_CORNER_SHADE_VERTEX_GLSL

// The vertex side of corner_shade.glsl. The corners of a face are four vertices in a row. Which of them
// is the first doesn't matter, nor which way the face is cut into triangles.
layout(location = 11) out vec4 lightwork_cornerShare;
layout(location = 12) out vec4 lightwork_cornerShade;

void lightwork_pass_corner_shade(vec4 color, int vertexIndex) {
    lightwork_cornerShare = vec4(0.0);
    lightwork_cornerShare[vertexIndex & 3] = 1.0;
    lightwork_cornerShade = lightwork_cornerShare * max(color.r, max(color.g, color.b));
}

#endif
