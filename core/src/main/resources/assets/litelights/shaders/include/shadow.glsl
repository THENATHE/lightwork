#ifndef LITELIGHTS_SHADOW_GLSL
#define LITELIGHTS_SHADOW_GLSL

#include <litelights:frame.glsl>
#include <litelights:pixel_lock.glsl>
#include <litelights:grid_rays.glsl>
#include <litelights:shadow_mask.glsl>

// The shadows of the sun and moon. Everything that asks whether a point is in the sun calls
// lite_shadow_visibility (or lite_sun_shadow for what stands still), and which method answers is
// decided in here and nowhere else (docs/ARCHITECTURE.md, "The sun and moon"): a ray through the
// block grid (grid_rays.glsl), or with LITE_TRACED_SUN, which needs a pipeline of its own
// (TracedSunVariants), a hardware ray near the camera. There is no shadow map.
//
// What last frame's grid rays to the sun and moon found, where these are sent once the level is drawn
// (shadow_mask.glsl); a placeholder otherwise, which is never read.
uniform sampler2D LiteSoftShadows;

// How far the wind has moved the surface that is being drawn from where it stands without it. Whoever draws what
// sways sets it before asking for its shadow: the picture of last frame's rays has a surface where it was seen.
vec3 lite_drawnShift = vec3(0.0);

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

// Shadows thin out over the last tenth of the shadow distance instead of stopping at a line;
// past it there is nothing to look up.
float lite_shadow_distance_fade(vec3 cameraRelative) {
    return smoothstep(LiteShadowParams.w * 0.9, LiteShadowParams.w, length(cameraRelative.xz));
}

// What last frame's grid rays found for a place (shadow_mask.glsl), which takes the place of its own ray. False
// where there is nothing to go by: no such picture is made, or the place wasn't on screen a frame ago. The place is
// the middle of its texel where shadows are locked to texels, so a texel gets one answer here as from its own ray.
bool lite_reused_grid_sun(vec3 cameraRelative, vec3 normal, out float lit) {
    lit = 1.0;
    if (!lite_locked(LITE_REUSED_SHADOWS)) {
        return false;
    }
    return lite_mask_kept(LiteSoftShadows, cameraRelative, lite_mask_facing(normal), lit);
}

// What the picture has at the pixel that is being drawn. Where it is smaller than the screen (Sun shadow resolution) a pixel of
// it covers four or sixteen, and at the outline of a thing its answer may be of the thing or of what is behind it: it is
// taken from the pixel beside it then, on the side this one lies on, if that one is of this surface.
float lite_mask_at_pixel(sampler2D picture, float facing) {
    vec2 size = vec2(textureSize(picture, 0));
    vec2 place = gl_FragCoord.xy * LiteScreen.zw * size;
    vec4 here = texelFetch(picture, ivec2(place), 0);
    if (size.x < LiteScreen.x) {
        float inFront = 1.0 / gl_FragCoord.w;
        ivec2 side = ivec2(greaterThanEqual(fract(place), vec2(0.5))) * 2 - 1;
        for (int i = 1; i < 4 && !(here.a > 0.0 && lite_mask_same_surface(inFront, facing, here.b, here.a)); i++) {
            vec4 beside = texelFetch(picture, clamp(ivec2(place) + side * ivec2(i & 1, i >> 1), ivec2(0), ivec2(size) - 1), 0);
            bool isSame = beside.a > 0.0 && lite_mask_same_surface(inFront, facing, beside.b, beside.a);
            here = isSame ? beside : here;
        }
    }
    return here.a > 0.0 ? here.r : 1.0;
}

// The same for the surface that is being drawn, which gets an answer wherever there is such a picture and sends no
// ray of its own then. A group of pixels is as slow as its slowest one, so a few that send a ray after all would cost
// nearly as much as all of them doing it, and what is drawn and then hidden by something nearer was never on screen
// to have an answer. Where the place has none, the pixel itself is asked: with shadows locked to texels and the
// middle of the texel hidden, that is the answer of the same texel, and where something has just come into view it is
// that of whatever was seen there a frame ago, for the one frame until the place has its own.
bool lite_reused_grid_sun_here(vec3 cameraRelative, vec3 normal, out float lit) {
    lit = 1.0;
    if (!lite_locked(LITE_REUSED_SHADOWS)) {
        return false;
    }
    if (!lite_mask_kept(LiteSoftShadows, cameraRelative + lite_drawnShift, lite_mask_facing(normal), lit)) {
        lit = lite_mask_at_pixel(LiteSoftShadows, lite_mask_facing(normal));
    }
    return true;
}

