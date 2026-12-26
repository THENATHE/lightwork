// Shadows of a lamp that isn't a point. Several rays go to different parts of it, and what gets through is averaged. The rays
// can be those of neighbouring pixels, see shared_rays.glsl.
#include <vibrancy:ray_disc.glsl>
#include <vibrancy:shared_rays.glsl>

const int SHADOW_UNKNOWN = 0;
const int SHADOW_NONE = 1;
const int SHADOW_FULL = 2;

// nothing but the lamp itself is closer to the light than this, in blocks
const float CLOSEST_OCCLUDER = 0.3;
const float NARROWEST_PROBE = 0.01;
// from the middle of a texel of the shadow map to its corner, and a bit, one block away from the light
const float TEXEL_REACH = 1.6 / SHADOW_FACE_SIZE;

// The way from the light to a point and the normal of the surface there, as a face of the shadow map has them. They are the same for
// every direction that lands on that face.
struct WayOnFace {
    int face;
    vec3 way;
    float waySquared;
    vec3 normal;
    // how far in front of the surface something has to be to count as that
    float least;
};

WayOnFace wayOnFace(int face, vec3 lightToFrag, vec3 normal) {
    vec3 way = directionToFaceSpace(lightToFrag, face);
    return WayOnFace(face, way, dot(way, way), directionToFaceSpace(normal, face), 0.01 + 0.002 * length(way));
}

// Looks up what the shadow map has in a direction, which is given as its face has it. Returns whether that is in front of the surface
// at the end of the way. part is how far on the way there it is, from 0 at the light to 1, and side the least distance from that way
// it can have in blocks, as it can be anywhere in the texel.
bool isInFront(sampler2D map, ivec2 origin, WayOnFace on, vec3 faceSpace, float radius, out float part, out float side) {
    ivec2 texel = ivec2(clamp((faceSpace.xy / faceSpace.z * 0.5 + 0.5) * SHADOW_FACE_SIZE, 0.0, SHADOW_FACE_SIZE - 1.0));
    float depth = texelFetch(map, origin + texel + ivec2(on.face * int(SHADOW_FACE_SIZE), 0), 0).r;
    vec3 point = vec3((vec2(texel) + 0.5) / SHADOW_FACE_SIZE * 2.0 - 1.0, 1.0) * shadowDepthToDistance(depth, radius);

    part = dot(point, on.way) / on.waySquared;
    side = max(distance(point, on.way * part) - point.z * TEXEL_REACH, 0.0);
    return depth > 0.0 && dot(point - on.way, on.normal) > on.least;
}

