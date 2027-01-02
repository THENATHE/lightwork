// How much of a block light reaches a point, as a colour. Terrain shadows come from a LightShadowProvider, each supplies
// vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps)
// and picks it with the define from LightShadowProvider.shaderDefine. Entity shadows are the same for all of them.
#include <lightwork:shadow_map.glsl>
#include <lightwork:grid_light.glsl>

// the maps of all lights, one row for each
uniform sampler2D u_EntityShadowTex;
uniform sampler2D u_EntityTintTex;
uniform sampler2D u_EntityTintDepthTex;

const int FLAG_ENTITIES = 1;
const int FLAG_ENTITY_TINT = 4;

// What a light has shadow maps of, and where they are: the row of those of entities, and for terrain what shadow_map.glsl
// calls a place.
struct LightMaps {
    int flags;
    int entityRow;
    int solid;
    int tint;
};

LightMaps readLightMaps(int flags, int places) {
    return LightMaps(flags & 127, places & 255, flags >> 7, places >> 8);
}

// What a point has to know to be compared with the shadow maps of a light. Each looks at 4x4 texels, and all of it is relative
// to the place where the four in the middle meet.
struct ShadowMapSample {
    vec2 texel;
    ivec2 minTexel;
    ivec2 maxTexel;
    ivec2 origin; // of the light's maps in the texture, which has those of others beside them
    vec2 center;
    vec2 shift; // from there to the point, in texels
    float self; // how far along the axis of its view the point is
    float limit; // the least nearness that is in front of the surface, at the center
    vec2 slope; // how much that changes from one texel to the next
};

// how much closer to the light something has to be than the surface, as a factor, to count as in front of it
const float MIN_GAP = 1.002;
// Half the width of a flame, in blocks: how soft the edges of shadows from maps are. Rays have a size of their own.
const float FLAME_SIZE = 0.06;
// edges are never sharper than this many texels to each side, so that they glide over the texels as a light moves
const float LEAST_BLUR = 1.25;

ShadowMapSample locateInShadowMap(vec3 lightToFrag, vec3 normal, float radius, ivec2 origin) {
    int face = directionToFace(lightToFrag);
    vec3 faceSpace = directionToFaceSpace(lightToFrag, face);
    ivec2 minTexel = ivec2(face * int(SHADOW_FACE_SIZE), 0);
    vec2 texel = (faceSpace.xy / faceSpace.z * 0.5 + 0.5) * SHADOW_FACE_SIZE;
    // stays on this face, where the texels next to it are on another
    vec2 center = clamp(floor(texel + 0.5), 2.0, SHADOW_FACE_SIZE - 2.0);

    // the inverse distance of a plane changes linearly across the map, and so does its nearness
    vec3 plane = directionToFaceSpace(normal, face) / dot(normal, lightToFrag);
    float limit = dot(plane, vec3(center / SHADOW_FACE_SIZE * 2.0 - 1.0, 1.0)) * MIN_GAP * radius - 1.0;
    vec2 slope = plane.xy * (2.0 / SHADOW_FACE_SIZE * MIN_GAP * radius);

    return ShadowMapSample(
        texel + vec2(minTexel),
        minTexel,
        minTexel + int(SHADOW_FACE_SIZE) - 1,
        origin,
        center + vec2(minTexel),
        clamp(texel - center, -0.5, 0.5),
        faceSpace.z,
        limit,
        slope
    );
}

ShadowMapSample locateInEntityMaps(vec3 lightToFrag, vec3 normal, float radius, LightMaps maps) {
    return locateInShadowMap(lightToFrag, normal, radius, ivec2(0, maps.entityRow * int(SHADOW_FACE_SIZE)));
}

