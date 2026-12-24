// Block light shadow maps are six 90 degree views side by side: +X, -X, +Y, -Y, +Z, -Z.
// Depth is reversed like the game's own, 0 at the light's radius and 1 at the light. In between it is even, so that 16 bits
// are enough to tell a quarter of a millimetre apart everywhere: it is how far along the axis of its view something is.
const float SHADOW_FACE_SIZE = 144.0;
const float SHADOW_NEAR = 0.05;

// Where the views of a light begin in the texture they share with those of other lights. The lowest three bits of a place are
// the number of that texture, see ShadowMapSlots.
ivec2 shadowMapOrigin(int place) {
    return ivec2((place >> 3 & 15) * 6, place >> 7) * int(SHADOW_FACE_SIZE);
}

int directionToFace(vec3 dir) {
    vec3 absDir = abs(dir);

    if (absDir.x >= absDir.y && absDir.x >= absDir.z) {
        return dir.x > 0.0 ? 0 : 1;
    } else if (absDir.y >= absDir.z) {
        return dir.y > 0.0 ? 2 : 3;
    } else {
        return dir.z > 0.0 ? 4 : 5;
    }
}

// Returns right, up and distance along the face's axis. Not mirrored, so front faces stay front faces.
vec3 directionToFaceSpace(vec3 dir, int face) {
    if (face == 0) return vec3(dir.z, dir.y, dir.x);
    if (face == 1) return vec3(-dir.z, dir.y, -dir.x);
    if (face == 2) return vec3(-dir.x, -dir.z, dir.y);
    if (face == 3) return vec3(-dir.x, dir.z, -dir.y);
    if (face == 4) return vec3(-dir.x, dir.y, dir.z);
    return vec3(dir.x, dir.y, -dir.z);
}

vec4 faceSpaceToClip(vec3 faceSpace, float radius) {
    float depth = SHADOW_NEAR * (radius - faceSpace.z) / (radius - SHADOW_NEAR);
    return vec4(faceSpace.xy, depth, faceSpace.z);
}

float shadowDepthToDistance(float depth, float radius) {
    return radius * (1.0 - depth);
}

// The depth of a flat surface isn't even across the map, so between texels it can only be guessed as this, which is. 0 where the
// map is empty, and more the closer something is to the light.
vec4 shadowNearness(vec4 depths) {
    return depths / (1.0 - depths);
}

float shadowNearnessToDistance(float nearness, float radius) {
    return radius / (nearness + 1.0);
}

// Bilinear filtering done by hand, linear sampling of depth is optional in Vulkan. The other positions are relative to
// origin, which is only added to whole texels. In a large texture the weights would lose digits otherwise.
vec4 fetchLinear(sampler2D map, vec2 texel, ivec2 minTexel, ivec2 maxTexel, ivec2 origin) {
    vec2 corner = texel - 0.5;
    ivec2 base = ivec2(floor(corner));
    vec2 weight = corner - vec2(base);
    ivec2 a = origin + clamp(base, minTexel, maxTexel);
    ivec2 b = origin + clamp(base + 1, minTexel, maxTexel);

    return mix(
        mix(texelFetch(map, a, 0), texelFetch(map, ivec2(b.x, a.y), 0), weight.x),
        mix(texelFetch(map, ivec2(a.x, b.y), 0), texelFetch(map, b, 0), weight.x),
        weight.y
    );
}

vec4 fetchLinear(sampler2D map, vec2 texel, ivec2 minTexel, ivec2 maxTexel) {
    return fetchLinear(map, texel, minTexel, maxTexel, ivec2(0));
}