// isDrawn for the surface a pixel is being drawn of, as opposed to a place something else asks about.
float lite_sun_shadow(vec3 cameraRelative, vec3 normal, bool isDrawn) {
    if (!lite_feature(LITE_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float distanceFade = lite_shadow_distance_fade(cameraRelative);
    if (distanceFade >= 1.0) {
        return 1.0;
    }
    if (!lite_has_grid()) {
        return 1.0;
    }
    float lit;
    // A mob or anything else that moves was somewhere else a frame ago: the picture of that frame has the ground behind
    // it at this place, or another part of the mob. Its surfaces send their own ray in every frame.
    bool isKept = !lite_gridOnMover
            && (isDrawn ? lite_reused_grid_sun_here(cameraRelative, normal, lit) : lite_reused_grid_sun(cameraRelative, normal, lit));
    if (!isKept) {
        lit = lite_grid_sun(cameraRelative, normal);
    }
    return mix(lit, 1.0, distanceFade);
}

float lite_sun_shadow(vec3 cameraRelative, vec3 normal) {
    return lite_sun_shadow(cameraRelative, normal, false);
}

#ifdef LITE_TRACED_SUN
#include <vibrancy:traced_sun.glsl>

// How much of the last lite_shadow_visibility came from hardware rays, and the colour these found the
// light to have behind glass. 0 as well where the grid left no doubt and no such ray was sent.
float lite_tracedSunShare = 0.0;
vec3 lite_tracedSunTint = vec3(1.0);

float lite_traced_visibility(vec3 pixelLockedPosition, vec3 normal, out bool isFromMap) {
    float lit = sunFromRays(pixelLockedPosition, normal, lite_tracedSunTint, isFromMap);
    lit = mix(lit, 1.0, lite_shadow_distance_fade(pixelLockedPosition));
    return lit;
}
#endif

#ifdef LITE_SUN_RAYS_ONLY
// lite_sun_shadow from a single hardware ray, for what light does at places that aren't being drawn
// themselves.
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

// The colour of the light that the last lite_shadow_visibility was about, given what it is without rays.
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
            : mix(lite_sun_shadow(pixelLockedPosition, normal, true), traced, lite_tracedSunShare);
        lite_tracedSunShare = isFromMap ? 0.0 : lite_tracedSunShare;
        return visibility;
    }
#endif
    return lite_sun_shadow(pixelLockedPosition, normal, true);
}

// The same for a surface that light doesn't get through. Where facing (lite_light_facing) is 0 and the
// face itself is turned away as well, it shows nothing of the sun whatever the answer is, so no ray
// is sent. Whoever reads the answer without either of them has facing be 1 for its
// surfaces: glass and water, and what lite_reads_shadow_behind (hooks/turned_shadow.glsl) knows.
float lite_solid_shadow_visibility(vec3 pixelLockedPosition, vec3 normal, float facing) {
    if (facing <= 0.0 && dot(normal, LiteShadowLightDirection.xyz) < 0.0 && !lite_feature(LITE_FEATURE_DEBUG_SHADOWS)) {
        return 0.0;
    }
    return lite_shadow_visibility(pixelLockedPosition, normal);
}

// The same for a host that has called lite_find_texel, anywhere after it: asked for where it is needed, it takes no registers until then.
vec3 lite_locked_position(vec3 cameraRelative) {
    return lite_locked(LITE_LOCK_SHADOWS) ? cameraRelative + lite_to_texel_centre() : cameraRelative;
}

// The position shadows are looked up at: the centre of the texel they fall on when pixel lock is on
// for shadows. Finds that texel (pixel_lock.glsl) with the lock off too, since the effects on the
// surface are always locked to it. textureTexels is the size of the bound texture in texels. Call from
// uniform control flow: it takes screen derivatives, which is why it isn't in pixel_lock.glsl, which
// the vertex shaders include.
vec3 lite_shadow_position(vec3 cameraRelative, vec3 normal, vec2 uv, vec2 textureTexels) {
    lite_find_texel(uv * textureTexels, dFdx(uv) * textureTexels, dFdy(uv) * textureTexels, dFdx(cameraRelative), dFdy(cameraRelative));
    return lite_locked_position(cameraRelative);
}

#endif
