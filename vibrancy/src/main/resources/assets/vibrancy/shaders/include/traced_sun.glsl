#ifndef VIBRANCY_TRACED_SUN_GLSL
#define VIBRANCY_TRACED_SUN_GLSL

// Shadows of the sun and moon from rays, see "The sun and moon" in docs/RT-DESIGN.md. litelights:shadow.glsl has this in every
// shader that asks for the sun, when it is compiled with LITE_TRACED_SUN, and decides where maps take over.
#define u_TransmissionTex LiteTracedAtlas
#include <vibrancy:traced_terrain.glsl>
#include <vibrancy:traced_mobs.glsl>
#include <vibrancy:ray_disc.glsl>

// Written by SunRecord. All zero in a frame that has nothing to trace against.
layout(buffer_reference, std430, buffer_reference_align = 16) readonly buffer TracedSun {
    uvec2 scene;
    uvec2 sections;
    uvec2 mobScene;
    uvec2 mobTable;
    vec3 cameraInScene;
    float size; // half the width of the sun, one block away
    vec3 boxMin; // relative to the camera, what is outside isn't in the scene
    float reach;
    vec3 boxMax;
    uint flags;
    uint rays;
};

// same as in SunRecord
const uint SUN_HAS_ALL_MOBS = 1u; // so the map of them isn't needed
const uint SUN_HAS_MOBS = 2u;

// same as in AccelerationStructures
const uint MASK_SUN_ENTITIES = 8u;

// The sun never leaves the plane of walls facing north and south. Light that just grazes a surface isn't blocked by it.
const float SUN_GRAZING = 0.005;

// blocks over which maps take over towards the sides of the scene
const float SUN_BOX_FADE = 8.0;

// How far maps are asked about what rays have already been through, in blocks. Their bias against surfaces that shadow
// themselves goes the other way, and would leave out a thin wall right at the end of a ray.
const float SUN_MAP_OVERLAP = 4.0;

TracedSun tracedSun() {
    return TracedSun(LiteTracedSun.xy);
}

// How much of the shadow at a point comes from rays, the rest being the maps'.
float tracedSunShare(vec3 cameraRelative) {
    if (LiteTracedSun.xy == uvec2(0u) || tracedSun().reach <= 0.0) {
        return 0.0;
    }

    TracedSun sun = tracedSun();
    vec3 inside = min(cameraRelative - sun.boxMin, sun.boxMax - cameraRelative);
    float sides = smoothstep(0.0, SUN_BOX_FADE, min(inside.x, min(inside.y, inside.z)));
    return sides * (1.0 - smoothstep(sun.reach * 0.75, sun.reach, length(cameraRelative)));
}

bool raysHaveAllMobs() {
    return (tracedSun().flags & SUN_HAS_ALL_MOBS) != 0u;
}

float lengthInScene(TracedSun sun, vec3 start, vec3 direction) {
    // the sun goes from east to west, so its way has no north or south in it
    direction = mix(direction, vec3(1e-9), lessThan(abs(direction), vec3(1e-9)));
    vec3 toSides = (mix(sun.boxMin, sun.boxMax, greaterThan(direction, vec3(0.0))) - start) / direction;
    return max(min(toSides.x, min(toSides.y, toSides.z)), 0.0);
}

// What is left of the light of one point of the sun, 0 if something is in the way
vec3 lightOfSun(TracedSun sun, vec3 start, vec3 direction) {
    float rayLength = lengthInScene(sun, start, direction);

    // What is further away than the scene goes is on the map. That has the same shadow all along the way to the sun, so the edges
    // are as sharp as they would be here.
    float mapStart = rayLength - min(rayLength * 0.5, SUN_MAP_OVERLAP);
    if (lite_realtime_lookup(LiteSunShadowPrev, start + direction * mapStart, vec3(0.0), 0.0) <= 0.0) {
        return vec3(0.0);
    }

    vec3 origin = sun.cameraInScene + start;
    vec3 transmitted = lightAlongRay(sun.scene, sun.sections, MASK_TERRAIN | MASK_PLANTS, origin, direction, rayLength);

    if ((sun.flags & SUN_HAS_MOBS) != 0u && transmitted != vec3(0.0)) {
        transmitted *= lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, origin, direction, rayLength);
    }

    return transmitted;
}

// How much of the sun can be seen from a point, and in tint what coloured glass on the way makes of its light. Rays of something
// that sways start as far away from it as it moves, or it would be in its own shadow.
float sunFromRays(vec3 cameraRelative, vec3 normal, float sway, out vec3 tint) {
    TracedSun sun = tracedSun();
    vec3 axis = LiteShadowLightDirection.xyz;
    // The back of a leaf or a flower is in the same place as its front, and must not be in the shadow of that. What has a volume
    // is still in its own.
    bool isTurnedAway = dot(normal, axis) < -SUN_GRAZING;
    float clearance = RAY_OFFSET + sway;
    vec3 start = cameraRelative + normal * (isTurnedAway ? -clearance : clearance);

    vec3 tangent;
    vec3 bitangent;
    acrossOf(axis, tangent, bitangent);
    float rotation = rotationOf(sun.cameraInScene + cameraRelative);
    float lit = 0.0;
    float count = 0.0;
    tint = vec3(0.0);

    for (uint i = 0u; i < sun.rays; i++) {
        float angle = rotation + float(i) * GOLDEN_ANGLE;
        float offset = sun.rays == 1u ? 0.0 : sun.size * sqrt((float(i) + 0.5) / float(sun.rays));
        vec3 direction = normalize(axis + (tangent * cos(angle) + bitangent * sin(angle)) * offset);

        // a part of the sun that is behind the surface
        if (!isTurnedAway && dot(direction, normal) < -SUN_GRAZING) {
            continue;
        }

        vec3 transmitted = lightOfSun(sun, start, direction);
        count += 1.0;

        if (transmitted != vec3(0.0)) {
            lit += 1.0;
            tint += transmitted;
        }
    }

    tint = lit > 0.0 ? tint / lit : vec3(1.0);
    return count > 0.0 ? lit / count : 0.0;
}

#endif
