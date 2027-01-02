#version 460
#extension GL_ARB_separate_shader_objects : require

// Lightwork's own far terrain, shaded as near terrain is: the block atlas's own sprites (mip level
// picked from the screen footprint, so merged faces have no seams), the material texture by atlas
// coordinate, Lightwork's light model on the stored sky and block light, the sun map's shadows
// where it reaches, glowing blocks marked for bloom, and the same air (lightwork_fog).
//
// LIGHTWORK_FAR_WATER is far water, drawn over the scene copied after everything opaque: shaded by the
// near water's own code (lightwork_shade_water), so its colour, depth, see-through, reflections and
// sun glint are the near water's. LIGHTWORK_FAR_LIGHTS is the lights' points, glowing in the dark,
// added on through the same air.

uniform sampler2D FarAtlas;
uniform sampler2D FarLightmap;
#ifdef LIGHTWORK_FAR_WATER
// The water code reads the block atlas through this sampler, as the terrain shaders' own.
#define LIGHTWORK_HOST_BLOCK_ATLAS FarAtlas
// Far water's reflections trace at most 12 steps (the near water's Fine detail takes 40), and
// what they find fades out from the render distance's edge to 256 blocks past it, so the near
// water's reflections of the land carry over the edge and thin out instead of stopping at a line.
// Past that, the sky's reflection is all a ray finds worth the cost.
#define LIGHTWORK_WATER_TRACE_CAP(position) (lightwork_far_trace_fade(position) > 0.0 ? 12 : 0)
#define LIGHTWORK_WATER_TRACE_FADE(position) lightwork_far_trace_fade(position)
// Deep far water shows a deep floor's own colour under it whatever the copy holds: the floor
// meshed there (FarMesher) is a plain one that lies higher in one place than in the next, which shouldn't show.
#define LIGHTWORK_WATER_SCENE_BEHIND(scene, position) lightwork_far_floor_behind(scene, position)
// Far water covers the scene instead of blending over it (lightwork_far_water_cover), so it looks over
// the floor it says lies beneath as the near water looks over its real floor.
#define LIGHTWORK_WATER_COVER_SCENE(alpha, seen, behind, coverage, surface) lightwork_far_water_cover(alpha, seen, behind, coverage, surface)
#endif

#include <minecraft:fog.glsl>
#ifdef LIGHTWORK_FAR_WATER
#include <minecraft:globals.glsl>
#include <minecraft:texture_sampling.glsl>
#endif
#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:lighting.glsl>
#include <lightwork:surface.glsl>
#include <lightwork:hooks/light_post.glsl>
// The far edge fades into vanilla's sky picture with Improved Fog (hooks/sky_fog.glsl, lightwork_far_vanilla_fog).
#define LIGHTWORK_SKY_PICTURE
#include <lightwork:hooks/sky_fog.glsl>
// Vanilla's fog where Lightwork's doesn't replace it (lightwork_far_vanilla_fog).
#include <lightwork:farterrain/far_vanilla_fog.glsl>
#include <lightwork:farterrain/far_land.glsl>
#include <lightwork:smooth_gradients.glsl>
#ifdef LIGHTWORK_FAR_WATER
// The render distance's edge in blocks, where the near water hands over.
float lightwork_far_edge() {
    return float(FarSeamArea.z) * 16.0;
}

float lightwork_far_trace_fade(vec3 position) {
    return 1.0 - smoothstep(lightwork_far_edge(), lightwork_far_edge() + 256.0, length(position.xz));
}

// What lies under far water, as the water code sees through it: the copied scene where it is a
// floor within reach of the light, and the even dark of a deep floor where it is further down the
// ray than that, about fifteen blocks.
// How far under the surface the deep floor stands, and the sky light it gets there, for the air in
// front of it.
const float LIGHTWORK_FAR_DEEP_FLOOR_DEPTH = 16.0;
const float LIGHTWORK_FAR_DEEP_FLOOR_SKY_LIGHT = 64.0 / 240.0;

// A deep floor about as the near terrain draws it: rock, gravel and sand in very little sky light
// (sky light 4, matched against near water's deep floors with Biome and depth colour off, where most
// of the floor shows through).
vec3 lightwork_far_deep_floor() {
    return lightwork_world_light(FarLightmap, vec2(0.0, 64.0), 1.0, 1.0).rgb * 0.55;
}

