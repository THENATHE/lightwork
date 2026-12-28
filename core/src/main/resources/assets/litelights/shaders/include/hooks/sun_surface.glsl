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
// As half floats: how the texel leans and how rough it is, and what the relief makes of the light's cosine and adds to it.
uvec2 lite_sunShine;
uint lite_sunRelief;
#endif

// Reads what the texture makes of the sun's light, right after the relief hook. The relief and the ten derivatives that say
// how the texture lies on the face would take registers all through the sun's ray if they were kept until the light is added,
// and that is where the shader needs most of them. Call from uniform control flow.
void lite_read_sun_surface(vec2 uv, vec3 position, vec3 normal) {
#ifdef LITE_SUN_SURFACE
    vec2 texel = uv;
#ifdef SURFACE_DEPTH
    texel = lite_relief.texCoord;
#endif
    Surface texture = readSurface(texel, dFdx(uv), dFdy(uv), dFdx(position), dFdy(position));
#ifdef FAUX_PBR
    lite_sunShine = uvec2(packHalf2x16(texture.tilt.xy), packHalf2x16(vec2(texture.tilt.z, texture.roughness)));
#endif
#ifdef RELIEF
    vec3 toLight = LiteShadowLightDirection.xyz;
    float diffuse = dot(normal, toLight);
#ifdef SURFACE_DEPTH
    // the terrain's shadow has that of the relief in it
    float relief = applyRelief(texture, lite_relief, normal, toLight, 1.0, diffuse);
#else
    float relief = applyRelief(texture, normal, toLight, diffuse);
#endif
    lite_sunRelief = packHalf2x16(vec2(diffuse, relief));
#endif
#endif
}

#ifdef LITE_SUN_SURFACE
// Once everything that lies on the block is drawn.
vec3 lite_add_sun_on_texture(vec3 color, vec3 albedo, LiteSurface surface, float skyLight, vec3 tint) {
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
    vec2 rest = unpackHalf2x16(lite_sunShine.y);
    Surface shiny = coverSurface(Surface(vec3(unpackHalf2x16(lite_sunShine.x), rest.x), rest.y, 0.0), isBuried);
    // under a roof only a part of the sky can be seen
    added = skySheen(shiny, surface.normal, toCamera) * skyLevel * skyLevel * (1.0 - lite_mirrored_share(surface));

    if (diffuse > 0.0) {
        vec3 reflected = highlight(shiny, surface.normal, toCamera, toLight, albedo) * skyLevel * LiteAddedSun.rgb;
        added += lite_unshown(reflected * surface.shadow * tint, toLight, surface, 1.0);
    }
#endif

    if (diffuse > 0.0) {
#ifdef RELIEF
        // what lies on the block fills the hollows
        vec2 raked = isBuried ? vec2(diffuse, 0.0) : unpackHalf2x16(lite_sunRelief);
        float relief = raked.y;
        diffuse = raked.x;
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
