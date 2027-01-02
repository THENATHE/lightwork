#ifndef LIGHTWORK_SURFACE_COLOUR_GLSL
#define LIGHTWORK_SURFACE_COLOUR_GLSL

// What near terrain looks like by the time light is added to it: the block's own texture under fallen
// leaves, snow and puddles, and water in the colours and textures Lightwork gives it. The terrain
// shaders call the same functions through their hooks (hooks/vegetation.glsl, hooks/snow.glsl,
// hooks/puddles.glsl, hooks/water.glsl). The host includes pixel_lock.glsl and names its block atlas
// sampler in LIGHTWORK_HOST_BLOCK_ATLAS first.

#include <lightwork:surface.glsl>
#include <lightwork:weather/snow_cover.glsl>
#include <lightwork:vegetation/ground_leaves.glsl>
#include <lightwork:weather/puddles.glsl>

// color: the texture times the vertex colour. position is camera-relative with its derivatives,
// lightCoord the game's own light, 16 a level. Leaves lightwork_covered and lightwork_puddled behind.
void lightwork_surface_colour(inout vec4 color, vec4 vertexColor, vec3 position, vec3 dpdx, vec3 dpdy, vec3 normal, vec2 uv, vec2 lightCoord) {
    vec3 uncovered = color.rgb;
    lightwork_ground_leaves(color, vertexColor, position, normal, lightCoord);
    if (LightworkSnowCover.x > 0.0 || LightworkSnowCover.z > 0.0 || LightworkSnowCover.w > 0.0) {
        lightwork_snow_cover_surface(color, vertexColor, position, normal, lightCoord, lightwork_material(uv));
    }
    lightwork_covered = lightwork_is_covered(uncovered, color.rgb) ? 1.0 : 0.0;

    LightworkPuddle puddle = lightwork_find_puddle(position, normal, LightworkPuddles.x > 0.0 ? lightwork_material(uv) : LIGHTWORK_MATERIAL_DEFAULT, lightCoord, dpdx, dpdy);
    if (puddle.wet > 0.0) {
        float light = lightwork_puddle_light(color.rgb, textureLod(LightworkWaterAtlas, uv, 0.0).rgb);
        // The sky a puddle shows is there already.
        color.rgb = lightwork_puddle_colour(color.rgb, puddle, light, vec3(0.0));
        lightwork_puddled = puddle.sheet;
    }
}

#ifdef LIGHTWORK_SURFACE_COLOUR_WATER
#include <lightwork:water/surface.glsl>

// The same for water, and nothing for anything else. The alpha is how much of the light that falls on
// it stays in the water; the ground below had its own.
void lightwork_water_colour(inout vec4 color, vec4 vertexColor, vec3 position, vec3 dpdx, vec3 dpdy, vec3 normal, vec2 uv, vec2 duvdx, vec2 duvdy) {
    if (LightworkWaterFlags.x == 0 || !lightwork_maybe_fluid_sprite(uv) || !lightwork_is_water_sprite(uv)) {
        return;
    }
    bool enhanced = lightwork_water(LIGHTWORK_WATER_ENHANCED);
    bool realistic = lightwork_water(LIGHTWORK_WATER_REALISTIC) || enhanced;
    vec3 texel = textureGrad(LightworkWaterAtlas, uv, duvdx, duvdy).rgb;
    vec3 mean;
    lightwork_water_texture(texel, mean, position, normal, uv, enhanced, dpdx, dpdy, duvdx, duvdy);

    vec3 light = vec3(lightwork_water_light_level(vertexColor.rgb));
    vec3 hue;
    color.rgb = lightwork_water_body(texel, mean, vertexColor.rgb, light, realistic, enhanced, hue);
    if (normal.y > 0.3 && lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH) && lightwork_scene_copy_valid() && !lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER)) {
        float thickness = lightwork_water_thickness(texelFetch(LightworkScene, ivec2(gl_FragCoord.xy), 0).a, position);
        vec3 pattern = enhanced ? clamp(texel / max(mean, vec3(0.02)), 0.35, 2.2) : vec3(1.0);
        color.rgb = lightwork_water_deep_body(color.rgb, hue, light, pattern, realistic, thickness);
        color.a = lightwork_water_depth_opacity(thickness, color.a, realistic);
    }
}
#endif

#endif
