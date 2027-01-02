#ifndef LIGHTING_TRACED_REFLECTIONS_GLSL
#define LIGHTING_TRACED_REFLECTIONS_GLSL

// What a ray from something that mirrors meets, see "Reflections" in docs/RT-DESIGN.md. lightwork:reflections/world.glsl has
// this in the terrain's shader when that is compiled with LIGHTWORK_REFLECTIONS_TRACED. The terrain's own block textures and lightmap
// have to be there as LIGHTWORK_HOST_BLOCK_ATLAS and LIGHTWORK_HOST_LIGHTMAP.
#ifndef LIGHTWORK_TRACED_SUN
#define u_TransmissionTex LIGHTWORK_HOST_BLOCK_ATLAS
#define LIGHTING_ATLAS_IS_THERE
#endif
#include <lightwork:traced_terrain.glsl>

// Written by ReflectedScene. All zero in a frame that has nothing to trace against.
layout(buffer_reference, std430, buffer_reference_align = 16) readonly buffer TracedReflections {
    uvec2 scene;
    uvec2 sections;
    vec3 cameraInScene;
    float reach;
    vec3 boxMin; // relative to the camera, what is outside isn't in the scene
    float unused;
    vec3 boxMax;
};

// Written by SectionLooks. Each record is five numbers: the texture coordinates at the start of the block's side, and at the ends
// of the two axes that come after the side's own, then where the quad is on the side, then its colour and the light it gives off.
// The way each quad faces comes after the last record, a byte for each.
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer Looks {
    uint records;
    uint opaqueQuads;
    uint cells[4096]; // the number of the block's first record, and a bit for each side in the lower twelve
    uint at[];
};

// The light in and around a section, a byte for each block
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer SectionLight { uint at[]; };

// same as in SectionLooks
const uint LOOK_SIDES = 12u;
const uint LOOK_INSIDE = 6u;
const uint LOOK_NO_SIDE = 15u;
const uint LOOK_VALUES = 5u;
const float LOOK_OUTSIDE_DEPTH = 1.0 / 64.0;
const int LIGHT_SIZE = 18;
const uint LIGHT_SOLID = 255u;

// blocks over which reflections from the screen take over towards the end of a ray
const float REFLECTION_FADE = 8.0;

struct ReflectedSurface {
    vec3 albedo;
    vec3 normal;
    vec2 lightCoord;
    float open; // less in corners
    bool isThin;
};

vec3 lookNormal(uint side) {
    vec3 normal = vec3(0.0);
    normal[side < 2u ? 1 : side < 4u ? 2 : 0] = (side & 1u) == 1u ? 1.0 : -1.0;
    return normal;
}

// Smooth between blocks as the game's light is, which leaves out blocks that are solid and is darker next to them.
vec2 reflectedLight(uvec2 address, vec3 place, out float open) {
    open = 1.0;
    if (address == uvec2(0u)) {
        return vec2(0.0, 240.0);
    }
    // the first block of the table is the one before the section
    vec3 fromCorner = clamp(place + 0.5, vec3(0.0), vec3(float(LIGHT_SIZE) - 1.001));
    ivec3 corner = ivec3(fromCorner);
    vec3 across = fromCorner - vec3(corner);
    vec2 sum = vec2(0.0);
    float weights = 0.0;
    for (int i = 0; i < 8; i++) {
        ivec3 offset = ivec3(i & 1, i >> 1 & 1, i >> 2);
        vec3 share = mix(1.0 - across, across, vec3(offset));
        float weight = share.x * share.y * share.z;
        if (weight <= 0.0) {
            continue;
        }
        ivec3 block = corner + offset;
        int index = (block.y * LIGHT_SIZE + block.z) * LIGHT_SIZE + block.x;
        uint light = SectionLight(address).at[index >> 2] >> (uint(index & 3) * 8u) & 255u;
        if (light != LIGHT_SOLID) {
            sum += vec2(light & 15u, light >> 4) * weight;
            weights += weight;
        }
    }
    open = 0.2 + 0.8 * weights;
    return weights > 0.0 ? sum / weights * 16.0 : vec2(0.0);
}

// One texel, of the mip level a pixel of the reflection covers.
vec4 reflectedTexel(vec2 uv, float texelsPerPixel) {
    int level = clamp(int(log2(max(texelsPerPixel, 1.0)) + 0.5), 0, textureQueryLevels(LIGHTWORK_HOST_BLOCK_ATLAS) - 1);
    ivec2 size = textureSize(LIGHTWORK_HOST_BLOCK_ATLAS, level);
    return texelFetch(LIGHTWORK_HOST_BLOCK_ATLAS, clamp(ivec2(uv * vec2(size)), ivec2(0), size - 1), level);
}