vec4 lightwork_far_floor_behind(vec4 scene, vec3 position) {
    if (position.y > 0.0) {
        // Seen from under the surface: what lies behind it is the sky or land over the water.
        return scene;
    }
    float surfaceW = 1.0 / gl_FragCoord.w;
    float along = max(scene.a - surfaceW, 0.0) * length(position) / surfaceW;
    vec3 view = normalize(position - lightwork_view_origin());
    float below = along * abs(view.y);
    float deep = smoothstep(14.0, 18.0, below);
    if (deep <= 0.0) {
        return scene;
    }
    // In the copy every floor carries the air between it and the camera; the deep floor that stands
    // in for a missing one gets the same, at that depth and in its light (defaults131).
    vec3 floorColour = lightwork_far_deep_floor();
    if (lightwork_fog_replaces_vanilla() && lightwork_feature(LIGHTWORK_FEATURE_HAZE)) {
        vec3 floorPosition = position + view * (LIGHTWORK_FAR_DEEP_FLOOR_DEPTH / max(abs(view.y), 0.05));
        vec4 air = lightwork_air(floorPosition, LIGHTWORK_FAR_DEEP_FLOOR_SKY_LIGHT);
        floorColour = mix(floorColour, air.rgb, air.a);
    }
    return vec4(mix(scene.rgb, floorColour, deep), scene.a);
}

vec4 lightwork_far_water_cover(float alpha, vec3 seen, vec3 behind, float coverage, LightworkSurface surface);
#include <lightwork:water/surface.glsl>
#include <lightwork:farterrain/far_shine.glsl>

// Far water's colour, drawn over the scene with no blend (defaults131). The near water blends over
// what really lies behind it and the air is laid over the result afterwards, so the share of the
// floor its alpha lets through keeps the air at the floor's own distance instead of taking the
// surface's. Behind far water what really lies there is often not a floor (the copy holds the sky
// or land far beyond where no floor is meshed), and that share came out paler than the near water's
// at the render distance's edge. Here the floor it sees (lightwork_far_floor_behind) takes that share,
// worked out with the near water's own alpha over it (Improved Transparency's coverage, else the
// blend's) and the air at the surface, so the lightwork_fog laid over it afterwards gives what the near
// water shows over the same floor.
vec4 lightwork_far_water_cover(float alpha, vec3 seen, vec3 behind, float coverage, LightworkSurface surface) {
    if (!lightwork_fog_replaces_vanilla() || !lightwork_feature(LIGHTWORK_FEATURE_HAZE)) {
        return vec4(seen, 1.0);
    }
    float nearAlpha = coverage;
    if (!lightwork_feature(LIGHTWORK_FEATURE_IMPROVED_TRANSPARENCY)) {
        vec4 blended = vec4(seen, alpha);
        lightwork_water_blend_over_scene(blended, seen, behind);
        nearAlpha = blended.a;
    }
    vec4 air = lightwork_air(surface.position, clamp(surface.lightCoord.y / 240.0, 0.0, 1.0));
    vec3 covered = seen + (1.0 - nearAlpha) * air.a * (behind - air.rgb) / max(1.0 - air.a, 0.05);
    return vec4(clamp(covered, 0.0, 1.0), 1.0);
}

// Far ice over water, matching the near ice (water/surface.glsl, lightwork_shade_ice): the ice's own
// texture at its own opacity over the water's colour, then the near ice's reflection of the sky,
// the sun and, near the render distance, the land, traced as far water traces it (at most its
// steps, fading out with distance, none past). Ice reflections off, the ice and the water alone.
vec4 lightwork_far_ice(vec4 iceTexel, vec3 waterTint, vec3 light, LightworkSurface surface) {
    vec4 color = vec4(mix(waterTint * LIGHTWORK_FAR_ICE_WATER, iceTexel.rgb, iceTexel.a) * light, 1.0);
    if (!lightwork_world_pass() || LightworkWaterFlags.x == 0 || !lightwork_water(LIGHTWORK_WATER_ICE_REFLECTIONS)) {
        return color;
    }
    vec3 view = normalize(surface.position - lightwork_view_origin());
    float facing = clamp(dot(-view, surface.normal), 0.0, 1.0);
    float fresnel = 0.04 + 0.96 * pow(1.0 - facing, 5.0);
    vec3 direction = reflect(view, surface.normal);
    direction.y = max(direction.y, 0.02);
    direction = normalize(direction);
    vec4 shade = lightwork_mirror_shade(surface.shadow, surface.facing);
    int steps = LIGHTWORK_WATER_TRACE_CAP(surface.position);
#ifdef LIGHTWORK_REFLECTIONS
    vec3 world = lightwork_reflected_world(surface.position, surface.normal, direction, shade, lightwork_water_sky_visibility(surface.lightCoord),
        lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER) ? 0.0 : LIGHTWORK_WATER_TRACE_FADE(surface.position), min(lightwork_mirror_steps(), steps * 4));
    color.rgb = mix(color.rgb, world, clamp(fresnel * LightworkWaterParams.x, 0.0, 1.0));
    return color;
