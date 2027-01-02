#ifndef LIGHTWORK_LIGHT_POST_HIGHLIGHTS_GLSL
#define LIGHTWORK_LIGHT_POST_HIGHLIGHTS_GLSL

// What a surface shows of the sun and the sky before Shiny surfaces adds anything: the glint and the
// mirrors of water, ice and puddles. Whatever adds a reflection of the same light asks here first and
// leaves out what is there already, so that a surface is never brighter than the brighter of the two
// makes it. docs/ARCHITECTURE.md, "What shines", has the whole order.
//
// Fragment shaders of near terrain and far water only. The host names its block atlas sampler in
// LIGHTWORK_HOST_BLOCK_ATLAS, and has worked out lightwork_covered and lightwork_puddled (surface_colour.glsl).

#include <lightwork:light_post/glint.glsl>
#include <lightwork:light_post/ore_glint.glsl>
#include <lightwork:weather/puddles.glsl>
#include <lightwork:water/surface.glsl>

bool lightwork_mirrors_as_water(LightworkSurface surface) {
#ifndef LIGHTWORK_TERRAIN_WATER
    return false;
#endif
    return LightworkWaterFlags.x != 0 && lightwork_water(LIGHTWORK_WATER_REFLECTIONS) && surface.normal.y > 0.3
        && !lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER) && lightwork_is_water_sprite(surface.uv);
}

bool lightwork_mirrors_as_ice(LightworkSurface surface) {
#ifndef LIGHTWORK_TERRAIN_WATER
    return false;
#endif
    return LightworkWaterFlags.x != 0 && lightwork_water(LIGHTWORK_WATER_ICE_REFLECTIONS)
        && (surface.material == LIGHTWORK_MATERIAL_ICE || lightwork_is_ice_sprite(surface.uv));
}

// How much of the sky's reflection is there already, 0 to 1: as much as Reflection strength says on
// water and ice, all of it where a puddle is.
float lightwork_mirrored_share(LightworkSurface surface) {
    bool mirrors = lightwork_mirrors_as_water(surface) || lightwork_mirrors_as_ice(surface);
    return max(mirrors ? clamp(LightworkWaterParams.x, 0.0, 1.0) : 0.0, lightwork_puddled);
}

// The sun as the mirrors show it.
vec3 lightwork_mirrored_sun(LightworkSurface surface) {
    vec3 direction;
    float reflectance;
    float clouds = 1.0;
    if (lightwork_mirrors_as_water(surface)) {
        vec3 position = lightwork_water_lock(surface.position, lightwork_water_axis_normal(surface.normal, 0.3));
        bool realistic = lightwork_water(LIGHTWORK_WATER_REALISTIC) || lightwork_water(LIGHTWORK_WATER_ENHANCED);
        reflectance = lightwork_water_mirror(position, realistic, LightworkTime.y, vec2(0.0), direction);
        clouds = lightwork_cloud_shade(surface.position).y;
    } else if (lightwork_mirrors_as_ice(surface)) {
        reflectance = lightwork_ice_mirror(surface.position + lightwork_to_texel_centre(), surface.normal, direction);
    } else if (lightwork_puddled > 0.0) {
        reflectance = lightwork_puddle_mirror(surface.position + lightwork_to_texel_centre(), lightwork_puddled, direction);
    } else {
        return vec3(0.0);
    }
    return lightwork_water_sun(direction) * (reflectance * lightwork_mirror_shade(surface.shadow, surface.facing).a
        * lightwork_water_sky_visibility(surface.lightCoord) * clouds);
}

// All of the sun that is on a surface already, seen through its alpha.
vec3 lightwork_shown_sun(LightworkSurface surface, float alpha) {
    vec3 shown = lightwork_mirrored_sun(surface);
    vec3 glint = vec3(0.0);
#ifdef LIGHTWORK_KEEPS_GLINT
    glint = lightwork_keptGlint;
#elif defined(LIGHTWORK_TERRAIN_LIGHT)
    if (!lightwork_material_is_emissive(surface.material)) {
        if (lightwork_feature(LIGHTWORK_FEATURE_TERRAIN_GLINT) || lightwork_feature(LIGHTWORK_FEATURE_UNDERWATER_GLINT)) {
            glint += lightwork_glint(surface);
        }
        if (lightwork_feature(LIGHTWORK_FEATURE_TERRAIN_GLINT)) {
            glint += lightwork_ore_glint(surface);
        }
    }
#endif
    return shown + glint * alpha;
}

// What is left to add of a reflection of the light in the direction of toLight. The moon has no glint
// and isn't in the mirrors, so all of its is.
vec3 lightwork_unshown(vec3 highlight, vec3 toLight, LightworkSurface surface, float alpha) {
    // Less than half a step of the screen's colours isn't worth finding out about.
    if (max(highlight.r, max(highlight.g, highlight.b)) < 0.002 || dot(toLight, LightworkSunDirection.xyz) < 0.9) {
        return highlight;
    }
    return max(highlight - lightwork_shown_sun(surface, alpha), vec3(0.0));
}

#endif
