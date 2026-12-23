// What both stages of mesh terrain share. Put in front of them by MeshPipelines and MeshShaderSource. The names begin with
// Mesh and mesh, as the mesh stage also has everything of a terrain vertex shader in it.

// 5 words for each meshlet, written by MeshletBuilder.
const uint MESH_MESHLET_WORDS = 5u;
const uint MESH_MESHLETS_PER_TASK = 64u;

// A piece of one section, no more than one task group can look at. Written by DrawTasks.
struct MeshTask {
    uint baseVertex;
    uint firstMeshlet;
    uint meshletCount;
    uint section;
};

struct MeshPayload {
    uint baseVertex;
    uint meshlets[MESH_MESHLETS_PER_TASK];
};

layout(std430, set = 1, binding = 0) readonly buffer MeshMeshlets {
    uint meshMeshletWords[];
};
// Of one region and terrain pass.
layout(std430, set = 1, binding = 1) readonly buffer MeshTasks {
    ivec4 meshRegionOrigin; // in blocks
    MeshTask meshTasks[];
};
// Sodium's vertices.
layout(std430, set = 2, binding = 0) readonly buffer MeshVertices {
    uint meshVertexWords[];
};