#endif
    vec3 reflection = lightwork_water_shaded_sky(direction, shade) * lightwork_water_sky_visibility(surface.lightCoord);
    color.rgb = mix(color.rgb, reflection, clamp(fresnel * LightworkWaterParams.x * 0.8, 0.0, 1.0));
    return color;
}
#endif

#ifdef LIGHTWORK_FAR_SEAM
uniform sampler2D FarSeam;
#endif
#ifdef LIGHTWORK_FAR_SNOW
#include <lightwork:farterrain/far_snow.glsl>
#endif

layout(location = 0) in vec3 cameraRelative;
layout(location = 1) in vec2 blockUv;
layout(location = 2) flat in ivec4 sprite;
layout(location = 3) flat in vec4 tint;
layout(location = 4) flat in vec2 lightCoord;
layout(location = 5) flat in int face;
layout(location = 6) flat in vec2 fade;
layout(location = 7) flat in int waterDepthClass;

layout(location = 0) out vec4 fragColor;

#ifdef LIGHTWORK_FAR_SEAM
// A 4 x 4 ordered dither: a steady screen-door that TAA smooths.
const float LIGHTWORK_FAR_DITHER[16] = float[](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);

float lightwork_far_dither() {
    ivec2 pixel = ivec2(gl_FragCoord.xy) & 3;
    return (LIGHTWORK_FAR_DITHER[(pixel.y << 2) | pixel.x] + 0.5) / 16.0;
}

// Where the near terrain has drawn a chunk, far terrain fades out of it over half a second,
// dithered, and is gone once it has (SeamCoverage). Far water reads the mask's water channel,
// which follows the near water's surface alone.
bool lightwork_far_covered_at(vec3 position, bool water) {
    ivec3 block = ivec3(floor(lightwork_block_local(position))) + LightworkCameraBlock.xyz;
    ivec2 chunk = block.xz >> 4;
    ivec2 offset = chunk - FarSeamArea.xy;
    if (abs(offset.x) > FarSeamArea.z || abs(offset.y) > FarSeamArea.z) {
        return false;
    }
    vec4 mask = texelFetch(FarSeam, chunk & 255, 0);
    float covered = water ? mask.g : mask.r;
    if (covered <= 0.0) {
        return false;
    }
    return covered >= lightwork_far_dither();
}

bool lightwork_far_hidden_by_near(vec3 normal) {
    #ifdef LIGHTWORK_FAR_WATER
    return lightwork_far_covered_at(cameraRelative - normal * 0.01, true);
    #else
    // Far ice's sides go with far water's top (FLAG_ICE): by the water's channel, and also where
    // they face into a chunk whose ice the near terrain draws. Far land stays a ring of chunks
    // longer than far water does (FarLandSession.nearCover), and there an ice side at a chunk's or
    // a tile's edge showed through the near ice as a pale line. Its top in this pass keeps the
    // land's channel: in that ring it lies under the near ice, as far ice always did, and hides
    // what lies under it (the near water's sides at the edge of the near terrain showed as a thin
    // line from high up, far-122).
    bool ice = (int(tint.a) & LIGHTWORK_FAR_FLAG_ICE) != 0;
    bool iceSide = ice && normal.y < 0.5;
    if (lightwork_far_covered_at(cameraRelative - normal * 0.01, iceSide)) {
        return true;
    }
    return iceSide && normal.y == 0.0 && lightwork_far_covered_at(cameraRelative + normal * 0.01, true);
    #endif
}

// A level swap: the new tile draws the pixels under the fade's progress, the one it replaces the
// rest, so together they cover the ground once.
bool lightwork_far_faded(vec2 fade) {
    if (fade.x < 0.5) {
        return false;
    }
    bool fadingIn = fade.x < 1.5;
    return fadingIn ? lightwork_far_dither() >= fade.y : lightwork_far_dither() < fade.y;
}
#endif

