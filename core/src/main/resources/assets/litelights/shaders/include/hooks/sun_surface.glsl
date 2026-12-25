#ifndef LITELIGHTS_HOOK_SUN_SURFACE_GLSL
#define LITELIGHTS_HOOK_SUN_SURFACE_GLSL

// What the texture of a block makes of the sun's light in Realtime and Ray Traced: side light, bumps and sides of
// Vibrancy's relief, and the highlights of Shiny surfaces: Full with the sky's reflection. An End flash,
// which has a pass of its own, has them there (sky_light/render.fsh). The sun's light is added as the
// land is drawn, so near land gets them here, in variants of Sodium's opaque pipelines that Vibrancy makes
// (LITE_SUN_SURFACE_HOOK, its AmbientTerrain) with what is on defined: FAUX_PBR, RAKING_LIGHT or BUMPS.
// In every other pipeline the light is added as on a flat, dull surface. Include after the
// relief hook, and only where terrain has shadows.
//
// LITE_SUN_TINT_HOOK does the same for what coloured glass and water do to that light on its way
// (Vibrancy's SunTint), and is only there while there are any.
#if defined(LITE_SUN_TINT_HOOK) && !defined(OIT_ALPHA_ONLY)
#define LITE_SUN_TINT
#define SHADOW_MAPS
#define SHARED_SUN
layout(std140) uniform u_SunTint {
    mat4 u_ToLeftTint;
    mat4 u_ToRightTint;
    vec4 u_TintParams; // how much of it is from the right map
};
#include <litelights:sun_fisheye.glsl>
#include <vibrancy:sky_shadow_term.glsl>
#endif

#if defined(LITE_SUN_SURFACE_HOOK) && !defined(OIT_ALPHA_ONLY)
#define LITE_SUN_SURFACE
// the shadows inside the relief are in the land's own already
#ifndef SHARED_SUN
#define SHARED_SUN
#endif
#ifdef LITE_RELIEF
#define SURFACE_DEPTH
#endif
#include <vibrancy:surface_shading.glsl>
#ifdef FAUX_PBR
#include <litelights:light_post/highlights.glsl>
#include <vibrancy:covered_surface.glsl>
#endif
#endif

// The colour that the sun's light has at a place by the maps, white where nothing is in its way.
vec3 lite_sun_tint(vec3 cameraRelative) {
#ifdef LITE_SUN_TINT
    vec4 position = vec4(cameraRelative, 1.0);
    return skyLightTint(
        lite_sun_fisheye((u_ToLeftTint * position).xyz) * 0.5 + 0.5,
        lite_sun_fisheye((u_ToRightTint * position).xyz) * 0.5 + 0.5,
        u_TintParams.x);
#else
    return vec3(1.0);
#endif
}

#ifdef LITE_SUN_SURFACE
// Call from uniform control flow, once everything that lies on the block is drawn.
vec3 lite_add_sun_on_texture(vec3 color, vec3 albedo, LiteSurface surface, float skyLight, vec3 tint) {
    vec2 alongX = dFdx(surface.uv);
    vec2 alongY = dFdy(surface.uv);
    vec3 positionDx = dFdx(surface.position);
    vec3 positionDy = dFdy(surface.position);
    vec2 texel = surface.uv;
#ifdef SURFACE_DEPTH
    texel = lite_relief.texCoord;
#endif
    Surface texture = readSurface(texel, alongX, alongY, positionDx, positionDy);
    bool isBuried = lite_covered > 0.0;
    vec3 toLight = LiteShadowLightDirection.xyz;
    float diffuse = dot(surface.normal, toLight);
    float skyLevel = clamp(skyLight / 240.0, 0.0, 1.0);
    vec3 added = vec3(0.0);
    float shade = 1.0;

    if (skyLevel <= 0.0 || !lite_world_pass()) {
        return color;
    }

#ifdef FAUX_PBR
    vec3 toCamera = -normalize(surface.position);
    Surface shiny = coverSurface(texture, isBuried);
    // under a roof only a part of the sky can be seen
    added = skySheen(shiny, surface.normal, toCamera) * skyLevel * skyLevel * (1.0 - lite_mirrored_share(surface));

    if (diffuse > 0.0) {
        vec3 reflected = highlight(shiny, surface.normal, toCamera, toLight, albedo) * skyLevel * LiteAddedSun.rgb;
        added += lite_unshown(reflected * surface.shadow * tint, toLight, surface, 1.0);
    }
#endif

    if (diffuse > 0.0) {
#ifdef RELIEF
        if (isBuried) {
            flatten(texture);
        }
#ifdef SURFACE_DEPTH
        float relief = applyRelief(texture, lite_relief, surface.normal, toLight, diffuse);
#else
        float relief = applyRelief(texture, surface.normal, toLight, diffuse);
#endif
        float brightness = max(LiteAddedSun.r, max(LiteAddedSun.g, LiteAddedSun.b)) * 3.0;
        shade = rakedShade(relief, brightness * surface.shadow * max(tint.r, max(tint.g, tint.b)) * skyLevel);
#endif
        added += lite_sunlight_to_add(color, albedo, diffuse, skyLight, surface.shadow, surface.facing)
            * lite_sun_tint_share(tint);
    }

    return color * shade + added * (1.0 - min(color, vec3(1.0)));
}
#endif

#endif
