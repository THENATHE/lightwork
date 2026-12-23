#ifndef LITELIGHTS_LIGHT_POST_SURFACE_LIGHT_GLSL
#define LITELIGHTS_LIGHT_POST_SURFACE_LIGHT_GLSL

#include <litelights:frame.glsl>
#include <litelights:material.glsl>
#include <litelights:surface.glsl>
#include <litelights:light_post/glint.glsl>
#include <litelights:light_post/ray_pattern.glsl>
#include <litelights:colour.glsl>

// Surface effects of the light-post stream: enhanced light on glowing blocks, the night tone,
// glint and where light rays land. Everything here works on lit colour, before fog. Fragment
// shaders only: it needs shadow.glsl and pixel_lock.glsl, included before the hooks.

// --- Enhanced light ---------------------------------------------------------------------------

// How much a glowing texel glows: its bright parts fully, its dark parts not at all. Measured on
// the brightest channel, so saturated light (orange lava, red redstone, blue soul fire) counts as
// bright. Bloom's emissive mask uses this.
float lite_glow_amount(vec3 color) {
    return smoothstep(0.4, 0.9, max(color.r, max(color.g, color.b)));
}

// Glowing blocks look hotter (bright parts brighter, their cores a little whiter) and their dark
// parts darker. Keeps each texel's hue, so soul fire stays blue.
vec3 lite_enhanced_glow(vec3 color) {
    float luma = lite_luma(color);
    float hot = smoothstep(0.45, 0.95, luma);
    float dark = 1.0 - smoothstep(0.12, 0.5, luma);
    color *= 1.0 - 0.38 * dark;
    float peak = max(color.r, max(color.g, color.b));
    vec3 heated = color * 1.2 + (vec3(peak) - color) * 0.14;
    return min(mix(color, heated, hot), vec3(1.0));
}

// --- Night tone -------------------------------------------------------------------------------

// At night the share of a surface's light that comes from the sky turns a cool moonlit blue, at
// the same brightness. Light from torches, lava and held lights keeps its warmth, and surfaces
// with no sky light (underground) are left alone.
vec3 lite_night_tone(vec3 color, vec2 lightCoord, float strength) {
    float night = LiteAmbientColor.a;
    if (strength * night <= 0.0 || LiteCameraBlock.w != LITE_DIMENSION_OVERWORLD) {
        return color;
    }
    // Vanilla's brightness curve per light level; moonlight is roughly a third as bright as a
    // torch at the same level.
    float skyLevel = clamp(lightCoord.y / 240.0, 0.0, 1.0);
    float blockLevel = clamp(lightCoord.x / 240.0, 0.0, 1.0);
    float sky = skyLevel / (4.0 - 3.0 * skyLevel) * 0.3;
    float block = blockLevel / (4.0 - 3.0 * blockLevel);
    float skyShare = sky / (sky + block + 0.015);
    float amount = strength * night * skyShare;
    float luma = lite_luma(color);
    // The tint has a luma of 1, so the cool colour is as bright as the original.
    vec3 moonlit = mix(vec3(luma), color, 0.75) * vec3(0.90, 1.0, 1.28);
    return mix(color, moonlit, amount);
}

// --- Where light rays land --------------------------------------------------------------------

// Extra light, as a multiple of the surface colour, where light rays land. Under water the ray
// pattern lands as moving shafts of light on the floor. In air, a sunlit spot whose surroundings
// are shaded (a sun patch on a forest floor, light through a window) is where visible beams end,
// so it glows a little warmer; open ground gets nothing.
vec3 lite_ray_landing(LiteSurface surface, float strength) {
    // Beams land on the ground and on walls, not on the leaves they come through.
    if (lite_material_is_foliage(surface.material)) {
        return vec3(0.0);
    }
    float light = strength * lite_lp_sky_openness(surface.lightCoord) * lite_lp_sun_power() * surface.shadow * surface.facing;
    if (light <= 0.01 || LiteShadowLightDirection.w > 0.5) {
        return vec3(0.0);
    }
    vec3 axis = lite_lp_axis_normal(surface.normal);
    vec3 position = lite_locked(LITE_LOCK_LIGHT_RAYS) ? lite_pixel_lock_face(surface.position, axis) : surface.position;

    if (lite_feature(LITE_FEATURE_CAMERA_UNDERWATER)) {
        float shafts = lite_lp_ray_pattern(position, true);
        return vec3(0.75, 0.95, 1.0) * (0.12 * light * shafts);
    }
    if (!lite_feature(LITE_FEATURE_SUN_MAP)) {
        return vec3(0.0);
    }
    vec3 along = LiteShadowLightDirection.xyz;
    vec3 side = normalize(cross(along, abs(along.y) < 0.95 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 across = cross(along, side);
    vec3 base = lite_shadow_offset(position, axis, LiteShadowMapInfo.y);
    const float reach = 1.75;
    float litAround = lite_shadow_lookup(LiteSunShadow, LiteSunShadowMatrix, base + side * reach, LiteShadowMapInfo.x, 0.02)
        + lite_shadow_lookup(LiteSunShadow, LiteSunShadowMatrix, base - side * reach, LiteShadowMapInfo.x, 0.02)
        + lite_shadow_lookup(LiteSunShadow, LiteSunShadowMatrix, base + across * reach, LiteShadowMapInfo.x, 0.02)
        + lite_shadow_lookup(LiteSunShadow, LiteSunShadowMatrix, base - across * reach, LiteShadowMapInfo.x, 0.02);
    float shadedAround = 1.0 - litAround * 0.25;
    // Open ground, sunlit all round, gets nothing: no need to work out the pattern.
    if (shadedAround <= 0.0) {
        return vec3(0.0);
    }
    return LiteSunColor.rgb * (0.07 * light * shadedAround * lite_lp_ray_pattern(position, false));
}

#endif
