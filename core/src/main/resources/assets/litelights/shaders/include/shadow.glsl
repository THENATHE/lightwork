#ifndef LITELIGHTS_SHADOW_GLSL
#define LITELIGHTS_SHADOW_GLSL

#include <litelights:frame.glsl>
#include <litelights:pixel_lock.glsl>

// The shadows of the sun and moon. Everything that asks whether a point is in the sun calls
// lite_shadow_visibility (or lite_sun_shadow for what stands still), and which method answers is
// decided in here and nowhere else (docs/ARCHITECTURE.md, "The sun and moon"). Rays need a pipeline
// of their own (TracedSunVariants), which is what LITE_TRACED_SUN is for.
//
// The kept sun shadow map, the map being faded out after a swap, and the per-frame mob map near the
// player. All three are depth-only and hold standard (not reversed) depth. In Realtime and Ray Traced
// the first two are for two places of the sun with the real one in between, and stay so while it
// moves from one to the other.
uniform sampler2D LiteSunShadow;
uniform sampler2D LiteSunShadowPrev;
uniform sampler2D LiteMobShadow;

// Flat-shaded face normal from the position's screen derivatives, turned toward the camera. Terrain
// and block-model vertices carry no normal LiteLights can use, and their faces are flat, so this is
// exact. Here because this file is fragment-only, like the derivatives.
vec3 lite_face_normal(vec3 position) {
    vec3 normal = normalize(cross(dFdx(position), dFdy(position)));
    return dot(normal, position) > 0.0 ? -normal : normal;
}

// The same for terrain, which the wind may have moved: the normal of the face standing still. Swaying
// tilts a face by a degree or two, which is enough to turn one that the light grazes to and from the
// light. Which side is seen goes by where the face is now.
vec3 lite_still_normal(vec3 stillPosition, vec3 position) {
    vec3 normal = normalize(cross(dFdx(stillPosition), dFdy(stillPosition)));
    return dot(cross(dFdx(position), dFdy(position)), position) > 0.0 ? -normal : normal;
}

float lite_shadow_depth_from_ndc(float ndcZ) {
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    return ndcZ;
#else
    return ndcZ * 0.5 + 0.5;
#endif
}

// 1 = lit, 0 = in shadow. Four depth comparisons blended bilinearly: a soft one-texel edge for the
// price of four fetches. Outside the map everything counts as lit, fading in over edgeFade (in
// texture space) so the map's border never shows as a line.
//
// A point deeper along the light than the map reaches (the land far below when flying high: the
// creature map only reaches 192 blocks either side of the camera) is held at the far plane, so it
// is shadowed by what the map holds in front of it and lit where the map is empty. Unclamped it lay
// behind the cleared depth and the whole map's square read as shadow on the land.
float lite_shadow_lookup(sampler2D map, mat4 toShadowClip, vec3 cameraRelative, float mapSize, float edgeFade) {
    vec3 ndc = (toShadowClip * vec4(cameraRelative, 1.0)).xyz;
    vec2 uv = ndc.xy * 0.5 + 0.5;
    vec2 edgeDistance = min(uv, 1.0 - uv);
    float coverage = smoothstep(0.0, edgeFade, min(edgeDistance.x, edgeDistance.y));
    if (coverage <= 0.0) {
        return 1.0;
    }
    float depth = min(lite_shadow_depth_from_ndc(ndc.z), 1.0);

    vec2 texel = uv * mapSize - 0.5;
    ivec2 base = ivec2(floor(texel));
    vec2 blend = texel - vec2(base);
    ivec2 lastTexel = ivec2(mapSize) - 1;
    float lit00 = step(depth, texelFetch(map, clamp(base, ivec2(0), lastTexel), 0).r);
    float lit10 = step(depth, texelFetch(map, clamp(base + ivec2(1, 0), ivec2(0), lastTexel), 0).r);
    float lit01 = step(depth, texelFetch(map, clamp(base + ivec2(0, 1), ivec2(0), lastTexel), 0).r);
    float lit11 = step(depth, texelFetch(map, clamp(base + ivec2(1, 1), ivec2(0), lastTexel), 0).r);
    float lit = mix(mix(lit00, lit10, blend.x), mix(lit01, lit11, blend.x), blend.y);
    return mix(1.0, lit, coverage);
}

