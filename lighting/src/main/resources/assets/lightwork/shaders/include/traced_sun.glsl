#ifndef LIGHTING_TRACED_SUN_GLSL
#define LIGHTING_TRACED_SUN_GLSL

// Shadows of the sun and moon from hardware rays, see "The sun and moon" in docs/RT-DESIGN.md. lightwork:shadow.glsl has this in
// every shader that asks for the sun, when it is compiled with LIGHTWORK_TRACED_SUN, and decides where grid rays take over.
#define u_TransmissionTex LightworkTracedAtlas
#include <lightwork:traced_terrain.glsl>
#include <lightwork:traced_mobs.glsl>
#include <lightwork:ray_disc.glsl>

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
    vec3 turn; // how far the sun goes in one step of its rays, 0 while it stands still
    float phase; // how much of a step it has gone
    uvec2 farScene; // what only casts shadows far from the camera, 0 where it is all in scene
    uvec2 farSections;
};

// same as in SunRecord
const uint SUN_HAS_ALL_MOBS = 1u; // so the map of them isn't needed
const uint SUN_HAS_MOBS = 2u;
const uint SUN_ONLY_EDGES = 4u;

// same as in AccelerationStructures
const uint MASK_SUN_ENTITIES = 8u;

// The sun never leaves the plane of walls facing north and south. Light that just grazes a surface isn't blocked by it.
const float SUN_GRAZING = 0.005;

// blocks over which maps take over towards the sides of the scene
const float SUN_BOX_FADE = 8.0;

// How far before the end of a ray the grid ray starts that answers for what lies beyond the scene, in blocks, so that a thin
// wall right at the end of the ray isn't left out by both.
const float SUN_MAP_OVERLAP = 4.0;

TracedSun tracedSun() {
    return TracedSun(LightworkTracedSun.xy);
}

// How much of the shadow at a point comes from rays, the rest being the maps'.
float tracedSunShare(vec3 cameraRelative) {
    if (LightworkTracedSun.xy == uvec2(0u) || tracedSun().reach <= 0.0) {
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

// What is left of the light of one point of the sun, 0 if something is in the way. seen is less than 1 at the edges of shadows from
// beyond the scene.
vec3 lightOfSun(TracedSun sun, vec3 start, vec3 direction, bool isPastTerrain, out float seen) {
    float rayLength = lengthInScene(sun, start, direction);
    vec3 origin = sun.cameraInScene + start;
    seen = 1.0;

    if (isPastTerrain) {
        return lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, origin, direction, rayLength);
    }

    // a grid ray answers for what is further away than the scene goes
    vec3 beyond = start + direction * (rayLength - min(rayLength * 0.5, SUN_MAP_OVERLAP));
    seen = lightwork_has_grid() ? lightwork_grid_light(lightwork_block_local(beyond), direction, 1.0e5) : 1.0;
    if (seen <= 0.0) {
        return vec3(0.0);
    }

    vec3 transmitted = lightAlongRay(sun.scene, sun.sections, sun.farScene, sun.farSections, MASK_TERRAIN | MASK_PLANTS, origin, direction, rayLength);

    if ((sun.flags & SUN_HAS_MOBS) != 0u && transmitted != vec3(0.0)) {
        transmitted *= lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, origin, direction, rayLength);
    }

    return transmitted;
}

// lightwork_grid_sun_reaching for the picture that the next frame's surfaces read (lightwork:post/shadow_mask.fsh): a grid ray, and
// where that meets the box of a mob a hardware ray for the mob as it is drawn. One is enough, as the picture is blurred.
float sunPastMobs(vec3 origin, out float reached) {
    vec3 start = lightwork_camera_relative(origin);
    lightwork_gridSkipsMovers = tracedSunShare(start) > 0.0 && (tracedSun().flags & (SUN_ONLY_EDGES | SUN_HAS_MOBS)) == (SUN_ONLY_EDGES | SUN_HAS_MOBS);
    float seen = lightwork_grid_sun_reaching(origin, reached);

    if (lightwork_gridSkipsMovers && lightwork_gridMetMover && seen > 0.0) {
        TracedSun sun = tracedSun();
        vec3 direction = LightworkShadowLightDirection.xyz;
        vec3 left = lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, sun.cameraInScene + start, direction, lengthInScene(sun, start, direction));
        seen *= max(left.r, max(left.g, left.b));
        reached = mobRayReached;
    }

    lightwork_gridSkipsMovers = false;
    return seen;
}

