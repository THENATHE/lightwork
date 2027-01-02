#ifndef LIGHTWORK_LIGHT_POST_SURFACE_LIGHT_GLSL
#define LIGHTWORK_LIGHT_POST_SURFACE_LIGHT_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:surface.glsl>
#include <lightwork:light_post/glint.glsl>
#include <lightwork:light_post/ray_pattern.glsl>
#include <lightwork:colour.glsl>

// Surface effects of the light-post stream: enhanced light on glowing blocks, the night tone,
// glint and where light rays land. Everything here works on lit colour, before fog. Fragment
// shaders only: it needs shadow.glsl and pixel_lock.glsl, included before the hooks.

// --- Enhanced light ---------------------------------------------------------------------------

// How much a glowing texel glows: its bright parts fully, its dark parts not at all. Measured on
// the brightest channel, so saturated light (orange lava, red redstone, blue soul fire) counts as
// bright. Bloom's emissive mask uses this.
float lightwork_glow_amount(vec3 color) {
    return smoothstep(0.4, 0.9, max(color.r, max(color.g, color.b)));
}

// Glowing blocks look hotter (bright parts brighter, their cores a little whiter) and their dark
// parts darker. Keeps each texel's hue, so soul fire stays blue.
vec3 lightwork_enhanced_glow(vec3 color) {
    float luma = lightwork_luma(color);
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
vec3 lightwork_night_tone(vec3 color, vec2 lightCoord, float strength) {
    float night = LightworkAmbientColor.a;
    if (strength * night <= 0.0 || LightworkCameraBlock.w != LIGHTWORK_DIMENSION_OVERWORLD) {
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
    float luma = lightwork_luma(color);
    // The tint has a luma of 1, so the cool colour is as bright as the original.
    vec3 moonlit = mix(vec3(luma), color, 0.75) * vec3(0.90, 1.0, 1.28);
    return mix(color, moonlit, amount);
}

// --- Where light rays land --------------------------------------------------------------------

// Blocks from a spot to those around it that are asked whether they are lit.
const float LIGHTWORK_LANDING_REACH = 1.75;
// Blocks from the camera at which it isn't looked for any more: far away the spots are too close together to tell apart.
const float LIGHTWORK_LANDING_RAYS_REACH = 64.0;

// Extra light, as a multiple of the surface colour, where light rays land. Under water the ray
// pattern lands as moving shafts of light on the floor. In air, a sunlit spot whose surroundings
// are shaded (a sun patch on a forest floor, light through a window) is where visible beams end,
// so it glows a little warmer; open ground gets nothing.
vec3 lightwork_ray_landing(LightworkSurface surface, float strength) {
    // Beams land on the ground and on walls, not on the leaves they come through.
    if (lightwork_material_is_foliage(surface.material)) {
        return vec3(0.0);
    }
    float light = strength * lightwork_lp_sky_openness(surface.lightCoord) * lightwork_lp_sun_power() * surface.shadow * surface.facing;
    if (light <= 0.01 || LightworkShadowLightDirection.w > 0.5) {
        return vec3(0.0);
    }
    vec3 axis = lightwork_lp_axis_normal(surface.normal);
    vec3 position = lightwork_locked(LIGHTWORK_LOCK_LIGHT_RAYS) ? surface.position + lightwork_to_texel_centre() : surface.position;

    if (lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER)) {
        float shafts = lightwork_lp_ray_pattern(position, true);
        return vec3(0.75, 0.95, 1.0) * (0.12 * light * shafts);
    }
    // Spots around this one, across the light and along it, with a ray from each.
    float nearness = 1.0 - smoothstep(LIGHTWORK_LANDING_RAYS_REACH * 0.75, LIGHTWORK_LANDING_RAYS_REACH, length(surface.position));
    if (nearness <= 0.0) {
        return vec3(0.0);
    }
    // The sun goes from east to west, so north is always across its light.
    vec3 across = vec3(0.0, 0.0, LIGHTWORK_LANDING_REACH);
    vec3 side = normalize(cross(LightworkShadowLightDirection.xyz, across)) * LIGHTWORK_LANDING_REACH;
#ifdef LIGHTWORK_SUN_RAYS_ONLY
    float litAround = lightwork_single_ray_shadow(position + side, axis) + lightwork_single_ray_shadow(position - side, axis)
        + lightwork_single_ray_shadow(position + across, axis) + lightwork_single_ray_shadow(position - across, axis);
#else
    // Two of the four spots for each texel: those to its north and south on one texel and those along the light on
    // the next, like the squares of a chessboard. That is half the rays for the same glow over any two texels. The
    // rays have no soft edges, and where last frame's shadows are kept (Reuse last frame) those answer in their place.
    vec3 inFace = floor(lightwork_block_local(position) * 16.0) * (1.0 - abs(axis));
    bool isNorthAndSouth = (int(inFace.x + inFace.y + inFace.z) & 1) == 0;
    // The spot itself moves from one to the other and back, as every place that is kept takes three registers while the
    // rays are on their way.
    float litAround = 0.0;
    position += isNorthAndSouth ? across : side;
    for (int spot = 0; spot < 2; spot++) {
        float lit;
        if (!lightwork_reused_grid_sun(position, axis, lit)) {
            // with such a picture, a spot that isn't in it counts as lit like the surface itself and sends no ray
            lit = lightwork_locked(LIGHTWORK_REUSED_SHADOWS) ? surface.shadow : lightwork_grid_sun_hard(lightwork_block_local(position) + axis * GRID_LIFT);
        }
        litAround += 2.0 * lit;
        position -= (spot == 0 ? 2.0 : -1.0) * (isNorthAndSouth ? across : side);
    }
#endif
    light *= nearness;
    float shadedAround = 1.0 - litAround * 0.25;
    // Open ground, sunlit all round, gets nothing: no need to work out the pattern.
    if (shadedAround <= 0.0) {
        return vec3(0.0);
    }
    return LightworkSunColor.rgb * (0.07 * light * shadedAround * lightwork_lp_ray_pattern(position, false));
}

#endif