// How a block of opaque quads looks where a ray met it.
vec3 lookOfBlock(Looks looks, vec3 place, uint direction, float blocksPerPixel, out uint light) {
    light = 0u;
    vec3 normal = lookNormal(direction);
    vec3 inside = clamp(place - normal * 0.01, vec3(0.0), vec3(15.999));
    ivec3 block = ivec3(inside);
    uint cell = looks.cells[block.y << 8 | block.z << 4 | block.x];
    int axis = direction < 2u ? 1 : direction < 4u ? 2 : 0;
    float inBlock = place[axis] - float(block[axis]);
    float depth = (direction & 1u) == 1u ? 1.0 - inBlock : inBlock;
    uint side = depth < LOOK_OUTSIDE_DEPTH ? direction : direction + LOOK_INSIDE;
    if ((cell & 1u << side) == 0u) {
        // a part of a block that isn't on record, such as the rail of a fence, looks like another part of it
        if ((cell & 0xFFFu) == 0u) {
            return vec3(0.5);
        }
        side = uint(findLSB(cell & 0xFFFu));
        axis = side % LOOK_INSIDE < 2u ? 1 : side % LOOK_INSIDE < 4u ? 2 : 0;
    }
    uint start = ((cell >> LOOK_SIDES) + uint(bitCount(cell & (1u << side) - 1u & 0xFFFu))) * LOOK_VALUES;
    vec2 uv = unpackUnorm2x16(looks.at[start]);
    vec2 alongU = unpackUnorm2x16(looks.at[start + 1u]) - uv;
    vec2 alongV = unpackUnorm2x16(looks.at[start + 2u]) - uv;
    vec4 rectangle = unpackUnorm4x8(looks.at[start + 3u]);
    uint tintAndLight = looks.at[start + 4u];
    light = tintAndLight >> 24;

    vec3 fraction = place - vec3(block);
    vec2 onSide = vec2(fraction[(axis + 1) % 3], fraction[(axis + 2) % 3]);
    vec2 size = max(rectangle.zw - rectangle.xy, vec2(1.0e-3));
    vec2 part = clamp((onSide - rectangle.xy) / size, vec2(0.001), vec2(0.999));
    float texelsPerBlock = length(alongU * vec2(textureSize(LIGHTWORK_HOST_BLOCK_ATLAS, 0))) / size.x;
    return reflectedTexel(uv + alongU * part.x + alongV * part.y, texelsPerBlock * blocksPerPixel).rgb * unpackUnorm4x8(tintAndLight).rgb;
}

float sunOnReflected(vec3 cameraRelative, vec3 normal) {
#ifdef LIGHTWORK_SUN_RAYS_ONLY
    return lightwork_single_ray_shadow(cameraRelative, normal);
#else
    return lightwork_sun_shadow(cameraRelative, normal);
#endif
}

vec3 lightOnReflected(ReflectedSurface surface, vec3 cameraRelative) {
    float facing = surface.isThin ? 1.0 : lightwork_light_facing(surface.normal);
    float lit = surface.lightCoord.y > 0.0 && facing > 0.0 ? sunOnReflected(cameraRelative, surface.normal) : 1.0;
    vec3 light = lightwork_world_light(LIGHTWORK_HOST_LIGHTMAP, surface.lightCoord, lit, facing).rgb;
    vec3 color = surface.albedo * light * surface.open;
    return lightwork_add_sun_in_first_draw(color, surface.albedo, surface.normal, surface.lightCoord.y, lit, facing, LIGHTWORK_SUN_ON_LAND, 1.0);
}

bool hasReflectionRays() {
    return LightworkTracedReflections.xy != uvec2(0u) && TracedReflections(LightworkTracedReflections.xy).reach > 0.0;
}

float reflectionRayLength(TracedReflections traced, vec3 start, vec3 direction) {
    if (any(lessThan(start, traced.boxMin)) || any(greaterThan(start, traced.boxMax))) {
        return 0.0;
    }
    direction = mix(direction, vec3(1e-9), lessThan(abs(direction), vec3(1e-9)));
    vec3 toSides = (mix(traced.boxMin, traced.boxMax, greaterThan(direction, vec3(0.0))) - start) / direction;
    return min(traced.reach, min(toSides.x, min(toSides.y, toSides.z)));
}

