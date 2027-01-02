#ifndef LIGHTWORK_SHADOW_GLSL
#define LIGHTWORK_SHADOW_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:pixel_lock.glsl>
#include <lightwork:grid_rays.glsl>
#include <lightwork:shadow_mask.glsl>

// The shadows of the sun and moon. Everything that asks whether a point is in the sun calls
// lightwork_shadow_visibility (or lightwork_sun_shadow for what stands still), and which method answers is
// decided in here and nowhere else (docs/ARCHITECTURE.md, "The sun and moon"): a ray through the
// block grid (grid_rays.glsl), or with LIGHTWORK_TRACED_SUN, which needs a pipeline of its own
// (TracedSunVariants), a hardware ray near the camera. There is no shadow map.
//
// What last frame's grid rays to the sun and moon found, where these are sent once the level is drawn
// (shadow_mask.glsl); a placeholder otherwise, which is never read.
uniform sampler2D LightworkSoftShadows;

// How far the wind has moved the surface that is being drawn from where it stands without it. Whoever draws what
// sways sets it before asking for its shadow: the picture of last frame's rays has a surface where it was seen.
vec3 lightwork_drawnShift = vec3(0.0);

// Flat-shaded face normal from the position's screen derivatives, turned toward the camera. Terrain
// and block-model vertices carry no normal Lightwork can use, and their faces are flat, so this is
// exact. Here because this file is fragment-only, like the derivatives.
vec3 lightwork_face_normal(vec3 position) {
    vec3 normal = normalize(cross(dFdx(position), dFdy(position)));
    return dot(normal, position) > 0.0 ? -normal : normal;
}

// The same for terrain, which the wind may have moved: the normal of the face standing still. Swaying
// tilts a face by a degree or two, which is enough to turn one that the light grazes to and from the
// light. Which side is seen goes by where the face is now.
vec3 lightwork_still_normal(vec3 stillPosition, vec3 position) {
    vec3 normal = normalize(cross(dFdx(stillPosition), dFdy(stillPosition)));
    return dot(cross(dFdx(position), dFdy(position)), position) > 0.0 ? -normal : normal;
}

// Shadows thin out over the last tenth of the shadow distance instead of stopping at a line;
// past it there is nothing to look up.
float lightwork_shadow_distance_fade(vec3 cameraRelative) {
    return smoothstep(LightworkShadowParams.w * 0.9, LightworkShadowParams.w, length(cameraRelative.xz));
}

// What last frame's grid rays found for a place (shadow_mask.glsl), which takes the place of its own ray. False
// where there is nothing to go by: no such picture is made, or the place wasn't on screen a frame ago. The place is
// the middle of its texel where shadows are locked to texels, so a texel gets one answer here as from its own ray.
bool lightwork_reused_grid_sun(vec3 cameraRelative, vec3 normal, out float lit) {
    lit = 1.0;
    if (!lightwork_locked(LIGHTWORK_REUSED_SHADOWS)) {
        return false;
    }
    return lightwork_mask_kept(LightworkSoftShadows, cameraRelative, lightwork_mask_facing(normal), lit);
}

