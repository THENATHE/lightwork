// What the mesh stage reads besides what the vertex shader does. MeshShaderSource puts this in front of that shader. The names
// begin with mesh, as everything of the vertex shader is in the same source.

// Sodium's vertices.
layout(std430, set = 1, binding = 0) readonly buffer MeshVertices {
    uint meshVertexWords[];
};
// Of one region and terrain pass, one for each mesh group: its first vertex in Sodium's buffer, and from bit 27 the number of
// faces less one. Written by FaceGroups.
layout(std430, set = 2, binding = 0) readonly buffer MeshGroups {
    uint meshGroups[];
};
