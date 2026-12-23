#ifndef LITELIGHTS_SURFACE_COLOUR_GLSL
#define LITELIGHTS_SURFACE_COLOUR_GLSL

// What near terrain looks like by the time light is added to it: the block's own texture under fallen
// leaves, snow and puddles, and water in the colours and textures LiteLights gives it. The terrain
// shaders call the same functions through their hooks (hooks/vegetation.glsl, hooks/snow.glsl,
// hooks/puddles.glsl, hooks/water.glsl). The host includes pixel_lock.glsl and names its block atlas
// sampler in LITE_HOST_BLOCK_ATLAS first.

#include <litelights:surface.glsl>
#include <litelights:weather/snow_cover.glsl>
#include <litelights:vegetation/ground_leaves.glsl>
#include <litelights:weather/puddles.glsl>

// color: the texture times the vertex colour. position is camera-relative with its derivatives,
// lightCoord the game's own light, 16 a level. Leaves lite_covered and lite_puddled behind.
void lite_surface_colour(inout vec4 color, vec4 vertexColor, vec3 position, vec3 dpdx, vec3 dpdy, vec3 normal, vec2 uv, vec2 lightCoord) {
    vec3 uncovered = color.rgb;
    lite_ground_leaves(color, vertexColor, position, normal, lightCoord);
    if (LiteSnowCover.x > 0.0 || LiteSnowCover.z > 0.0 || LiteSnowCover.w > 0.0) {
        lite_snow_cover_surface(color, vertexColor, position, normal, lightCoord, lite_material(uv));
    }
    lite_covered = lite_is_covered(uncovered, color.rgb) ? 1.0 : 0.0;

    LitePuddle puddle = lite_find_puddle(position, normal, LitePuddles.x > 0.0 ? lite_material(uv) : LITE_MATERIAL_DEFAULT, lightCoord, dpdx, dpdy);
    if (puddle.wet > 0.0) {
        float light = lite_puddle_light(color.rgb, textureLod(LiteWaterAtlas, uv, 0.0).rgb);
        // The sky a puddle shows is there already.
        color.rgb = lite_puddle_colour(color.rgb, puddle, light, vec3(0.0));
        lite_puddled = puddle.sheet;
    }
}

#ifdef LITE_SURFACE_COLOUR_WATER
#include <litelights:water/surface.glsl>

// The same for water, and nothing for anything else. The alpha is how much of the light that falls on
// it stays in the water; the ground below had its own.
void lite_water_colour(inout vec4 color, vec4 vertexColor, vec3 position, vec3 dpdx, vec3 dpdy, vec3 normal, vec2 uv, vec2 duvdx, vec2 duvdy) {
    if (LiteWaterFlags.x == 0 || !lite_maybe_fluid_sprite(uv) || !lite_is_water_sprite(uv)) {
        return;
    }
    bool enhanced = lite_water(LITE_WATER_ENHANCED);
    bool realistic = lite_water(LITE_WATER_REALISTIC) || enhanced;
    vec3 texel = textureGrad(LiteWaterAtlas, uv, duvdx, duvdy).rgb;
    vec3 mean;
    float texelsPerBlock;
    lite_water_texture(texel, mean, texelsPerBlock, position, normal, uv, enhanced, dpdx, dpdy, duvdx, duvdy);

    vec3 light = vec3(lite_water_light_level(vertexColor.rgb));
    vec3 hue;
    color.rgb = lite_water_body(texel, mean, vertexColor.rgb, light, realistic, enhanced, hue);
    if (normal.y > 0.3 && lite_water(LITE_WATER_BIOME_DEPTH) && lite_scene_copy_valid() && !lite_feature(LITE_FEATURE_CAMERA_UNDERWATER)) {
        float thickness = lite_water_thickness(texelFetch(LiteScene, ivec2(gl_FragCoord.xy), 0).a, position);
        vec3 pattern = enhanced ? clamp(texel / max(mean, vec3(0.02)), 0.35, 2.2) : vec3(1.0);
        color.rgb = lite_water_deep_body(color.rgb, hue, light, pattern, realistic, thickness);
        color.a = lite_water_depth_opacity(thickness, color.a, realistic);
    }
}
#endif

#endif