// Moves the lookup point off the surface so a surface never shadows itself: along the normal by the
// Shadow offset setting (0.5 to 2 texels, 1.5 by default, LiteShadowFade.w), and a little toward the
// light. Scaled by the map's texel size, so the bias stays right at every detail tier.
vec3 lite_shadow_offset(vec3 cameraRelative, vec3 normal, float blocksPerTexel) {
    vec3 light = LiteShadowLightDirection.xyz;
    float facing = dot(normal, light);
    // Faces turned away from the light are in shadow anyway; nudging them toward the light keeps
    // their edges from flickering where they meet lit faces.
    vec3 towardLight = light * blocksPerTexel * (facing < 0.0 ? 1.5 : 0.5);
    return cameraRelative + normal * blocksPerTexel * LiteShadowFade.w + towardLight;
}

// How far Soften shadow edges blurs an edge to each side, in blocks: a texel of a texture with 16 to the block.
const float LITE_SOFT_EDGE = 1.0 / 16.0;
// How much further Softer with distance blurs it for every block between a surface and what shades it. The sun's own
// half a degree would be a quarter of this.
const float LITE_SOFT_SPREAD = 0.02;
// A surface that the light only grazes is as steep on the map as one that is turned to it this little.
const float LITE_SOFT_STEEPEST = 0.2;

// The four texels of a map around the place where they meet, in the order of textureGather: left and right of it on the
// far side, then right and left on the near one. The game's own shaders are written for a version without that.
vec4 lite_four_texels(sampler2D map, vec2 meeting, float mapSize) {
#if __VERSION__ >= 400
    return textureGather(map, meeting / mapSize);
#else
    ivec2 last = ivec2(mapSize) - 1;
    ivec2 far = ivec2(meeting);
    return vec4(texelFetch(map, clamp(far + ivec2(-1, 0), ivec2(0), last), 0).r, texelFetch(map, clamp(far, ivec2(0), last), 0).r,
        texelFetch(map, clamp(far + ivec2(0, -1), ivec2(0), last), 0).r, texelFetch(map, clamp(far + ivec2(-1, -1), ivec2(0), last), 0).r);
#endif
}

// How much deeper a surface with this normal is on a map one texel further across it and one further along, and how much
// one block further from the light.
vec2 lite_depth_per_texel(mat4 toShadowClip, vec3 normal, float blocksPerTexel, out float depthPerBlock) {
    // the rows are the directions across the map and away from the light
    mat3 toMap = transpose(mat3(toShadowClip));
    depthPerBlock = length(toMap[2]) * (lite_shadow_depth_from_ndc(1.0) - lite_shadow_depth_from_ndc(0.0));
    vec3 facing = vec3(dot(normalize(toMap[0]), normal), dot(normalize(toMap[1]), normal), dot(normalize(toMap[2]), normal));
    float away = facing.z < 0.0 ? min(facing.z, -LITE_SOFT_STEEPEST) : max(facing.z, LITE_SOFT_STEEPEST);
    return -facing.xy / away * (blocksPerTexel * depthPerBlock);
}

// What lite_shadow_lookup blends, at a place that is given in texels of the map and counted from the centre of the first:
// four comparisons with one depth, blended bilinearly.
float lite_shadow_tap(sampler2D map, vec2 texel, float depth, float mapSize) {
    vec2 base = floor(texel);
    vec2 blend = texel - base;
    vec4 lit = step(depth, lite_four_texels(map, base + 1.0, mapSize));
    return mix(mix(lit.w, lit.z, blend.x), mix(lit.x, lit.y, blend.x), blend.y);
}

