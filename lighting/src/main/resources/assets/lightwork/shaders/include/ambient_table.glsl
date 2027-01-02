// Finds a section's light in the volume, for vertex shaders of terrain
#include <lightwork:ambient_volume.glsl>

uniform sampler2D u_AmbientTable;

// Its place in the table. The origin is relative to the camera's block like Sodium's region offset.
ivec3 ambientSection(vec3 origin) {
    return ivec3(mod(floor((origin + u_AmbientOrigin.xyz) / 16.0 + 0.5), AMBIENT_TABLE));
}

// First texel of the section's tile, z: strength
vec3 ambientTile(ivec3 section) {
    vec3 entry = texelFetch(u_AmbientTable, ivec2(section.x, section.y * int(AMBIENT_TABLE.z) + section.z), 0).xyz;
    return vec3(floor(entry.xy * 255.0 + 0.5) * AMBIENT_TILE, entry.z);
}

// Its place in TracedSurfaces' table
int tracedSection(ivec3 section) {
    return (section.y * int(AMBIENT_TABLE.z) + section.z) * int(AMBIENT_TABLE.x) + section.x;
}
