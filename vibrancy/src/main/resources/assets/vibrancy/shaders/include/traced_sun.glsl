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

// Whether the map is asked first, and rays only go where it leaves open what is lit
bool raysOnlyAtSunEdges() {
    return LiteTracedSun.xy != uvec2(0u) && (tracedSun().flags & SUN_ONLY_EDGES) != 0u;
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

    // what is further away than the scene goes is on the map
    seen = lite_kept_sun_shadow(start + direction * (rayLength - min(rayLength * 0.5, SUN_MAP_OVERLAP)), vec3(0.0), false);
    if (seen <= 0.0) {
        return vec3(0.0);
    }

    vec3 transmitted = lightAlongRay(sun.scene, sun.sections, sun.farScene, sun.farSections, MASK_TERRAIN | MASK_PLANTS, origin, direction, rayLength);

    if ((sun.flags & SUN_HAS_MOBS) != 0u && transmitted != vec3(0.0)) {
        transmitted *= lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, origin, direction, rayLength);
    }

    return transmitted;
}

// Shadows that are locked to pixels of a texture would jump from one row of them to the next as the sun moves. So rays follow it in
// steps then, one after the other, and count for less the closer they are to their next one: each pixel fades. That takes two.
bool sunRaysTakeTurns(TracedSun sun) {
    return sun.turn != vec3(0.0) && lite_locked(LITE_LOCK_SHADOWS);
}

const int SUN_UNKNOWN = 0;
const int SUN_SEEN = 1;
const int SUN_HIDDEN = 2;

// A surface that is seen from the side this much has too few texels to go by.
const float SUN_STEEPEST = 0.15;
// How far in front of a surface something on the map has to be to count, in blocks.
const float SUN_MAP_MARGIN = 0.02;
// How far to the side of its shadow the map can have something, in blocks: it is drawn for a light up to a tenth of a degree from the
// real one, which is this much for what is 40 blocks away.
const float SUN_MAP_ERROR = 0.07;

// A surface as the map sees it, in blocks across the light (xy) and along it, where less is closer to the sun
struct SunPlane {
    vec3 point;
    vec2 slope;
    vec2 texel; // where the point is on the map
};

// The kept map is two while the light moves, and the one that is closer to it is LiteSunShadow.
SunPlane sunPlane(vec3 start, vec3 facing, float blocksInDepth) {
    vec3 onMap = (LiteSunShadowMatrix * vec4(start, 1.0)).xyz;
    vec2 texel = (onMap.xy * 0.5 + 0.5) * LiteShadowMapInfo.x;
    return SunPlane(vec3(texel * LiteShadowMapInfo.y, lite_shadow_depth_from_ndc(onMap.z) * blocksInDepth), -facing.xy / facing.z, texel);
}

// How many blocks closer to the sun than the surface something on the map is, by its place in texels and its depth in blocks. Below 0
// where it is behind the surface, or the map empty.
float gapToSunPlane(SunPlane plane, vec2 texel, float depth) {
    return plane.point.z + dot(plane.slope, (texel - plane.texel) * LiteShadowMapInfo.y) - depth;
}

// For a sun that is a point: compares sixteen texels around one with the surface. They are next to each other, or further apart where
// the map is so fine that its own errors are larger.
int sunFromMap(SunPlane plane, float margin, float blocksInDepth) {
    vec2 center = floor(plane.texel + 0.5);
    float spread = max(1.0, floor(SUN_MAP_ERROR / LiteShadowMapInfo.y + 0.5));
    int covered = 0;

    for (int i = 0; i < 4; i++) {
        vec2 corner = center + vec2((i & 1) * 2 - 1, (i >> 1) * 2 - 1) * spread;
        vec4 depths = textureGather(LiteSunShadow, corner / LiteShadowMapInfo.x) * blocksInDepth;
        // in the order of textureGather
        covered += int(gapToSunPlane(plane, corner + vec2(-0.5, 0.5), depths.x) > margin);
        covered += int(gapToSunPlane(plane, corner + vec2(0.5, 0.5), depths.y) > margin);
        covered += int(gapToSunPlane(plane, corner + vec2(0.5, -0.5), depths.z) > margin);
        covered += int(gapToSunPlane(plane, corner + vec2(-0.5, -0.5), depths.w) > margin);
    }

    return covered == 0 ? SUN_SEEN : covered == 16 ? SUN_HIDDEN : SUN_UNKNOWN;
}