// lite_shadow_lookup with a blurred edge, for Soften shadow edges: the mean of four such lookups, which are apart by as much
// as it takes to blur the edge by a texel of a texture with 16 to the block. Sixteen texels in four fetches, where a fetch
// can bring four.
//
// Nothing is read at another place of the world, so nothing blurs across an edge of the surface, and each lookup is
// compared with the surface's own plane where it is, not with the depth of the one point.
//
// Everything that draws the world has this in it, used or not, and how many pixels the graphics card shades at one time
// goes by the most values that any part of a shader holds at once. A lookup that weighed all sixteen texels side by side
// held 20 to 30 more than the rest of these shaders ever do, and a forest took up to a quarter longer to draw, with hard
// edges too. So this one goes lookup by lookup and keeps a sum, and holds no more than lite_shadow_lookup does.
float lite_softened_shadow_lookup(sampler2D map, mat4 toShadowClip, vec3 cameraRelative, vec3 normal, float mapSize, float blocksPerTexel,
        float edgeFade) {
    vec3 ndc = (toShadowClip * vec4(cameraRelative, 1.0)).xyz;
    vec2 uv = ndc.xy * 0.5 + 0.5;
    vec2 edgeDistance = min(uv, 1.0 - uv);
    float coverage = smoothstep(0.0, edgeFade, min(edgeDistance.x, edgeDistance.y));
    if (coverage <= 0.0) {
        return 1.0;
    }
    // no deeper than the map goes, here and below, as in lite_shadow_lookup: an empty texel has nothing in front of anything
    float depth = min(lite_shadow_depth_from_ndc(ndc.z), 1.0);
    float depthPerBlock;
    vec2 slope = lite_depth_per_texel(toShadowClip, normal, blocksPerTexel, depthPerBlock);

    // How far the blur goes to each side, in texels of the map. One lookup alone goes one texel.
    float radius = min(1.0 + LITE_SOFT_EDGE / blocksPerTexel, 2.0);
    // two lookups this far from the middle spread as wide as one that weighs its texels over that radius
    float aside = sqrt((radius * radius - 1.0) / 6.0);
    vec2 texel = uv * mapSize - 0.5;
    float lit = 0.0;

    for (int i = 0; i < 4; i++) {
        vec2 moved = (vec2(i % 2, i / 2) * 2.0 - 1.0) * aside;
        lit += lite_shadow_tap(map, texel + moved, min(depth + dot(moved, slope), 1.0), mapSize);
    }
    return mix(1.0, lit * 0.25, coverage);
}