// The colour of what a ray meets, and in a how much of it to take. travelled is how far it got: there is nothing of the terrain on
// the way up to that. start is relative to the camera.
vec4 reflectionFromRay(vec3 start, vec3 direction, out float travelled) {
    TracedReflections traced = TracedReflections(LightworkTracedReflections.xy);
    float rayLength = reflectionRayLength(traced, start, direction);
    travelled = max(rayLength, 0.0);
    if (rayLength <= RAY_OFFSET) {
        return vec4(0.0);
    }

    TracedSections sections = TracedSections(traced.sections);
    vec4 layer = vec4(0.0); // the nearest glass or water on the way
    float layerDistance = rayLength;
    vec3 layerPlace = vec3(0.0);
    uvec2 layerLight = uvec2(0u);

    rayQueryEXT query;
    rayQueryInitializeEXT(query, accelerationStructureEXT(traced.scene), gl_RayFlagsNoneEXT, MASK_TERRAIN | MASK_PLANTS,
        traced.cameraInScene + start, 0.0, direction, rayLength);
    while (rayQueryProceedEXT(query)) {
        TracedSection section = sections.at[rayQueryGetIntersectionInstanceCustomIndexEXT(query, false)];
        uint primitive = uint(rayQueryGetIntersectionPrimitiveIndexEXT(query, false));
        TracedQuad quad = TracedQuads(section.quads).at[primitive >> 1];
        vec4 texel = sampleTracedQuad(quad, primitive, rayQueryGetIntersectionBarycentricsEXT(query, false));
        if (quad.tintAndKind >> 24 == KIND_CUTOUT) {
            if (texel.a >= CUTOUT_ALPHA) {
                rayQueryConfirmIntersectionEXT(query);
            }
        } else {
            float at = rayQueryGetIntersectionTEXT(query, false);
            if (texel.a >= TRANSLUCENT_ALPHA && at < layerDistance) {
                layer = texel;
                layerDistance = at;
                layerPlace = traced.cameraInScene + start + direction * at - rayQueryGetIntersectionObjectToWorldEXT(query, false)[3] + 8.0;
                layerLight = section.light;
            }
        }
    }

    bool hasMet = rayQueryGetIntersectionTypeEXT(query, true) != gl_RayQueryCommittedIntersectionNoneEXT;
    float met = hasMet ? rayQueryGetIntersectionTEXT(query, true) : rayLength;
    vec4 seen = vec4(0.0);
    if (hasMet) {
        travelled = met;
        TracedSection section = sections.at[rayQueryGetIntersectionInstanceCustomIndexEXT(query, true)];
        uint primitive = uint(rayQueryGetIntersectionPrimitiveIndexEXT(query, true));
        uint quadIndex = primitive >> 1;
        bool isOpaque = rayQueryGetIntersectionGeometryIndexEXT(query, true) == 0;
        vec3 place = traced.cameraInScene + start + direction * met - rayQueryGetIntersectionObjectToWorldEXT(query, true)[3] + 8.0;

        Looks looks = Looks(section.looks);
        bool hasLooks = section.looks != uvec2(0u);
        uint side = LOOK_NO_SIDE;
        if (hasLooks) {
            uint index = quadIndex + (isOpaque ? 0u : looks.opaqueQuads);
            side = looks.at[looks.records * LOOK_VALUES + (index >> 2)] >> ((index & 3u) * 8u) & 255u;
        }

        ReflectedSurface surface;
        surface.isThin = side == LOOK_NO_SIDE;
        surface.normal = surface.isThin ? vec3(0.0, 1.0, 0.0) : lookNormal(side);
        // leaves and the like are seen from both sides
        if (!surface.isThin && dot(surface.normal, direction) > 0.0) {
            surface.normal = -surface.normal;
        }

        float pixelAngle = 2.0 / (LightworkScreen.y * length(vec3(LightworkViewProjection[0][1], LightworkViewProjection[1][1], LightworkViewProjection[2][1])));
        float slant = surface.isThin ? 1.0 : max(abs(dot(surface.normal, direction)), 0.2);
        float blocksPerPixel = (length(start) + met) * pixelAngle / slant;
        uint ownLight = 0u;
        if (!isOpaque) {
            TracedQuad quad = TracedQuads(section.quads).at[quadIndex];
            bool isSecond = (primitive & 1u) != 0u;
            vec2 a = unpackUnorm2x16(quad.uv[0]);
            vec2 b = unpackUnorm2x16(quad.uv[isSecond ? 2 : 1]);
            vec2 c = unpackUnorm2x16(quad.uv[isSecond ? 3 : 2]);
            vec2 barycentrics = rayQueryGetIntersectionBarycentricsEXT(query, true);
            // mips of what has holes in it would be darker there
            surface.albedo = reflectedTexel(a + (b - a) * barycentrics.x + (c - a) * barycentrics.y, 1.0).rgb * unpackUnorm4x8(quad.tintAndKind).rgb;
        } else if (hasLooks && side < LOOK_SIDES) {
            surface.albedo = lookOfBlock(looks, place, side, blocksPerPixel, ownLight);
        } else {
            surface.albedo = vec3(0.5);
        }

        surface.lightCoord = reflectedLight(section.light, surface.isThin ? place : place + surface.normal * 0.5, surface.open);
        surface.lightCoord.x = max(surface.lightCoord.x, float(ownLight) * 16.0);
        if (surface.isThin || ownLight > 0u) {
            surface.open = 1.0;
        }
        seen = vec4(lightOnReflected(surface, start + direction * met), 1.0);
    }

    if (layer.a > 0.0 && layerDistance < met) {
        float open;
        vec2 lightCoord = reflectedLight(layerLight, layerPlace - direction * 0.05, open);
        layer.rgb *= lightwork_sample_lightmap(LIGHTWORK_HOST_LIGHTMAP, lightCoord).rgb;
        seen = vec4(mix(seen.rgb * seen.a, layer.rgb, layer.a), seen.a + (1.0 - seen.a) * layer.a);
        seen.rgb /= max(seen.a, 1.0e-4);
    }
    // what is near the end of the longest rays would come and go with the camera
    seen.a *= 1.0 - smoothstep(traced.reach - REFLECTION_FADE, traced.reach, met);
    return seen;
}

#endif
