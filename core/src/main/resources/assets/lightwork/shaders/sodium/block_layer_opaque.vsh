#version 450 core
#extension GL_ARB_separate_shader_objects : require
#extension GL_EXT_fragment_shading_rate : enable

// Lightwork's stand-in for Sodium's chunk vertex shader. Sodium's own includes unpack the vertex
// format and supply the globals, so a change to Sodium's packing reaches this shader unchanged;
// only the uniforms below are Sodium's interface. LIGHTWORK_SODIUM_CAMERA_OFFSET is defined for
// Sodium versions whose globals carry u_CameraOffset (0.9.3-beta.5 and later).

#include <sodium:globals.glsl>
#include <sodium:fog.glsl>
#include <sodium:chunk_vertex.glsl>
#include <lightwork:terrain_parts.glsl>
#ifdef LIGHTWORK_TERRAIN_SHADING
#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:hooks.glsl>
#endif
#include <lightwork:hooks/ambient_vertex.glsl>
#ifdef LIGHTWORK_TERRAIN_SHADING
#include <lightwork:corner_shade_vertex.glsl>
#include <lightwork:shading_rate.glsl>
#include <lightwork:shading_rate_vertex.glsl>
#endif

layout(location = 0) out vec4 lightwork_vertexColor;
layout(location = 1) out vec2 lightwork_atlasUv;

#ifdef USE_FOG
layout(location = 2) out vec2 lightwork_fogDistance;
#endif
// How far a newly loaded section has faded in (Sodium's section times and fade period), 1 once it
// has. Worked out whether or not Sodium's own fog is compiled in: Lightwork fogs the land itself.
layout(location = 3) out float lightwork_fadeIn;
layout(location = 4) out vec3 lightwork_cameraRelative;
layout(location = 5) out vec2 lightwork_lightCoord;
#ifdef LIGHTWORK_TERRAIN_FOG
layout(location = 6) out float lightwork_mistWisps;
#endif
#ifdef LIGHTWORK_TERRAIN_SWAY
// Where the vertex is without wind. That is how everything casts its shadow, and whatever is looked up
// for a place on the surface (light, shadows, snow) is looked up from there, so that it sways along.
layout(location = 7) out vec3 lightwork_stillPosition;
#endif

// When each section of the region appeared, for its fade-in (negative: not fading).
uniform isamplerBuffer u_SectionTimeInfo;

layout(push_constant) uniform PC {
    vec3 u_RegionOffset;
    int u_CurrentTime;
    uint u_RegionID;
};

// A region is 8 x 4 x 8 sections. The draw id holds the section's cell in its region: y in bits
// 0-1, z in bits 2-4, x in bits 5-7 (Sodium's LocalSectionIndex).
vec3 lightwork_section_offset(uint drawId) {
    uint x = (drawId >> 5u) & 7u;
    uint y = drawId & 3u;
    uint z = (drawId >> 2u) & 7u;
    return vec3(x, y, z) * 16.0;
}

// The lamps' light is drawn over the terrain where it has the very same depth, by a shader of its own that puts the
// vertices there in the same steps (the lighting module's terrain_position.glsl).
invariant gl_Position;

void main() {
    _vert_init();

    vec3 regionToSection = u_RegionOffset + lightwork_section_offset(_draw_id);
    vec3 position = _vert_position + regionToSection;
#ifdef LIGHTWORK_SODIUM_CAMERA_OFFSET
    position -= u_CameraOffset;
#endif
    lightwork_atlasUv = _vert_tex_diffuse_coord + _vert_tex_diffuse_coord_bias * u_TexCoordShrink;
#ifdef LIGHTWORK_TERRAIN_SWAY
    lightwork_stillPosition = position;
    if (lightwork_world_pass()) {
        vec3 unmoved = position;
        position += lightwork_vegetation_offset(unmoved, _vert_tex_diffuse_coord, _vert_tex_diffuse_coord_bias);
        position += lightwork_hanging_offset(unmoved);
    }
#endif

#ifdef USE_FOG
    lightwork_fogDistance = getFragDistance(position);
#endif
    int appearedAt = texelFetch(u_SectionTimeInfo, int(u_RegionID * 256u + _draw_id)).r;
    lightwork_fadeIn = appearedAt < 0 ? 1.0 : clamp(float(u_CurrentTime - appearedAt) * u_FadePeriodInv, 0.0, 1.0);

    gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0);

    // The lightmap is sampled per fragment, after shadows have had their say.
    lightwork_vertexColor = _vert_color;
#ifdef LIGHTWORK_TERRAIN_SHADING
    lightwork_pass_corner_shade(_vert_color, gl_VertexIndex);
#endif
    lightwork_cameraRelative = position;
    // Sodium stores light with a half-texel (+8) already added; vanilla's lightmap sampling adds it
    // itself, so take it back out.
    lightwork_lightCoord = _vert_tex_light_coord * 256.0 - 8.0;
    lightwork_pass_ambient(regionToSection);
#ifdef LIGHTWORK_TERRAIN_FOG
    lightwork_mistWisps = lightwork_vertex_wisps(position);
#endif
#ifdef LIGHTWORK_TERRAIN_SHADING
    lightwork_pass_shading_rate(_vert_tex_diffuse_coord, _vert_tex_diffuse_coord_bias, lightwork_lightCoord, position);
#endif
}