// The same for Softer with distance, with or without Soften shadow edges: the blur grows with the distance to what is in
// front, up to three texels of the map. The sixteen texels around say whether anything is in front and how far: where none
// or all of them are, that is the answer, and only at an edge four or nine lookups follow.
float lite_soft_shadow_lookup(sampler2D map, mat4 toShadowClip, vec3 cameraRelative, vec3 normal, float mapSize, float blocksPerTexel,
        float edgeFade) {
    vec3 ndc = (toShadowClip * vec4(cameraRelative, 1.0)).xyz;
    vec2 uv = ndc.xy * 0.5 + 0.5;
    vec2 edgeDistance = min(uv, 1.0 - uv);
    float coverage = smoothstep(0.0, edgeFade, min(edgeDistance.x, edgeDistance.y));
    if (coverage <= 0.0) {
        return 1.0;
    }
    float depth = min(lite_shadow_depth_from_ndc(ndc.z), 1.0);
    float depthPerBlock;
    vec2 slope = lite_depth_per_texel(toShadowClip, normal, blocksPerTexel, depthPerBlock);
    vec2 texel = uv * mapSize - 0.5;

    // how much closer to the light than the surface the texels in front have something, summed, and how many there are
    float gap = 0.0;
    float inFront = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 moved = vec2(i % 2, i / 2) * 2.0 - 1.0;
        vec2 base = floor(texel + moved);
        float depthThere = min(depth + dot(base + 0.5 - texel, slope), 1.0);
        vec4 gaps = max(depthThere - lite_four_texels(map, base + 1.0, mapSize), 0.0);
        gap += dot(gaps, vec4(1.0));
        inFront += dot(vec4(greaterThan(gaps, vec4(0.0))), vec4(1.0));
    }
    if (inFront <= 0.0) {
        return 1.0;
    }
    if (inFront >= 16.0) {
        return 1.0 - coverage;
    }

    const float MOST = 3.0;
    float radius = lite_blurs(LITE_SOFT_EDGES) ? min(1.0 + LITE_SOFT_EDGE / blocksPerTexel, 2.0) : 1.0;
    radius = min(radius + LITE_SOFT_SPREAD * gap / (inFront * depthPerBlock * blocksPerTexel), MOST);
    // Lookups in a square, two or three to a side, as far apart as spreads them like one that weighs its texels over that
    // radius. Three where two would leave a gap in the middle.
    int side = radius > 2.0 ? 3 : 2;
    float apart = sqrt((radius * radius - 1.0) * (side == 3 ? 0.25 : 2.0 / 3.0));
    float lit = 0.0;

    for (int row = 0; row < 3; row++) {
        if (row >= side) {
            break;
        }
        for (int column = 0; column < 3; column++) {
            if (column >= side) {
                break;
            }
            vec2 moved = (vec2(column, row) - 0.5 * float(side - 1)) * apart;
            lit += lite_shadow_tap(map, texel + moved, min(depth + dot(moved, slope), 1.0), mapSize);
        }
    }
    return mix(1.0, lit / float(side * side), coverage);
}

// One of the maps at a point that lite_shadow_offset has moved off its surface, with the edge the player chose.
float lite_map_shadow(sampler2D map, mat4 toShadowClip, vec3 position, vec3 normal, float mapSize, float blocksPerTexel, bool isSoft) {
    if (!isSoft || !lite_blurs(LITE_SOFT_EDGES | LITE_SOFT_DISTANCE)) {
        return lite_shadow_lookup(map, toShadowClip, position, mapSize, 0.02);
    }
    return lite_blurs(LITE_SOFT_DISTANCE)
        ? lite_soft_shadow_lookup(map, toShadowClip, position, normal, mapSize, blocksPerTexel, 0.02)
        : lite_softened_shadow_lookup(map, toShadowClip, position, normal, mapSize, blocksPerTexel, 0.02);
}

// isSoft is for a point on a surface that is being drawn. Whoever asks about a place somewhere along a ray, or has
// its edges softened another way, gets the plain lookup.
float lite_kept_sun_shadow(vec3 cameraRelative, vec3 normal, bool isSoft) {
    if (!lite_feature(LITE_FEATURE_SUN_MAP)) {
        return 1.0;
    }
    vec3 position = lite_shadow_offset(cameraRelative, normal, LiteShadowMapInfo.y);
    float lit = lite_map_shadow(LiteSunShadow, LiteSunShadowMatrix, position, normal, LiteShadowMapInfo.x, LiteShadowMapInfo.y, isSoft);
    if (lite_feature(LITE_FEATURE_SUN_MAP_FADING)) {
        float previous = lite_map_shadow(LiteSunShadowPrev, LiteSunShadowMatrixPrev, position, normal, LiteShadowMapInfo.x,
            LiteShadowMapInfo.y, isSoft);
        lit = mix(previous, lit, LiteShadowFade.x);
    }
    return lit;
}

// Shadows thin out over the last tenth of the shadow distance instead of stopping at a line;
// past it there is nothing to look up.
float lite_shadow_distance_fade(vec3 cameraRelative) {
    return smoothstep(LiteShadowParams.w * 0.9, LiteShadowParams.w, length(cameraRelative.xz));
}