// The same for a sun of some size. Something can be in front of a part of it when it is no further to the side than the sun is wide
// from there, so this looks around in a spiral as far as that goes for the length of a ray.
int softSunFromMap(SunPlane plane, float margin, float blocksInDepth, float size, float rayLength) {
    const int PROBES = 32;
    const float NARROWEST = 0.01;
    float growth = pow(max(size * rayLength / NARROWEST, 1.0), 1.0 / float(PROBES - 1));
    float reach = NARROWEST;
    float narrowestHole = 1e9;
    float farthest = 0.0;
    float slack = max(LiteShadowMapInfo.y, SUN_MAP_ERROR);
    vec2 around = vec2(1.0, 0.0);

    for (int i = 0; i <= PROBES; i++) {
        // the first is the point itself
        float offset = i == 0 ? 0.0 : reach;
        vec2 place = plane.texel + around * offset / LiteShadowMapInfo.y;
        vec2 texel = clamp(floor(place), vec2(0.0), vec2(LiteShadowMapInfo.x - 1.0));
        float gap = gapToSunPlane(plane, texel + 0.5, texelFetch(LiteSunShadow, ivec2(texel), 0).r * blocksInDepth);

        if (gap <= margin) {
            narrowestHole = min(narrowestHole, offset);
        } else if (offset * 0.6 <= size * gap * 1.1 + slack) {
            // what is between two probes counts for the closer one
            farthest = max(farthest, gap);
        }

        // the hole only gets narrower with more probes, and what it is compared with only wider
        if (farthest > 0.0 && narrowestHole <= size * farthest * 1.2 + slack) {
            return SUN_UNKNOWN;
        }

        if (i > 0) {
            reach *= growth;
        }

        around = GOLDEN_TURN * around;
    }

    return farthest > 0.0 ? SUN_HIDDEN : SUN_SEEN;
}

// Whether the map leaves no doubt about a point, given where its rays start. It only has terrain in it.
int knownFromSunMap(TracedSun sun, vec3 start, vec3 normal) {
    if (!lite_feature(LITE_FEATURE_SUN_MAP)) {
        return SUN_UNKNOWN;
    }

    // the rows are the directions across the map and away from the sun
    mat3 toMap = transpose(mat3(LiteSunShadowMatrix));
    vec3 facing = vec3(dot(normalize(toMap[0]), normal), dot(normalize(toMap[1]), normal), dot(normalize(toMap[2]), normal));

    if (abs(facing.z) < SUN_STEEPEST) {
        return SUN_UNKNOWN;
    }

    float blocksInDepth = 1.0 / (length(toMap[2]) * (lite_shadow_depth_from_ndc(1.0) - lite_shadow_depth_from_ndc(0.0)));
    SunPlane plane = sunPlane(start, facing, blocksInDepth);
    vec2 inside = min(plane.texel, LiteShadowMapInfo.x - plane.texel);

    if (min(inside.x, inside.y) < 0.025 * LiteShadowMapInfo.x) {
        return SUN_UNKNOWN;
    }

    float margin = SUN_MAP_MARGIN * (1.0 + length(plane.slope));
    // rays that take turns spread out as those of a larger sun do
    float size = (sun.rays == 1u ? 0.0 : sun.size) + (sunRaysTakeTurns(sun) ? length(sun.turn) * 0.5 : 0.0);
    return size == 0.0 ? sunFromMap(plane, margin, blocksInDepth)
        : softSunFromMap(plane, margin, blocksInDepth, size, lengthInScene(sun, start, LiteShadowLightDirection.xyz));
}

// How much of the sun can be seen from a point, and in tint what coloured glass on the way makes of its light. isFromMap says that
// the map was enough to tell, at least about terrain, and the tint is unknown then.
float sunFromRays(vec3 cameraRelative, vec3 normal, out vec3 tint, out bool isFromMap) {
    TracedSun sun = tracedSun();
    vec3 axis = LiteShadowLightDirection.xyz;
    // The back of a leaf or a flower is in the same place as its front, and must not be in the shadow of that. What has a volume
    // is still in its own.
    bool isTurnedAway = dot(normal, axis) < -SUN_GRAZING;
    vec3 start = cameraRelative + normal * (isTurnedAway ? -RAY_OFFSET : RAY_OFFSET);

    int known = (sun.flags & SUN_ONLY_EDGES) != 0u ? knownFromSunMap(sun, start, normal) : SUN_UNKNOWN;
    isFromMap = known != SUN_UNKNOWN;
    tint = vec3(1.0);

    if (known == SUN_HIDDEN) {
        return 0.0;
    }
    if (known == SUN_SEEN && (sun.flags & SUN_HAS_MOBS) == 0u) {
        return 1.0;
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
