#ifndef LITELIGHTS_LIGHT_POST_HIGHLIGHTS_GLSL
#define LITELIGHTS_LIGHT_POST_HIGHLIGHTS_GLSL

// What a surface shows of the sun and the sky before Shiny surfaces adds anything: the glint and the
// mirrors of water, ice and puddles. Whatever adds a reflection of the same light asks here first and
// leaves out what is there already, so that a surface is never brighter than the brighter of the two
// makes it. docs/ARCHITECTURE.md, "What shines", has the whole order.
//
// Fragment shaders of near terrain and far water only. The host names its block atlas sampler in
// LITE_HOST_BLOCK_ATLAS, and has worked out lite_covered and lite_puddled (surface_colour.glsl).

#include <litelights:light_post/glint.glsl>
#include <litelights:light_post/ore_glint.glsl>
#include <litelights:weather/puddles.glsl>
#include <litelights:water/surface.glsl>

bool lite_mirrors_as_water(LiteSurface surface) {
#ifndef LITE_TERRAIN_WATER
    return false;
#endif
    return LiteWaterFlags.x != 0 && lite_water(LITE_WATER_REFLECTIONS) && surface.normal.y > 0.3
        && !lite_feature(LITE_FEATURE_CAMERA_UNDERWATER) && lite_is_water_sprite(surface.uv);
}

bool lite_mirrors_as_ice(LiteSurface surface) {
#ifndef LITE_TERRAIN_WATER
    return false;
#endif
    return LiteWaterFlags.x != 0 && lite_water(LITE_WATER_ICE_REFLECTIONS)
        && (surface.material == LITE_MATERIAL_ICE || lite_is_ice_sprite(surface.uv));
}

// How much of the sky's reflection is there already, 0 to 1: as much as Reflection strength says on
// water and ice, all of it where a puddle is.
float lite_mirrored_share(LiteSurface surface) {
    bool mirrors = lite_mirrors_as_water(surface) || lite_mirrors_as_ice(surface);
    return max(mirrors ? clamp(LiteWaterParams.x, 0.0, 1.0) : 0.0, lite_puddled);
}

// The sun as the mirrors show it. texelsPerBlock is the water texture's.
vec3 lite_mirrored_sun(LiteSurface surface, float texelsPerBlock) {
    vec3 direction;
    float reflectance;
    float clouds = 1.0;
    if (lite_mirrors_as_water(surface)) {
        vec3 position = lite_water_surface_position(surface.position, lite_water_axis_normal(surface.normal, 0.3), texelsPerBlock);
        bool realistic = lite_water(LITE_WATER_REALISTIC) || lite_water(LITE_WATER_ENHANCED);
        reflectance = lite_water_mirror(position, realistic, LiteTime.y, vec2(0.0), direction);
        clouds = lite_cloud_shade(surface.position).y;
    } else if (lite_mirrors_as_ice(surface)) {
        reflectance = lite_ice_mirror(surface.position, surface.normal, direction);
    } else if (lite_puddled > 0.0) {
        reflectance = lite_puddle_mirror(surface.position, lite_puddled, direction);
    } else {
        return vec3(0.0);
    }
    return lite_water_sun(direction) * (reflectance * lite_mirror_shade(surface.shadow, surface.facing).a
        * lite_water_sky_visibility(surface.lightCoord) * clouds);
}

// All of the sun that is on a surface already, seen through its alpha.
vec3 lite_shown_sun(LiteSurface surface, float texelsPerBlock, float alpha) {
    vec3 shown = lite_mirrored_sun(surface, texelsPerBlock);
    vec3 glint = vec3(0.0);
#ifdef LITE_TERRAIN_LIGHT
    if (!lite_material_is_emissive(surface.material)) {
        if (lite_feature(LITE_FEATURE_TERRAIN_GLINT) || lite_feature(LITE_FEATURE_UNDERWATER_GLINT)) {
            glint += lite_glint(surface);
        }
        if (lite_feature(LITE_FEATURE_TERRAIN_GLINT)) {
            glint += lite_ore_glint(surface);
        }
    }
#endif
    return shown + glint * alpha;
}

// The texels a block of water has, from the surface's screen derivatives.
float lite_mirror_grid(LiteSurface surface, vec3 dpdx, vec3 dpdy, vec2 duvdx, vec2 duvdy) {
    bool large = lite_water(LITE_WATER_LARGE_WATER) && (!lite_water(LITE_WATER_ENHANCED) || lite_water(LITE_WATER_VANILLA_SPRITES));
    if (large && lite_in_sprite(surface.uv, LiteWaterStillSprite)) {
        return LiteFluidStripLayout.x * float(textureSize(LiteFluidData, 0).x) / LiteWaterParams.z;
    }
    return lite_water_texels_per_block(duvdx, duvdy, dpdx, dpdy, surface.textureTexels);
}

// What is left to add of a reflection of the light in the direction of toLight. The moon has no glint
// and isn't in the mirrors, so all of its is.
vec3 lite_unshown(vec3 highlight, vec3 toLight, LiteSurface surface, float texelsPerBlock, float alpha) {
    // Less than half a step of the screen's colours isn't worth finding out about.
    if (max(highlight.r, max(highlight.g, highlight.b)) < 0.002 || dot(toLight, LiteSunDirection.xyz) < 0.9) {
        return highlight;
    }
    return max(highlight - lite_shown_sun(surface, texelsPerBlock, alpha), vec3(0.0));
}

#endif