// What the picture has at the pixel that is being drawn. Where it is smaller than the screen (Sun shadow resolution) a pixel of
// it covers four or sixteen, and at the outline of a thing its answer may be of the thing or of what is behind it: it is
// taken from the pixel beside it then, on the side this one lies on, if that one is of this surface.
float lightwork_mask_at_pixel(sampler2D picture, float facing) {
    vec2 size = vec2(textureSize(picture, 0));
    vec2 place = gl_FragCoord.xy * LightworkScreen.zw * size;
    vec4 here = texelFetch(picture, ivec2(place), 0);
    if (size.x < LightworkScreen.x) {
        float inFront = 1.0 / gl_FragCoord.w;
        ivec2 side = ivec2(greaterThanEqual(fract(place), vec2(0.5))) * 2 - 1;
        for (int i = 1; i < 4 && !(here.a > 0.0 && lightwork_mask_same_surface(inFront, facing, here.b, here.a)); i++) {
            vec4 beside = texelFetch(picture, clamp(ivec2(place) + side * ivec2(i & 1, i >> 1), ivec2(0), ivec2(size) - 1), 0);
            bool isSame = beside.a > 0.0 && lightwork_mask_same_surface(inFront, facing, beside.b, beside.a);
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
bool lightwork_reused_grid_sun_here(vec3 cameraRelative, vec3 normal, out float lit) {
    lit = 1.0;
    if (!lightwork_locked(LIGHTWORK_REUSED_SHADOWS)) {
        return false;
    }
    if (!lightwork_mask_kept(LightworkSoftShadows, cameraRelative + lightwork_drawnShift, lightwork_mask_facing(normal), lit)) {
        lit = lightwork_mask_at_pixel(LightworkSoftShadows, lightwork_mask_facing(normal));
    }
    return true;
}

// isDrawn for the surface a pixel is being drawn of, as opposed to a place something else asks about.
float lightwork_sun_shadow(vec3 cameraRelative, vec3 normal, bool isDrawn) {
    if (!lightwork_feature(LIGHTWORK_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float distanceFade = lightwork_shadow_distance_fade(cameraRelative);
    if (distanceFade >= 1.0) {
        return 1.0;
    }
    if (!lightwork_has_grid()) {
        return 1.0;
    }
    float lit;
    // A mob or anything else that moves was somewhere else a frame ago: the picture of that frame has the ground behind
    // it at this place, or another part of the mob. Its surfaces send their own ray in every frame.
    bool isKept = !lightwork_gridOnMover
            && (isDrawn ? lightwork_reused_grid_sun_here(cameraRelative, normal, lit) : lightwork_reused_grid_sun(cameraRelative, normal, lit));
    if (!isKept) {
        lit = lightwork_grid_sun(cameraRelative, normal);
    }
    return mix(lit, 1.0, distanceFade);
}

float lightwork_sun_shadow(vec3 cameraRelative, vec3 normal) {
    return lightwork_sun_shadow(cameraRelative, normal, false);
}

#ifdef LIGHTWORK_TRACED_SUN
#include <lightwork:traced_sun.glsl>

// How much of the last lightwork_shadow_visibility came from hardware rays, and the colour these found the
// light to have behind glass. 0 as well where the grid left no doubt and no such ray was sent.
float lightwork_tracedSunShare = 0.0;
vec3 lightwork_tracedSunTint = vec3(1.0);

float lightwork_traced_visibility(vec3 pixelLockedPosition, vec3 normal, out bool isFromMap) {
    float lit = sunFromRays(pixelLockedPosition, normal, lightwork_tracedSunTint, isFromMap);
    lit = mix(lit, 1.0, lightwork_shadow_distance_fade(pixelLockedPosition));
    return lit;
}
#endif

#ifdef LIGHTWORK_SUN_RAYS_ONLY
// lightwork_sun_shadow from a single hardware ray, for what light does at places that aren't being drawn
// themselves.
float lightwork_single_ray_shadow(vec3 cameraRelative, vec3 normal) {
    if (!lightwork_feature(LIGHTWORK_FEATURE_SHADOWS)) {
        return 1.0;
    }
    float share = tracedSunShare(cameraRelative) * (1.0 - lightwork_shadow_distance_fade(cameraRelative));
    if (share <= 0.0) {
        return 1.0;
    }
    float seen;
    vec3 light = lightOfSun(tracedSun(), cameraRelative + normal * RAY_OFFSET, LightworkShadowLightDirection.xyz, false, seen);
    return mix(1.0, max(light.r, max(light.g, light.b)), share);
}
#endif

// The colour of the light that the last lightwork_shadow_visibility was about, given what it is without rays.
vec3 lightwork_seen_sun_tint(vec3 mapped) {
#ifdef LIGHTWORK_TRACED_SUN
    return mix(mapped, lightwork_tracedSunTint, lightwork_tracedSunShare);
#else
    return mapped;
#endif
}

// The combined visibility of the sun (or moon), whatever is in its way. pixelLockedPosition is the
// position after pixel lock, or the plain position when the lock is off (see lightwork_shadow_position).
// On something that sways both are where it is without wind, as that is how it casts its own shadow.
float lightwork_shadow_visibility(vec3 pixelLockedPosition, vec3 normal) {
#ifdef LIGHTWORK_TRACED_SUN
    lightwork_tracedSunShare = lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) ? tracedSunShare(pixelLockedPosition) : 0.0;
    if (lightwork_tracedSunShare > 0.0) {
        bool isFromMap;
        float traced = lightwork_traced_visibility(pixelLockedPosition, normal, isFromMap);
        float visibility = lightwork_tracedSunShare >= 1.0 ? traced
            : mix(lightwork_sun_shadow(pixelLockedPosition, normal, true), traced, lightwork_tracedSunShare);
        lightwork_tracedSunShare = isFromMap ? 0.0 : lightwork_tracedSunShare;
        return visibility;
    }
#endif
    return lightwork_sun_shadow(pixelLockedPosition, normal, true);
}

// The same for a surface that light doesn't get through. Where facing (lightwork_light_facing) is 0 and the
// face itself is turned away as well, it shows nothing of the sun whatever the answer is, so no ray
// is sent. Whoever reads the answer without either of them has facing be 1 for its
// surfaces: glass and water, and what lightwork_reads_shadow_behind (hooks/turned_shadow.glsl) knows.
float lightwork_solid_shadow_visibility(vec3 pixelLockedPosition, vec3 normal, float facing) {
    if (facing <= 0.0 && dot(normal, LightworkShadowLightDirection.xyz) < 0.0 && !lightwork_feature(LIGHTWORK_FEATURE_DEBUG_SHADOWS)) {
        return 0.0;
    }
    return lightwork_shadow_visibility(pixelLockedPosition, normal);
}

// The same for a host that has called lightwork_find_texel, anywhere after it: asked for where it is needed, it takes no registers until then.
vec3 lightwork_locked_position(vec3 cameraRelative) {
    return lightwork_locked(LIGHTWORK_LOCK_SHADOWS) ? cameraRelative + lightwork_to_texel_centre() : cameraRelative;
}

// The position shadows are looked up at: the centre of the texel they fall on when pixel lock is on
// for shadows. Finds that texel (pixel_lock.glsl) with the lock off too, since the effects on the
// surface are always locked to it. textureTexels is the size of the bound texture in texels. Call from
// uniform control flow: it takes screen derivatives, which is why it isn't in pixel_lock.glsl, which
// the vertex shaders include.
vec3 lightwork_shadow_position(vec3 cameraRelative, vec3 normal, vec2 uv, vec2 textureTexels) {
    lightwork_find_texel(uv * textureTexels, dFdx(uv) * textureTexels, dFdy(uv) * textureTexels, dFdx(cameraRelative), dFdy(cameraRelative));
    return lightwork_locked_position(cameraRelative);
}

#endif