// Whether the shadow map leaves no doubt that all of the lamp can be seen from a point, or nothing of it. Something can be in front of
// a part of the lamp when it is within its size of the way to the middle, and less than that the closer it is to the point.
int shadowFromMap(vec3 lightToFrag, vec3 normal, float radius, float size, LightMaps maps) {
    float distanceToLight = length(lightToFrag);
    vec3 axis = lightToFrag / distanceToLight;
    vec3 tangent;
    vec3 bitangent;
    acrossOf(axis, tangent, bitangent);

    int probes = size > 0.2 ? 64 : size > 0.1 ? 32 : 16;
    float growth = pow(size / CLOSEST_OCCLUDER / NARROWEST_PROBE, 1.0 / float(probes - 1));
    float slope = NARROWEST_PROBE;
    float narrowestGap = 1e9;
    float nearestPart = 1.0;
    bool isTouched = false;
    vec2 around = vec2(1.0, 0.0);

    // Nearly every probe lands on the face of the map that the point itself is on, so what that face needs is worked out once, and
    // the probes are aimed in its space. One that lands on another face gets its own.
    WayOnFace own = wayOnFace(directionToFace(axis), lightToFrag, normal);
    vec3 axisOnFace = directionToFaceSpace(axis, own.face);
    vec3 tangentOnFace = directionToFaceSpace(tangent, own.face);
    vec3 bitangentOnFace = directionToFaceSpace(bitangent, own.face);
    ivec2 solid = shadowMapOrigin(maps.solid);
    ivec2 tint = shadowMapOrigin(maps.tint);

    for (int i = 0; i <= probes; i++) {
        // the first goes to the point itself
        float offset = i == 0 ? 0.0 : slope;
        vec3 faceSpace = axisOnFace + (tangentOnFace * around.x + bitangentOnFace * around.y) * offset;
        WayOnFace on = own;
        float part;
        float side;

        if (faceSpace.z <= max(abs(faceSpace.x), abs(faceSpace.y))) {
            vec3 direction = axis + (tangent * around.x + bitangent * around.y) * offset;
            on = wayOnFace(directionToFace(direction), lightToFrag, normal);
            faceSpace = directionToFaceSpace(direction, on.face);
        }

        if ((maps.flags & FLAG_TRANSLUCENT) != 0 && isInFront(u_TranslucentDepthTex, tint, on, faceSpace, radius, part, side)
                && side <= size * (1.0 - part) + offset * part * distanceToLight * 0.5) {
            return SHADOW_UNKNOWN;
        }

        if (isInFront(u_ShadowTex, solid, on, faceSpace, radius, part, side)) {
            // what is between two probes counts for the closer one
            if (side <= size * (1.0 - part) * 1.1 + offset * part * distanceToLight * 0.5) {
                isTouched = true;
                nearestPart = min(nearestPart, part);
            }
        } else {
            narrowestGap = min(narrowestGap, offset);
        }

        if (isTouched) {
            // The gap only gets narrower with more probes, and this only wider, so there is no way back from here.
            float widest = size * (1.0 - nearestPart) / max(nearestPart * distanceToLight, CLOSEST_OCCLUDER);

            if (narrowestGap <= widest * 1.2 + NARROWEST_PROBE + TEXEL_REACH) {
                return SHADOW_UNKNOWN;
            }
        }

        if (i > 0) {
            slope *= growth;
        }

        around = GOLDEN_TURN * around;
    }

    return isTouched ? SHADOW_FULL : SHADOW_NONE;
}

vec3 softShadow(TracedLight light, vec3 lightToFrag, vec3 normal, float radius, LightMaps maps) {
    vec3 toLight = -lightToFrag - normal * RAY_OFFSET;
    float distanceToLight = length(toLight);
    // rays end before the lamp, whose own model would be in their way
    float gap = max(SHADOW_NEAR, light.size);

    if (distanceToLight <= gap) {
        return vec3(1.0);
    }

    int known = (maps.flags & FLAG_ONLY_EDGES) != 0 ? shadowFromMap(lightToFrag, normal, radius, light.size, maps) : SHADOW_UNKNOWN;
    bool hasMobs = (maps.flags & FLAG_MOBS) != 0;

    if (known == SHADOW_FULL) {
        return vec3(0.0);
    }
    if (known == SHADOW_NONE && !hasMobs) {
        return vec3(1.0);
    }

    vec3 axis = toLight / distanceToLight;
    vec3 tangent;
    vec3 bitangent;
    acrossOf(axis, tangent, bitangent);
    vec3 origin = light.position - toLight;
    float rotation = rotationOf(light.position + lightToFrag);
    vec3 sum = vec3(0.0);
    float count = 0.0;
    bool isShared = (maps.flags & FLAG_SHARED) != 0;
    uint first = isShared ? uint(numberInSquare()) : 0u;
    uint step = isShared ? 4u : 1u;

    for (uint i = first; i < light.rays * step; i += step) {
        float angle = rotation + float(i) * GOLDEN_ANGLE;
        float offset = light.size * sqrt((float(i) + 0.5) / float(light.rays * step));
        vec2 onLamp = vec2(cos(angle), sin(angle)) * offset;
        vec3 way = toLight + tangent * onLamp.x + bitangent * onLamp.y;

        // a part of the lamp that is behind the surface
        if (dot(way, normal) <= 0.0) {
            continue;
        }

        float rayLength = length(way);
        vec3 direction = way / rayLength;
        rayLength -= gap;
        count += 1.0;

        vec3 transmitted = known == SHADOW_NONE ? vec3(1.0)
            : lightAlongRay(u_ShadowData.xy, light.sections, MASK_TERRAIN | MASK_PLANTS, origin, direction, rayLength);

        if (hasMobs && transmitted != vec3(0.0)) {
            transmitted *= lightPastMobs(light.mobScene, light.mobTable, light.mobMask, origin, direction, rayLength);
        }

        sum += transmitted;
    }

    return count > 0.0 ? sum / count : vec3(0.0);
}
