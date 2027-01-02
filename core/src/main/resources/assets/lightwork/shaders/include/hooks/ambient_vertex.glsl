#ifndef LIGHTWORK_HOOK_AMBIENT_VERTEX_GLSL
#define LIGHTWORK_HOOK_AMBIENT_VERTEX_GLSL

// The vertex side of hooks/ambient.glsl: where in the lighting module's light volume the vertex lies. Only
// Sodium's terrain has it, as it reads Sodium's unpacked vertex.
#if defined(LIGHTWORK_AMBIENT_HOOK) && !defined(OIT_ALPHA_ONLY)
#include <lightwork:ambient_table.glsl>

#ifdef TRACED_LIGHT
layout(location = 8) flat out int v_TracedSection; // read by lightwork:traced_light.glsl
#endif
layout(location = 9) out vec3 v_AmbientPosition;   // relative to the section, before sway
layout(location = 10) flat out vec3 v_AmbientTile; // the section's tile in the volume, z its strength

// sectionOrigin is relative to the camera's block, as Sodium's region offset is.
void lightwork_pass_ambient(vec3 sectionOrigin) {
    ivec3 section = ambientSection(sectionOrigin);
    v_AmbientPosition = _vert_position;
    v_AmbientTile = ambientTile(section);
#ifdef TRACED_LIGHT
    v_TracedSection = tracedSection(section);
#endif
}

#else

void lightwork_pass_ambient(vec3 sectionOrigin) {
}

#endif

#endif
