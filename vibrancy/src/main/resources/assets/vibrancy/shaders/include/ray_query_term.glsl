// Shadows of terrain and mobs from hardware ray queries, see docs/RT-DESIGN.md. The extensions are enabled at the top of render_ray_query.fsh.
#include <vibrancy:traced_terrain.glsl>
#include <vibrancy:traced_mobs.glsl>

layout(buffer_reference, std430, buffer_reference_align = 16) readonly buffer TracedLight {
    vec3 position; // relative to the origin of the structure
    float size;
    uvec2 sections;
    uvec2 mobScene;
    uvec2 mobTable;
    uint rays;
    uint mobMask; // see MobMasks
};

uniform sampler2D u_ShadowTex;
uniform sampler2D u_TranslucentDepthTex;

const int FLAG_TRANSLUCENT = 2;
const int FLAG_ONLY_EDGES = 8;
const int FLAG_MOBS = 16;
const int FLAG_SOFT = 32;
const int FLAG_SHARED = 64; // with the pixels next to it, see shared_rays.glsl

// light that adds less than this to the screen isn't worth a ray, its shadow map can be wrong about an edge
const float FAINT = 3.0 / 255.0;

// Compares 4x4 texels around a point with the plane of the surface it is on. Returns how many are covered by something in
// front of it: 0 means that nothing near the point casts a shadow on it, 16 that all of it is in shadow. The least depth that
// counts as in front changes linearly across the map: limit is the one at center, where four texels meet, slope the change
// from one texel to the next. Raises nearest to the nearness of what is closest to the light among it.
int countCovered(sampler2D map, ivec2 origin, vec2 center, float limit, vec2 slope, inout float nearest) {
    // in the order of textureGather
    vec4 limits = limit + vec4(slope.y - slope.x, slope.x + slope.y, slope.x - slope.y, -slope.x - slope.y) * 0.5;
    vec2 inTexture = center + vec2(origin);
    vec2 size = vec2(textureSize(map, 0));
    int covered = 0;

    for (int i = 0; i < 4; i++) {
        vec2 offset = vec2((i & 1) * 2 - 1, (i >> 1) * 2 - 1);
        // the map is 0 where it is empty
        vec4 nearness = shadowNearness(textureGather(map, (inTexture + offset) / size));
        bvec4 isCovered = greaterThan(nearness, max(limits + dot(slope, offset), 0.0));
        nearest = max(nearest, max(max(nearness.x, nearness.y), max(nearness.z, nearness.w)));
        covered += int(isCovered.x) + int(isCovered.y) + int(isCovered.z) + int(isCovered.w);
    }

    return covered;
}

// Whether the shadow map leaves no doubt about a point. If so, isLit is the answer. If not, nothing that matters is closer to
// the light than clearance, as a part of the way to the point.
bool isKnownFromShadowMap(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps, out bool isLit, out float clearance) {
    int face = directionToFace(lightToFrag);
    vec3 faceSpace = directionToFaceSpace(lightToFrag, face);
    vec2 texel = (faceSpace.xy / faceSpace.z * 0.5 + 0.5) * SHADOW_FACE_SIZE;
    // stays on this face, where the texels next to it are on another
    vec2 center = clamp(floor(texel + 0.5), 2.0, SHADOW_FACE_SIZE - 2.0);

    // the inverse distance of a plane changes linearly across the map, and so does its nearness
    vec3 plane = directionToFaceSpace(normal, face) / dot(normal, lightToFrag);
    float limit = (dot(plane, vec3(center / SHADOW_FACE_SIZE * 2.0 - 1.0, 1.0)) * MIN_GAP * radius - 1.0);
    vec2 slope = plane.xy * (2.0 / SHADOW_FACE_SIZE * MIN_GAP * radius);

    center.x += float(face) * SHADOW_FACE_SIZE;
    float nearest = 0.0;
    int covered = countCovered(u_ShadowTex, shadowMapOrigin(maps.solid), center, limit, slope, nearest);
    bool isTinted = covered < 16 && (maps.flags & FLAG_TRANSLUCENT) != 0 && countCovered(u_TranslucentDepthTex, shadowMapOrigin(maps.tint), center, limit, slope, nearest) > 0;

    clearance = shadowNearnessToDistance(nearest, radius) / faceSpace.z;
    isLit = covered < 8;
    return !isTinted && (covered == 0 || covered == 16 || brightness < FAINT);
}

#include <vibrancy:traced_penumbra.glsl>