#ifdef LIGHTWORK_FAR_WATER
// Vanilla's sampleNearest and sampleRGSS (texture_sampling.glsl), given the derivatives: a merged
// face's coordinate wraps at every block, so the shader's own derivatives of it would jump there.
vec4 lightwork_far_sample_like_near(vec2 uv, vec2 du, vec2 dv, vec2 pixelSize) {
    vec2 texelScreenSize = sqrt(du * du + dv * dv);
    vec4 nearest = sampleNearest(FarAtlas, uv, pixelSize, du, dv, texelScreenSize);
    if (UseRgss != 1) {
        return nearest;
    }
    float maxTexelSize = max(texelScreenSize.x, texelScreenSize.y);
    float minPixelSize = min(pixelSize.x, pixelSize.y);
    float blendFactor = smoothstep(minPixelSize, minPixelSize * 2.0, maxTexelSize);
    // No rotated-grid reads where they would be blended in by nothing (from Vectors 1.6.0, MIT;
    // CREDITS.md). Far water is seldom that close, so this mostly helps just past the render distance.
    if (blendFactor <= 0.0) {
        return nearest;
    }
    float effectiveDerivative = sqrt(min(length(du), length(dv)) * max(length(du), length(dv)));
    float mipLevelExact = max(0.0, log2(effectiveDerivative / minPixelSize));
    float mipLevelLow = floor(mipLevelExact);
    const vec2 offsets[4] = vec2[](vec2(0.125, 0.375), vec2(-0.125, -0.375), vec2(0.375, -0.125), vec2(-0.375, 0.125));
    vec4 low = vec4(0.0);
    vec4 high = vec4(0.0);
    for (int i = 0; i < 4; ++i) {
        vec2 sampleUv = uv + offsets[i] * pixelSize;
        low += textureLod(FarAtlas, sampleUv, mipLevelLow);
        high += textureLod(FarAtlas, sampleUv, mipLevelLow + 1.0);
    }
    return mix(nearest, mix(low, high, fract(mipLevelExact)) * 0.25, blendFactor);
}
#endif

#ifdef LIGHTWORK_FAR_WATER_PLAIN
// The depth each water top face's class stands for, in blocks (FarQuad.WATER_DEPTHS); class 0, a
// face with none given, is deep.
const float LIGHTWORK_FAR_WATER_DEPTHS[16] = float[](64.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0, 12.0, 16.0, 20.0, 24.0, 32.0, 48.0, 64.0);
// The water under this face, in blocks; none seen from under the surface, where the sky or the land over
// the water lies behind it.
float lightwork_far_depth_under() {
    return cameraRelative.y > 0.0 ? 0.0 : LIGHTWORK_FAR_WATER_DEPTHS[waterDepthClass];
}
// Past the render distance's edge the near water's own look eases into the Plain one over this
// many blocks, so the hand-over has no line.
const float LIGHTWORK_FAR_PLAIN_EASE = 96.0;

