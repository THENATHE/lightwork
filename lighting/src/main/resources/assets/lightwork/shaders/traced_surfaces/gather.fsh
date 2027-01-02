#version 460
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require

// The light that a point of a surface gets from the surfaces around it
#include <lightwork:traced_terrain.glsl>
#include <lightwork:traced_surfaces.glsl>
#include <lightwork:traced_pages.glsl>
#include <lightwork:traced_gather.glsl>

layout(location = 0) flat in int v_Job;

layout(location = 0) out vec4 fragColor;

void main() {
    Job job = Jobs(u_Work.xy).at[v_Job];
    vec2 place = (floor(gl_FragCoord.xy) - vec2(pageOrigin(job.page))) / float(PAGE_SIZE - 1);
    int round = int(job.place >> 16 & 0xFFu);
    fragColor = gatherAt(surfaceFrame(job), place, round, job.rounds, RAYS_PER_TEXEL * job.rounds) * job.weight;
}