// Both are called by every pixel, one before anything looks for a shadow and one after. texCoord is the pixel's place in its
// texture, which is textureSize texels wide and high.
void startSharing(vec3 lightToFrag, vec3 normal, vec2 texCoord, vec2 textureSize, int flags) {
    if ((flags & FLAG_SHARED) != 0) {
        vec2 texel = texCoord * textureSize;
        vec3 alongU;
        vec3 alongV;
        texelSteps(textureSize, dFdx(texCoord), dFdy(texCoord), dFdx(lightToFrag), dFdy(lightToFrag), alongU, alongV);

        // where shadows are locked to texels, the pixel asks about the centre of its own
        vec2 toCentre = floor(texel) + 0.5 - texel;
        vec3 asked = lite_shadows_at_texels() ? lightToFrag + alongU * toCentre.x + alongV * toCentre.y : lightToFrag;
        startSharing(TracedLight(u_ShadowData.zw).position + asked - normal * 0.5, normal, texel, alongU, alongV,
                lite_blurs(LITE_SOFT_EDGES | LITE_SOFT_DISTANCE), lite_blurs(LITE_BLUR_OVER_TEXELS));
    }
}

// Softer with distance for one ray: the four pixels of a square send theirs to four parts of the lamp, which is size blocks
// in radius. What is in the way hides some of those and not others, the more so the further it is from the surface, and
// that costs nothing. Returns the way to the pixel's part.
//
// clearance is how much of the way from the light is clear where a map was asked first, and 0 where none was. The map only
// tells that a point is near an edge when that is within two of its texels, so an edge can't be softer than that or it would
// end in a line: the lamp counts as smaller for what is close to it.
vec3 toPartOfLamp(vec3 toLight, vec3 normal, float size, float clearance) {
    if (clearance > 0.0) {
        vec3 along = abs(toLight);
        float known = 4.0 * max(along.x, max(along.y, along.z)) / SHADOW_FACE_SIZE;
        size = min(size, known * clearance / max(1.0 - clearance, 1e-3));
    }

    vec3 tangent;
    vec3 bitangent;
    acrossOf(normalize(toLight), tangent, bitangent);
    vec2 onLamp = AROUND_PLACE[numberInSquare()] * size;
    vec3 way = toLight + tangent * onLamp.x + bitangent * onLamp.y;
    // a part of the lamp that is behind the surface
    return dot(way, normal) > 0.0 ? way : toLight;
}

vec3 sharedWithSquare(vec3 shadow, int flags) {
    return (flags & FLAG_SHARED) != 0 ? averageOfSquare(shadow) : shadow;
}

vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
    TracedLight light = TracedLight(u_ShadowData.zw);
    lightToFrag += ontoFace;
    hasAnswer = true;

    if ((maps.flags & FLAG_SOFT) != 0 && brightness >= FAINT) {
        return softShadow(light, lightToFrag, normal, radius, maps);
    }

    bool isLit;
    float clearance = 0.0;
    bool isKnown = (maps.flags & FLAG_ONLY_EDGES) != 0 && isKnownFromShadowMap(lightToFrag, normal, radius, brightness, maps, isLit, clearance);

    // the map doesn't have mobs in it
    if (isKnown && (!isLit || (maps.flags & FLAG_MOBS) == 0 || brightness < FAINT)) {
        return vec3(isLit ? 1.0 : 0.0);
    }

    vec3 toLight = -lightToFrag - normal * RAY_OFFSET;
    float distanceToLight = length(toLight);

    if (distanceToLight <= SHADOW_NEAR) {
        return vec3(1.0);
    }

    if ((maps.flags & FLAG_SHARED) != 0 && lite_blurs(LITE_SOFT_DISTANCE)) {
        toLight = toPartOfLamp(toLight, normal, light.size, clearance);
        distanceToLight = length(toLight);
    }

    vec3 direction = toLight / distanceToLight;
    vec3 transmitted = vec3(1.0);

    if ((maps.flags & FLAG_MOBS) != 0) {
        transmitted = lightPastMobs(light.mobScene, light.mobTable, light.mobMask, light.position - toLight, direction, distanceToLight - SHADOW_NEAR);

        if (isKnown || transmitted == vec3(0.0)) {
            return transmitted;
        }
    }

    // with some slack, as the map only has the distance at the middle of each texel
    float rayLength = distanceToLight - max(SHADOW_NEAR, distanceToLight * clearance * 0.97 - 0.1);

    return transmitted * lightAlongRay(u_ShadowData.xy, light.sections, MASK_TERRAIN | MASK_PLANTS, light.position - toLight, direction, rayLength);
}