// Far water's Plain look (FarLandSettings.WaterLook): the near water's colour under the player's
// Water colours and depth colour, worked out from the face's depth along the view instead of the
// scene copy, laid over the far land under it by the blend; and the sky and sun reflected off a
// level surface with the near water's Fresnel and strength, nothing traced. tintLight is the
// water's tint times its light, alpha the sprite's own. Returns the colour premultiplied by its
// coverage, and the coverage.
vec4 lightwork_far_plain_water(vec3 tintLight, float alpha, LightworkSurface surface, float depth) {
    bool enhanced = lightwork_water(LIGHTWORK_WATER_ENHANCED);
    bool realistic = lightwork_water(LIGHTWORK_WATER_REALISTIC) || enhanced;
    bool large = lightwork_water(LIGHTWORK_WATER_LARGE_WATER) && (!enhanced || lightwork_water(LIGHTWORK_WATER_VANILLA_SPRITES));
    vec3 mean = large ? LightworkWaterSpriteMeans[5].rgb : LightworkWaterSpriteMeans[0].rgb;
    // The clouds' shade, as the near water takes it (water/surface.glsl).
    vec2 cloudShade = lightwork_cloud_shade(surface.position);
    vec3 light = vec3(lightwork_water_light_level(tintLight)) * cloudShade.x;
    vec3 hue;
    // The texture's own average texel: the colour the near water's pattern evens out to far away.
    vec3 body = lightwork_water_body(mean, mean, tintLight, light, realistic, enhanced, hue);
    vec3 view = normalize(surface.position - lightwork_view_origin());
    float opacity = alpha;
    if (lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH)) {
        // The water a ray crosses to reach a level floor this deep.
        float thickness = min(depth / max(abs(view.y), 0.05), 64.0);
        float deep = lightwork_water_deepness(thickness, realistic);
        if (realistic) {
            body = mix(body, (hue * vec3(0.16, 0.30, 0.45) + vec3(0.0, 0.015, 0.03)) * light, deep);
        } else {
            body *= mix(1.0, 0.55, deep);
        }
        opacity = lightwork_water_depth_opacity(thickness, alpha, realistic);
    }
    // Over a deep floor the water covers the blend's share with a deep floor's even dark, as the Full
    // look does (lightwork_far_floor_behind).
    float floorMissing = smoothstep(10.0, 16.0, depth);
    float reflectance = 0.0;
    vec3 reflection = vec3(0.0);
    if (lightwork_water(LIGHTWORK_WATER_REFLECTIONS) && !lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER)) {
        vec3 direction = reflect(view, vec3(0.0, 1.0, 0.0));
        direction.y = max(direction.y, 0.02);
        direction = normalize(direction);
        float fresnel = 0.02 + 0.98 * pow(1.0 - clamp(-view.y, 0.0, 1.0), 5.0);
        reflectance = min(fresnel * LightworkWaterParams.x * (realistic ? 0.8 : 0.5), realistic ? 0.7 : 0.4);
        vec4 shade = lightwork_mirror_shade(surface.shadow, surface.facing) * vec4(1.0, 1.0, 1.0, cloudShade.y);
#ifdef LIGHTWORK_REFLECTIONS
        reflectance = clamp(fresnel * LightworkWaterParams.x, 0.0, 1.0) * (realistic ? 1.0 : 0.75);
        reflection = lightwork_reflected_world(surface.position, vec3(0.0, 1.0, 0.0), direction, shade, lightwork_water_sky_visibility(surface.lightCoord),
            0.0, 0);
#else
        reflection = lightwork_water_shaded_sky(direction, shade) * lightwork_water_sky_visibility(surface.lightCoord);
#endif
        if (!realistic) {
            reflection *= mix(vec3(1.0), hue / max(max(hue.r, hue.g), max(hue.b, 0.05)), 0.35);
        }
    }
    // Over the land beneath: body by its opacity, then the reflection over both.
    vec3 premultiplied = (body * opacity + lightwork_far_deep_floor() * (1.0 - opacity) * floorMissing) * (1.0 - reflectance)
        + reflection * reflectance;
    float covered = mix(opacity, 1.0, floorMissing);
    return vec4(premultiplied, 1.0 - (1.0 - covered) * (1.0 - reflectance));
}
#endif

#ifdef LIGHTWORK_FAR_WATER_PLAIN
// Far water in the Plain look alone: lit by the stored light (no sun map past the hand-over), the
// sprite's average alpha, the Plain colour, then the light-post surface hook and the air.
void lightwork_far_plain_only(vec3 normal) {
    int lastLevel = int(FarParams.y);
    vec2 atlasSize = vec2(textureSize(FarAtlas, 0));
    vec2 centreUv = (vec2(sprite.xy) + vec2(sprite.zw) * 0.5) / atlasSize;
    LightworkSurface surface;
    surface.position = cameraRelative;
    surface.normal = normal;
    surface.uv = centreUv;
    surface.textureTexels = atlasSize;
    surface.lightCoord = lightCoord;
    surface.material = lightwork_material(centreUv);
    surface.kind = LIGHTWORK_SURFACE_TERRAIN;
    surface.facing = lightwork_light_facing(normal);
    surface.shadow = 1.0;
    vec4 worldLight = lightwork_world_light(FarLightmap, lightCoord, surface.shadow, surface.facing);
    float alpha = texelFetch(FarAtlas, sprite.xy >> lastLevel, lastLevel).a;
    vec4 plain = lightwork_far_plain_water(tint.rgb * worldLight.rgb, alpha, surface, lightwork_far_depth_under());
    vec4 color = vec4(plain.rgb / max(plain.a, 1.0e-4), plain.a);
    lightwork_light_surface(color, surface);
    lightwork_far_shine(color, surface, LIGHTWORK_SHINE_WATER);
    if (!lightwork_fog(color, surface, FogColor)) {
        color = lightwork_far_vanilla_fog(color, cameraRelative);
    }
    fragColor = vec4(lightwork_smooth_gradient(color.rgb), color.a);
}
#endif

