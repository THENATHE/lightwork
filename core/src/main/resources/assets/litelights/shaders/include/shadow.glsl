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

float lite_kept_sun_shadow(vec3 cameraRelative, vec3 normal) {
    if (!lite_feature(LITE_FEATURE_SUN_MAP)) {
        return 1.0;
    }
    vec3 position = lite_shadow_offset(cameraRelative, normal, LiteShadowMapInfo.y);
    float lit = lite_shadow_lookup(LiteSunShadow, LiteSunShadowMatrix, position, LiteShadowMapInfo.x, 0.02);
    if (lite_feature(LITE_FEATURE_SUN_MAP_FADING)) {
        float previous = lite_shadow_lookup(LiteSunShadowPrev, LiteSunShadowMatrixPrev, position, LiteShadowMapInfo.x, 0.02);
        lit = mix(previous, lit, LiteShadowFade.x);
    }
    return lit;
}

// Shadows thin out over the last tenth of the shadow distance instead of stopping at a line;
// past it there is nothing to look up.
float lite_shadow_distance_fade(vec3 cameraRelative) {
    return smoothstep(LiteShadowParams.w * 0.9, LiteShadowParams.w, length(cameraRelative.xz));
}

float lite_sun_shadow(vec3 cameraRelative, vec3 normal) {
    if (!lite_feature(LITE_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float distanceFade = lite_shadow_distance_fade(cameraRelative);
    if (distanceFade >= 1.0) {
        return 1.0;
    }
    return mix(lite_kept_sun_shadow(cameraRelative, normal), 1.0, distanceFade);
}

float lite_mob_shadow(vec3 cameraRelative, vec3 normal) {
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
    float lit = lite_shadow_lookup(LiteMobShadow, LiteMobShadowMatrix, position, LiteShadowMapInfo.z, 0.02);
    return mix(lit, 1.0, pastReach);
}

// The darker of the terrain's map and the map of mobs.
float lite_mapped_visibility(vec3 pixelLockedPosition, vec3 normal) {
    float sun = lite_sun_shadow(pixelLockedPosition, normal);
    // In the terrain's full shadow the mob map can't make it any darker.
    if (sun <= 0.0) {
        return 0.0;
    }
    return min(sun, lite_mob_shadow(pixelLockedPosition, normal));
}

#ifdef LITE_TRACED_SUN
#include <vibrancy:traced_sun.glsl>

// How much of the last lite_shadow_visibility came from rays, and the colour these found the light to
// have behind glass. 0 as well where the map left no doubt and no ray was sent. The colour of what
// maps see is in a map of its own (hooks/sun_surface.glsl).
float lite_tracedSunShare = 0.0;
vec3 lite_tracedSunTint = vec3(1.0);

float lite_traced_visibility(vec3 pixelLockedPosition, vec3 normal, out bool isFromMap) {
    float lit = sunFromRays(pixelLockedPosition, normal, lite_tracedSunTint, isFromMap);
    lit = mix(lit, 1.0, lite_shadow_distance_fade(pixelLockedPosition));
    return lit > 0.0 && !raysHaveAllMobs() ? min(lit, lite_mob_shadow(pixelLockedPosition, normal)) : lit;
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
    return lite_locked(LITE_LOCK_SHADOWS) ? cameraRelative + lite_toTexelCentre : cameraRelative;
}

#endif