float lite_sun_shadow(vec3 cameraRelative, vec3 normal, bool isSoft) {
    if (!lite_feature(LITE_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float distanceFade = lite_shadow_distance_fade(cameraRelative);
    if (distanceFade >= 1.0) {
        return 1.0;
    }
    return mix(lite_kept_sun_shadow(cameraRelative, normal, isSoft), 1.0, distanceFade);
}

float lite_mob_shadow(vec3 cameraRelative, vec3 normal, bool isSoft) {
    if (!lite_feature(LITE_FEATURE_MOB_SHADOWS) || !lite_feature(LITE_FEATURE_MOB_MAP)) {
        return 1.0;
    }
    // The map is as wide as twice the distance mobs cast shadows at. The last sixteenth of it fades.
    float reach = LiteShadowMapInfo.z * LiteShadowMapInfo.w * 0.5;
    float pastReach = smoothstep(reach * 0.9375, reach, length(cameraRelative));
    if (pastReach >= 1.0) {
        return 1.0;
    }
    vec3 position = lite_shadow_offset(cameraRelative, normal, LiteShadowMapInfo.w);
    float lit = lite_map_shadow(LiteMobShadow, LiteMobShadowMatrix, position, normal, LiteShadowMapInfo.z, LiteShadowMapInfo.w, isSoft);
    return mix(lit, 1.0, pastReach);
}

// The darker of the terrain's map and the map of mobs.
float lite_mapped_visibility(vec3 pixelLockedPosition, vec3 normal) {
    float sun = lite_sun_shadow(pixelLockedPosition, normal, true);
    // In the terrain's full shadow the mob map can't make it any darker.
    if (sun <= 0.0) {
        return 0.0;
    }
    return min(sun, lite_mob_shadow(pixelLockedPosition, normal, true));
}

#ifdef LITE_TRACED_SUN
#include <vibrancy:traced_sun.glsl>
#include <vibrancy:shared_rays.glsl>

// How much of the last lite_shadow_visibility came from rays, and the colour these found the light to
// have behind glass. 0 as well where the map left no doubt and no ray was sent. The colour of what
// maps see is in a map of its own (hooks/sun_surface.glsl).
float lite_tracedSunShare = 0.0;
vec3 lite_tracedSunTint = vec3(1.0);

float lite_traced_visibility(vec3 pixelLockedPosition, vec3 normal, out bool isFromMap) {
    // rays start where lite_start_square has them start, which is at the point itself without it
    float lit = sunFromRays(pixelLockedPosition + ontoFace, normal, lite_tracedSunTint, isFromMap);
    lit = mix(lit, 1.0, lite_shadow_distance_fade(pixelLockedPosition));
    return lit > 0.0 && !raysHaveAllMobs() ? min(lit, lite_mob_shadow(pixelLockedPosition, normal, true)) : lit;
}

// Soften shadow edges and Softer with distance where rays find the sun's shadows. A ray says lit or not and nothing in
// between, so the four pixels of every 2x2 square start theirs apart and share what they find (vibrancy:shared_rays.glsl),
// which blurs an edge by about half a texel for no more rays. Only for a host that can call this before it asks for the
// shadow and lite_square_visibility right after, both from uniform control flow and after lite_shadow_position: terrain
// that nothing is cut out of. Elsewhere rays leave the edges as they are.
bool lite_sharesSquare = false;

void lite_start_square(vec3 shadowPosition, vec3 normal) {
    if (!lite_blurs(LITE_SOFT_EDGES | LITE_SOFT_DISTANCE) || LiteTracedSun.xy == uvec2(0u)) {
        return;
    }
    lite_sharesSquare = true;
    // counted from a corner of the camera's block, half a block behind the surface
    vec3 place = shadowPosition + LiteCameraFraction.xyz - normal * 0.5;
    startSharing(place, normal, lite_texelPlace, lite_texelU, lite_texelV, true, lite_blurs(LITE_BLUR_OVER_TEXELS));
}

// wasAsked is whether this pixel asked for its shadow at all: one that didn't has nothing to share.
float lite_square_visibility(float visibility, bool wasAsked) {
    if (!lite_sharesSquare) {
        return visibility;
    }
    hasAnswer = wasAsked;
    return averageOfSquare(vec3(visibility)).x;
}
#endif

#ifdef LITE_SUN_RAYS_ONLY
// lite_sun_shadow where there is no map to ask: a single ray, for what light does at places that
// aren't being drawn themselves.
float lite_single_ray_shadow(vec3 cameraRelative, vec3 normal) {
    if (!lite_feature(LITE_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float share = tracedSunShare(cameraRelative) * (1.0 - lite_shadow_distance_fade(cameraRelative));
    if (share <= 0.0) {
        return 1.0;
    }
    float seen;
    vec3 light = lightOfSun(tracedSun(), cameraRelative + normal * RAY_OFFSET, LiteShadowLightDirection.xyz, false, seen);
    return mix(1.0, max(light.r, max(light.g, light.b)), share);
}
#endif

// The colour of the light that the last lite_shadow_visibility was about, given what maps say it is.
vec3 lite_seen_sun_tint(vec3 mapped) {
#ifdef LITE_TRACED_SUN
    return mix(mapped, lite_tracedSunTint, lite_tracedSunShare);
#else
    return mapped;
#endif
}

// The combined visibility of the sun (or moon), whatever is in its way. pixelLockedPosition is the
// position after pixel lock, or the plain position when the lock is off (see lite_shadow_position).
// On something that sways both are where it is without wind, as that is how it casts its own shadow.
float lite_shadow_visibility(vec3 pixelLockedPosition, vec3 normal) {
#ifdef LITE_TRACED_SUN
    lite_tracedSunShare = lite_feature(LITE_FEATURE_SHADOWS) ? tracedSunShare(pixelLockedPosition) : 0.0;
    if (lite_tracedSunShare > 0.0) {
        bool isFromMap;
        float traced = lite_traced_visibility(pixelLockedPosition, normal, isFromMap);
        float visibility = lite_tracedSunShare >= 1.0 ? traced
            : mix(lite_mapped_visibility(pixelLockedPosition, normal), traced, lite_tracedSunShare);
        lite_tracedSunShare = isFromMap ? 0.0 : lite_tracedSunShare;
        return visibility;
    }
#endif
    return lite_mapped_visibility(pixelLockedPosition, normal);
}

// The same for a surface that light doesn't get through. Where facing (lite_light_facing) is 0 and the
// face itself is turned away as well, it shows nothing of the sun whatever the answer is, so no map is
// read and no ray sent. Whoever reads the answer without either of them has facing be 1 for its
// surfaces: glass and water, and what lite_reads_shadow_behind (hooks/turned_shadow.glsl) knows.
float lite_solid_shadow_visibility(vec3 pixelLockedPosition, vec3 normal, float facing) {
    if (facing <= 0.0 && dot(normal, LiteShadowLightDirection.xyz) < 0.0 && !lite_feature(LITE_FEATURE_DEBUG_SHADOWS)) {
        return 0.0;
    }
    return lite_shadow_visibility(pixelLockedPosition, normal);
}

// The position shadows are looked up at: the centre of the texel they fall on when pixel lock is on
// for shadows. Finds that texel (pixel_lock.glsl) with the lock off too, since the effects on the
// surface are always locked to it. textureTexels is the size of the bound texture in texels. Call from
// uniform control flow: it takes screen derivatives, which is why it isn't in pixel_lock.glsl, which
// the vertex shaders include.
vec3 lite_shadow_position(vec3 cameraRelative, vec3 normal, vec2 uv, vec2 textureTexels) {
    lite_find_texel(uv * textureTexels, dFdx(uv) * textureTexels, dFdy(uv) * textureTexels, dFdx(cameraRelative), dFdy(cameraRelative));
    return lite_shadows_at_texels() ? cameraRelative + lite_toTexelCentre : cameraRelative;
}

#endif