#ifdef LIGHTWORK_FAR_LIGHTS
// A light's glow: soft from its centre out, as strong as its lights together, only in the dark,
// and hazed by the air between as the land is (the air's own colour taken back out, since the
// glow is what it brings to the scene). The falloff, (1 - r^2)^3, is close to a bell curve: no flat
// bright middle and no edge, fading out over the whole disc. Points blend by their maximum
// (FarLandPass.LIGHTS), so many lights close together glow as brightly as the brightest of them,
// never adding up to a white blotch.
void lightwork_far_light() {
    float spread = dot(blockUv, blockUv);
    if (spread >= 1.0) {
        discard;
    }
    bool skyless = LightworkCameraBlock.w == LIGHTWORK_DIMENSION_NETHER || LightworkCameraBlock.w == LIGHTWORK_DIMENSION_END;
    float dark = skyless ? 1.0 : 1.0 - LightworkSunColor.a;
    float inside = 1.0 - spread;
    float falloff = inside * inside * inside * LIGHTWORK_FAR_LIGHT_PEAK;
    vec4 glow = vec4(tint.rgb * falloff * tint.a * dark, 1.0);
    vec4 none = vec4(0.0, 0.0, 0.0, 1.0);
    LightworkSurface surface;
    surface.position = cameraRelative;
    surface.normal = vec3(0.0, 1.0, 0.0);
    surface.uv = vec2(0.0);
    surface.textureTexels = vec2(1.0);
    surface.lightCoord = vec2(0.0, 240.0);
    surface.material = 0;
    surface.kind = LIGHTWORK_SURFACE_TERRAIN;
    surface.facing = 1.0;
    surface.shadow = 1.0;
    if (!lightwork_fog(glow, surface, FogColor) || !lightwork_fog(none, surface, FogColor)) {
        glow = lightwork_far_vanilla_fog(vec4(tint.rgb * falloff * tint.a * dark, 1.0), cameraRelative);
        none = lightwork_far_vanilla_fog(vec4(0.0, 0.0, 0.0, 1.0), cameraRelative);
    }
    fragColor = vec4(max(glow.rgb - none.rgb, vec3(0.0)), 0.0);
}
#endif