// Shadows that are locked to pixels of a texture would jump from one row of them to the next as the sun moves. So rays follow it in
// steps then, one after the other, and count for less the closer they are to their next one: each pixel fades. That takes two.
bool sunRaysTakeTurns(TracedSun sun) {
    return sun.turn != vec3(0.0) && lightwork_locked(LIGHTWORK_LOCK_SHADOWS);
}

const int SUN_UNKNOWN = 0;
const int SUN_SEEN = 1;
const int SUN_HIDDEN = 2;

// How much of the sun can be seen from a point, and in tint what coloured glass on the way makes of its light. isFromMap says that
// the map was enough to tell, at least about terrain, and the tint is unknown then.
float sunFromRays(vec3 cameraRelative, vec3 normal, out vec3 tint, out bool isFromMap) {
    TracedSun sun = tracedSun();
    vec3 axis = LightworkShadowLightDirection.xyz;
    // The back of a leaf or a flower is in the same place as its front, and must not be in the shadow of that. What has a volume
    // is still in its own.
    bool isTurnedAway = dot(normal, axis) < -SUN_GRAZING;
    vec3 start = cameraRelative + normal * (isTurnedAway ? -RAY_OFFSET : RAY_OFFSET);

    // A grid ray first where that is chosen: it knows every block, and of a mob only that its box is in the way. Hardware
    // rays follow where that is the case, for the mob as it is drawn.
    int known = SUN_UNKNOWN;
    if ((sun.flags & SUN_ONLY_EDGES) != 0u && lightwork_has_grid()) {
        bool tracesMobs = (sun.flags & SUN_HAS_MOBS) != 0u;
        vec3 seenFrom = isTurnedAway ? -normal : normal;
        // less than 1 at the soft edge of a shadow
        float seen;
        // Where last frame's rays are kept, those answer and no ray is sent here. Where a mob can be in the way that takes a
        // picture that hardware rays had their say in (sunPastMobs). Never on a mob itself, which was somewhere else a frame ago.
        bool isKept = !lightwork_gridOnMover
            && (lightwork_locked(LIGHTWORK_REUSED_MOB_SHADOWS) || !lightwork_grid_sun_meets_movers(lightwork_block_local(cameraRelative) + seenFrom * GRID_LIFT))
            && lightwork_reused_grid_sun_here(cameraRelative, seenFrom, seen);
        lightwork_gridMetMover = false;
        if (!isKept) {
            lightwork_gridSkipsMovers = tracesMobs;
            seen = lightwork_grid_sun(cameraRelative, seenFrom);
            lightwork_gridSkipsMovers = false;
        }
        known = seen > 0.0 ? SUN_SEEN : SUN_HIDDEN;
        if (known == SUN_SEEN && !(tracesMobs && lightwork_gridMetMover)) {
            isFromMap = true;
            tint = vec3(1.0);
            return seen;
        }
    }
    isFromMap = known != SUN_UNKNOWN;
    tint = vec3(1.0);

    if (known == SUN_HIDDEN) {
        return 0.0;
    }

    vec3 tangent;
    vec3 bitangent;
    acrossOf(axis, tangent, bitangent);
    float rotation = rotationOf(sun.cameraInScene + cameraRelative);
    bool isTakingTurns = sunRaysTakeTurns(sun);
    uint rays = isTakingTurns ? max(sun.rays, 2u) : sun.rays;
    float lit = 0.0;
    float count = 0.0;
    tint = vec3(0.0);

    for (uint i = 0u; i < rays; i++) {
        float inStep = isTakingTurns ? fract(sun.phase + float(i) / float(rays)) : 0.5;
        float weight = 1.0 - abs(2.0 * inStep - 1.0);
        float angle = rotation + float(i) * GOLDEN_ANGLE;
        float offset = sun.rays == 1u ? 0.0 : sun.size * sqrt((float(i) + 0.5) / float(sun.rays));
        vec3 direction = normalize(axis + sun.turn * (0.5 - inStep) + (tangent * cos(angle) + bitangent * sin(angle)) * offset);

        // a part of the sun that is behind the surface
        if (!isTurnedAway && dot(direction, normal) < -SUN_GRAZING) {
            continue;
        }

        float seen;
        vec3 transmitted = lightOfSun(sun, start, direction, known == SUN_SEEN, seen);
        count += weight;

        if (transmitted != vec3(0.0)) {
            lit += seen * weight;
            tint += transmitted * (seen * weight);
        }
    }

    tint = lit > 0.0 ? tint / lit : vec3(1.0);
    return count > 0.0 ? lit / count : 0.0;
}

#endif
