// Mobs as ray queries see them, see "Entities" in docs/RT-DESIGN.md. They have a scene of their own.

struct MobQuad {
    uint uv[4];
    uvec2 texels;
    uint color; // what the texture is multiplied with
    uint sizeAndKind; // width and height of the texture in twelve bits each
};

layout(buffer_reference, std430, buffer_reference_align = 8) readonly buffer MobQuads { MobQuad at[]; };
layout(buffer_reference, std430, buffer_reference_align = 8) readonly buffer MobTable { uvec2 at[]; }; // of MobQuads, without the solid ones
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer MobTexels { uint at[]; };

// same as in MobPose
const uint KIND_MOB_TINT = 2u;

// same as in EntityGeometry, which the shadow maps go by
const float MOB_CUTOUT = 0.1;
const float MOB_TINT_CUTOFF = 0.95;

// A mob can be a frame or two ahead of its structure, and must not be in the shadow of where it was
const float MOB_RAY_START = 0.06;

vec4 sampleMobQuad(MobQuad quad, uint primitive, vec2 barycentrics) {
    bool isSecond = (primitive & 1u) != 0u;
    vec2 a = unpackUnorm2x16(quad.uv[0]);
    vec2 b = unpackUnorm2x16(quad.uv[isSecond ? 2 : 1]);
    vec2 c = unpackUnorm2x16(quad.uv[isSecond ? 3 : 2]);
    ivec2 size = ivec2(quad.sizeAndKind & 0xFFFu, (quad.sizeAndKind >> 12) & 0xFFFu);
    ivec2 texel = clamp(ivec2((a + (b - a) * barycentrics.x + (c - a) * barycentrics.y) * vec2(size)), ivec2(0), size - 1);
    return unpackUnorm4x8(MobTexels(quad.texels).at[texel.y * size.x + texel.x]) * unpackUnorm4x8(quad.color);
}

// How far the last ray went before a mob stopped it, 0 for one that wasn't stopped
float mobRayReached = 0.0;

// What is left of the light after all mobs on the way, with the same rules as lightAlongRay. Mobs with nothing of the mask are not there.
vec3 lightPastMobs(uvec2 scene, uvec2 table, uint mask, vec3 origin, vec3 direction, float rayLength) {
    mobRayReached = 0.0;

    if (rayLength <= MOB_RAY_START) {
        return vec3(1.0);
    }

    vec3 transmitted = vec3(1.0);
    rayQueryEXT query;
    rayQueryInitializeEXT(query, accelerationStructureEXT(scene), gl_RayFlagsTerminateOnFirstHitEXT | gl_RayFlagsCullFrontFacingTrianglesEXT,
        mask, origin, MOB_RAY_START, direction, rayLength);

    while (rayQueryProceedEXT(query)) {
        MobQuads quads = MobQuads(MobTable(table).at[rayQueryGetIntersectionInstanceCustomIndexEXT(query, false)]);
        uint primitive = uint(rayQueryGetIntersectionPrimitiveIndexEXT(query, false));
        MobQuad quad = quads.at[primitive >> 1];
        vec4 color = sampleMobQuad(quad, primitive, rayQueryGetIntersectionBarycentricsEXT(query, false));
        bool isTint = quad.sizeAndKind >> 24 == KIND_MOB_TINT;

        if (color.a >= (isTint ? MOB_TINT_CUTOFF : MOB_CUTOUT)) {
            rayQueryConfirmIntersectionEXT(query);
        } else if (isTint && color.a >= MOB_CUTOUT) {
            transmitted *= mix(vec3(1.0), color.rgb, color.a);
        }
    }

    if (rayQueryGetIntersectionTypeEXT(query, true) == gl_RayQueryCommittedIntersectionNoneEXT) {
        return transmitted;
    }

    mobRayReached = rayQueryGetIntersectionTEXT(query, true);
    return vec3(0.0);
}