void main() {
    vec3 normal = lightwork_far_normal(face);
    #ifdef LIGHTWORK_FAR_SEAM
    if (lightwork_far_hidden_by_near(normal) || lightwork_far_faded(fade)) {
        discard;
    }
    #endif
    #ifdef LIGHTWORK_FAR_LIGHTS
    lightwork_far_light();
    return;
    #endif
    #ifdef LIGHTWORK_FAR_WATER_PLAIN
    // Past the hand-over the Plain look needs none of the sampling, material, shadow or near
    // water's code below: the cheap path is what makes it cheaper.
    if (lightwork_world_pass() && LightworkWaterFlags.x != 0
        && length(cameraRelative.xz) >= lightwork_far_edge() + LIGHTWORK_FAR_PLAIN_EASE) {
        lightwork_far_plain_only(normal);
        return;
    }
    #endif

    // The sprite repeats once per block across a merged face. The mip level comes from how many of
    // the sprite's texels one pixel spans, taken from the unwrapped coordinate, so the wrap at
    // each block's edge never picks a wrong level.
    vec2 spriteSize = vec2(sprite.zw);
    vec2 texels = blockUv * spriteSize;
    vec2 texelsDx = dFdx(texels);
    vec2 texelsDy = dFdy(texels);
    vec2 footprint = max(abs(texelsDx), abs(texelsDy));
    float rho = max(max(footprint.x, footprint.y), 1.0e-4);
    int lastLevel = int(FarParams.y);
    int level = clamp(int(floor(log2(rho) + 0.25)), 0, lastLevel);
    ivec2 within = clamp(ivec2(fract(blockUv) * spriteSize), ivec2(0), sprite.zw - 1);
    ivec2 atlasTexel = sprite.xy + within;
    vec2 atlasSize = vec2(textureSize(FarAtlas, 0));
    int flags = int(tint.a);
    #ifdef LIGHTWORK_FAR_WATER
    // Sampled as the near terrain samples it (vanilla's texture_sampling.glsl, nearest texel or RGSS
    // by the Texture filtering setting), with the footprint of the unwrapped coordinate. The water
    // code splits the colour back into the texture and its tint times light by a plainly filtered
    // sample, and what differs between the two is the near water's fine grain, which far water
    // now carries on.
    vec2 atlasUv = (vec2(sprite.xy) + fract(blockUv) * spriteSize) / atlasSize;
    vec2 duvdx = texelsDx / atlasSize;
    vec2 duvdy = texelsDy / atlasSize;
    lightwork_find_texel(atlasUv * atlasSize, texelsDx, texelsDy, dFdx(cameraRelative), dFdy(cameraRelative));
    vec4 sampled = lightwork_far_sample_like_near(atlasUv, duvdx, duvdy, 1.0 / atlasSize);
    vec4 color = vec4(sampled.rgb * tint.rgb, sampled.a);
    #else
    // From the unwrapped coordinate: the sprite's own jumps where it starts over at each block.
    lightwork_find_texel(vec2(sprite.xy) + fract(blockUv) * spriteSize, texelsDx, texelsDy, dFdx(cameraRelative), dFdy(cameraRelative));
    vec4 color = texelFetch(FarAtlas, atlasTexel >> level, level);
    #ifdef LIGHTWORK_FAR_CARDS
    // A plant's card shows its sprite's own shape. Its coarser mip levels hold how much of each
    // texel is covered, so the card thins out with distance through the dither (TAA smooths it)
    // instead of vanishing where the cover drops under a half. Their colour is already the
    // covered part's (the atlas's mips aren't premultiplied), so it is taken as it is.
    if (color.a < lightwork_far_dither()) {
        discard;
    }
    #else
    if ((flags & LIGHTWORK_FAR_FLAG_CUTOUT) != 0 && color.a < 0.5) {
        // A gap in leaves or glass: the sprite's mean colour, darker, as the inside of a canopy reads.
        vec4 mean = texelFetch(FarAtlas, sprite.xy >> lastLevel, lastLevel);
        color.rgb = mean.rgb / max(mean.a, 0.25) * 0.62;
    }
    #endif
    // An ice top in the ring where the near terrain already draws its water and ice
    // (lightwork_far_hidden_by_near): the near ice lies over it, so it shows only the water under the
    // ice, as the near water does beneath the near ice. Drawn as ice, the ring's near ice was seen
    // over pale ice and stood out lighter than the near ice inside it (defaults131).
    bool underNearIce = false;
    #ifdef LIGHTWORK_FAR_SEAM
    underNearIce = (flags & LIGHTWORK_FAR_FLAG_ICE) != 0 && normal.y > 0.5 && lightwork_far_covered_at(cameraRelative - normal * 0.01, true);
    #endif
    if (underNearIce) {
        color = vec4(tint.rgb * LIGHTWORK_FAR_ICE_WATER * lightwork_far_face_shade(face), 1.0);
    } else if ((flags & LIGHTWORK_FAR_FLAG_ICE) != 0) {
        // An ice side, over the water's colour as the ice's top is (lightwork_far_ice), so a step in far
        // ice, or where it meets the near ice, doesn't stand out paler than the ice around it.
        color = vec4(mix(tint.rgb * LIGHTWORK_FAR_ICE_WATER, color.rgb, color.a) * lightwork_far_face_shade(face), 1.0);
    } else {
        color = vec4(color.rgb * tint.rgb * lightwork_far_face_shade(face), 1.0);
    }
    vec2 atlasUv = (vec2(atlasTexel) + 0.5) / atlasSize;
    #ifdef LIGHTWORK_FAR_SNOW
    if (lightwork_world_pass()) {
        vec3 inside = lightwork_block_local(cameraRelative - normal * 0.01);
        ivec3 block = ivec3(floor(inside)) + LightworkCameraBlock.xyz;
        float worldY = float(LightworkCameraBlock.y) + lightwork_block_local(cameraRelative).y;
        lightwork_far_land_snow(color, worldY, block, normal, lightwork_material(atlasUv), face >= LIGHTWORK_FAR_CARD, lightwork_far_face_shade(face));
        if ((flags & LIGHTWORK_FAR_FLAG_SNOWED) != 0 && normal.y > 0.5 && lightwork_far_snow_layers(block.xz, worldY) < 0) {
            // Where far snow doesn't know the column the snow seen stays (far_land.vsh raises the
            // top by it), so the top keeps its seen layer's white as without far snow.
            color.rgb = mix(color.rgb, LIGHTWORK_FAR_SNOW_WHITE * lightwork_far_face_shade(face), LIGHTWORK_FAR_SNOW_ONE_LAYER);
        }
    }
    #else
    if ((flags & LIGHTWORK_FAR_FLAG_SNOWED) != 0 && normal.y > 0.5) {
        // A stair's, slab's or wall's tops among the snow the land was seen with: its layer of snow.
        color.rgb = mix(color.rgb, LIGHTWORK_FAR_SNOW_WHITE * lightwork_far_face_shade(face), LIGHTWORK_FAR_SNOW_ONE_LAYER);
    }
    #endif
    #endif

    LightworkSurface surface;
    surface.position = cameraRelative;
    surface.normal = normal;
    surface.uv = atlasUv;
    surface.textureTexels = atlasSize;
    surface.lightCoord = lightCoord;
    surface.material = lightwork_material(atlasUv);
    surface.kind = LIGHTWORK_SURFACE_TERRAIN;
    surface.facing = lightwork_material_is_foliage(surface.material) ? 1.0 : lightwork_light_facing(normal);
    // Past the shadow distance the sun map's shadows have faded out to nothing (lightwork_sun_shadow ends
    // in a full fade there), and most far land lies past it: its texel fetches are left out
    // (far-perf-120). Far shadows fall on it after, in their own pass.
    vec3 shadowPosition = lightwork_locked(LIGHTWORK_LOCK_SHADOWS) ? cameraRelative + lightwork_to_texel_centre() : cameraRelative;
    surface.shadow = lightwork_world_pass() && length(cameraRelative.xz) < LightworkShadowParams.w ? lightwork_sun_shadow(shadowPosition, normal) : 1.0;

    vec4 worldLight = lightwork_world_light(FarLightmap, lightCoord, surface.shadow, surface.facing);
    vec3 albedo = color.rgb;
    color *= worldLight;
    color.rgb = lightwork_add_sun_in_first_draw(color.rgb, albedo, normal, lightCoord.y, surface.shadow, surface.facing, LIGHTWORK_SUN_ON_LAND, 1.0);
    #ifdef LIGHTWORK_FAR_WATER
    if ((flags & LIGHTWORK_FAR_FLAG_ICE) != 0) {
        surface.material = LIGHTWORK_MATERIAL_ICE;
        color = lightwork_far_ice(sampled, tint.rgb, worldLight.rgb, surface);
        if (lightwork_world_pass()) {
            lightwork_light_surface(color, surface);
            lightwork_far_shine(color, surface, LIGHTWORK_SHINE_ICE);
        }
        if (!lightwork_fog(color, surface, FogColor)) {
            color = lightwork_far_vanilla_fog(color, cameraRelative);
        }
        fragColor = vec4(lightwork_smooth_gradient(color.rgb), color.a);
        return;
    }
    vec3 dpdx = dFdx(cameraRelative);
    vec3 dpdy = dFdy(cameraRelative);
    #ifdef LIGHTWORK_TERRAIN_WATER
    if (lightwork_world_pass() && LightworkWaterFlags.x != 0) {
        #ifdef LIGHTWORK_FAR_WATER_PLAIN
        // The near water's look where it hands over, easing into the Plain one past the edge. Both
        // are blended over the scene by their alpha, so they mix as premultiplied colours.
        float nearLook = 1.0 - smoothstep(lightwork_far_edge(), lightwork_far_edge() + LIGHTWORK_FAR_PLAIN_EASE, length(cameraRelative.xz));
        vec4 plain = lightwork_far_plain_water(tint.rgb * worldLight.rgb, color.a, surface, lightwork_far_depth_under());
        if (nearLook > 0.0) {
            vec4 full = color;
            lightwork_shade_water(full, surface, dpdx, dpdy, duvdx, duvdy);
            plain = mix(plain, vec4(full.rgb * full.a, full.a), nearLook);
        }
        color = vec4(plain.rgb / max(plain.a, 1.0e-4), plain.a);
        #else
        lightwork_shade_water(color, surface, dpdx, dpdy, duvdx, duvdy);
        #endif
    }
    #endif
    #else
    color.a = 1.0;
    #endif
    if (lightwork_world_pass()) {
        lightwork_light_surface(color, surface);
        #ifdef LIGHTWORK_FAR_WATER
        lightwork_far_shine(color, surface, LIGHTWORK_SHINE_WATER);
        #endif
    }
    if (!lightwork_fog(color, surface, FogColor)) {
        color = lightwork_far_vanilla_fog(color, cameraRelative);
    }
    fragColor = vec4(lightwork_smooth_gradient(color.rgb), color.a);
}
