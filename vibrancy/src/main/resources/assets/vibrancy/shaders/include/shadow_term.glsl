// How much of a block light reaches a point, as a colour. Terrain shadows come from a LightShadowProvider, each supplies
// vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps)
// and picks it with the define from LightShadowProvider.shaderDefine. Entity shadows are the same for all of them.
#include <vibrancy:shadow_map.glsl>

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
    return LightMaps(flags & 63, places & 255, flags >> 6, places >> 8);
}

struct ShadowMapSample {
    vec2 texel;
    ivec2 minTexel;
    ivec2 maxTexel;
    ivec2 origin; // of the light's maps in the texture, which has those of others beside them
    float self;
};

ShadowMapSample locateInShadowMap(vec3 lightToFrag, ivec2 origin) {
    int face = directionToFace(lightToFrag);
    vec3 faceSpace = directionToFaceSpace(lightToFrag, face);
    ivec2 minTexel = ivec2(face * int(SHADOW_FACE_SIZE), 0);

    return ShadowMapSample(
        (faceSpace.xy / faceSpace.z * 0.5 + 0.5) * SHADOW_FACE_SIZE + vec2(minTexel),
        minTexel,
        minTexel + int(SHADOW_FACE_SIZE) - 1,
        origin,
        faceSpace.z
    );
}

ShadowMapSample locateInEntityMaps(vec3 lightToFrag, LightMaps maps) {
    return locateInShadowMap(lightToFrag, ivec2(0, maps.entityRow * int(SHADOW_FACE_SIZE)));
}

bool isBehind(sampler2D map, ShadowMapSample location, float radius) {
    float occluder = shadowDepthToDistance(fetchLinear(map, location.texel, location.minTexel, location.maxTexel, location.origin).r, radius);
    return location.self > occluder * 1.0005 + 1e-3;
}

#ifdef SHADOW_MAPS
#include <vibrancy:shadow_map_term.glsl>
#endif
#ifdef SHADOW_PAGES
#include <vibrancy:shadow_map_pages.glsl>
#endif
#ifdef RAY_QUERY
#include <vibrancy:ray_query_term.glsl>
#endif

// brightness is what the light adds to the screen where nothing is in its way.
vec3 blockLightShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
    if ((maps.flags & FLAG_ENTITIES) != 0 && isBehind(u_EntityShadowTex, locateInEntityMaps(lightToFrag, maps), radius)) {
        return vec3(0.0);
    }

    vec3 light = terrainShadow(lightToFrag, normal, radius, brightness, maps);

    if ((maps.flags & FLAG_ENTITY_TINT) != 0) {
        ShadowMapSample location = locateInEntityMaps(lightToFrag, maps);

        if (isBehind(u_EntityTintDepthTex, location, radius)) {
            vec4 tint = fetchLinear(u_EntityTintTex, location.texel, location.minTexel, location.maxTexel, location.origin);
            light *= mix(tint.rgb, vec3(1.0), tint.a);
        }
    }

    return light;
}