// How much of a flame something in the map hides from a point, from 0 to 1. Every texel is a small piece of what casts the
// shadow. It counts if it is in front of the surface and between the point and some part of the flame, which reaches the
// further around a shadow the further away it is cast from. Pieces beside that say nothing: a wall next to a floor is in
// front of it as well.
float coveredBy(sampler2D map, ShadowMapSample location, float radius) {
    vec2 inTexture = location.center + vec2(location.origin);
    vec2 size = vec2(textureSize(map, 0));
    vec4 nearnesses[4];
    vec4 inFronts[4];
    bool isAnyInFront = false;

    for (int i = 0; i < 4; i++) {
        vec2 offset = vec2((i & 1) * 2 - 1, (i >> 1) * 2 - 1);
        // in the order of textureGather
        vec4 x = offset.x + vec4(-0.5, 0.5, 0.5, -0.5);
        vec4 y = offset.y + vec4(0.5, 0.5, -0.5, -0.5);
        // the map is 0 where it is empty
        nearnesses[i] = shadowNearness(textureGather(map, (inTexture + offset) / size));
        vec4 limits = location.limit + x * location.slope.x + y * location.slope.y;
        inFronts[i] = vec4(greaterThan(nearnesses[i], max(limits, 0.0)));
        isAnyInFront = isAnyInFront || inFronts[i] != vec4(0.0);
    }

    // Most points have nothing in front of them at all. That hides nothing, however far a shadow would blur there.
    if (!isAnyInFront) {
        return 0.0;
    }

    float covered = 0.0;
    float total = 0.0;

    for (int i = 0; i < 4; i++) {
        vec2 offset = vec2((i & 1) * 2 - 1, (i >> 1) * 2 - 1);
        vec4 x = offset.x + vec4(-0.5, 0.5, 0.5, -0.5);
        vec4 y = offset.y + vec4(0.5, 0.5, -0.5, -0.5);
        vec4 nearness = nearnesses[i];
        vec4 inFront = inFronts[i];

        vec4 distances = radius / (nearness + 1.0);
        vec4 blur = FLAME_SIZE * max(1.0 - distances / location.self, 0.0) / distances * (SHADOW_FACE_SIZE * 0.5);
        vec4 across = abs(x - location.shift.x);
        vec4 along = abs(y - location.shift.y);
        vec4 counts = clamp(blur + LEAST_BLUR - max(across, along), 0.0, 1.0);
        // of a square of 3x3 texels around the point
        vec4 share = clamp(2.0 - across, 0.0, 1.0) * clamp(2.0 - along, 0.0, 1.0);

        covered += dot(share, inFront * counts);
        total += dot(share, 1.0 - inFront * (1.0 - counts));
    }

    return covered / max(total, 1e-4);
}

// What glass and the like leave of the light
vec3 tintBehind(sampler2D depth, sampler2D color, ShadowMapSample location, float radius) {
    float covered = coveredBy(depth, location, radius);

    if (covered <= 0.0) {
        return vec3(1.0);
    }

    vec4 tint = fetchLinear(color, location.texel, location.minTexel, location.maxTexel, location.origin);
    return mix(vec3(1.0), mix(tint.rgb, vec3(1.0), tint.a), covered);
}

#ifdef SHADOW_MAPS
#include <lightwork:shadow_map_term.glsl>
#endif
#ifdef RAY_QUERY
#include <lightwork:ray_query_term.glsl>

vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
    return tracedShadow(lightToFrag, normal, brightness, maps.flags);
}
#endif

// brightness is what the light adds to the screen where nothing is in its way.
vec3 blockLightShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
#ifdef LIGHTWORK_GRID_RAYS
    // Where shaders can follow addresses there is a grid, and no map is ever drawn. In the few frames of a new world before
    // it is there nothing casts a shadow, neither from lamps nor from the sun. Without the maps' code in here the shaders that
    // send rays of their own are less than half as long and keep a good deal less for each pixel.
#ifdef RAY_QUERY
    // hardware rays, which ask the block grid first where that is chosen
    return terrainShadow(lightToFrag, normal, radius, brightness, maps);
#else
    // one hard ray through the block grid answers for terrain and mobs alike
    return lightwork_has_grid() ? vec3(gridLightSeen(lightToFrag, normal)) : vec3(1.0);
#endif
#else
    float past = 1.0;

    if ((maps.flags & FLAG_ENTITIES) != 0) {
        past -= coveredBy(u_EntityShadowTex, locateInEntityMaps(lightToFrag, normal, radius, maps), radius);

        if (past <= 0.0) {
            return vec3(0.0);
        }
    }

    vec3 light = terrainShadow(lightToFrag, normal, radius, brightness, maps) * past;

    if ((maps.flags & FLAG_ENTITY_TINT) != 0) {
        ShadowMapSample location = locateInEntityMaps(lightToFrag, normal, radius, maps);
        light *= tintBehind(u_EntityTintDepthTex, u_EntityTintTex, location, radius);
    }

    return light;
#endif
}
