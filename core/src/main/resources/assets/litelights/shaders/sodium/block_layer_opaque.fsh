#version 460 core
// Ray traced light is read by its address in memory. Extensions have to come before anything else,
// and only devices with ray tracing can compile these.
#if defined(TRACED_LIGHT) || defined(LITE_TRACED_SUN) || defined(LITE_REFLECTIONS_TRACED)
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif
#if defined(LITE_TRACED_SUN) || defined(LITE_REFLECTIONS_TRACED)
#extension GL_EXT_ray_query : require
#endif
#extension GL_EXT_fragment_shading_rate : enable

#include <sodium:globals.glsl>
#include <sodium:fog.glsl>
#include <sodium:chunk_material.glsl>
#include <minecraft:oit.glsl>
#include <litelights:terrain_parts.glsl>
#ifdef LITE_TERRAIN_LITELIGHTS
#include <litelights:frame.glsl>
#include <litelights:material.glsl>
#include <litelights:shadow.glsl>
#include <litelights:lighting.glsl>
#include <litelights:corner_shade.glsl>
#include <litelights:shading_rate.glsl>
#include <litelights:shading_rate_place.glsl>
#endif
// The water hook reads the block atlas through this shader's own sampler rather than binding the
// atlas a second time.
uniform sampler2D u_BlockTex;
#ifdef LITE_TERRAIN_LITELIGHTS
#define LITE_HOST_BLOCK_ATLAS u_BlockTex
#ifdef LITE_REFLECTIONS_TRACED
uniform sampler2D u_LightTex;
#define LITE_HOST_LIGHTMAP u_LightTex
#endif
// The far edge fades into vanilla's sky picture with Improved Fog (hooks/sky_fog.glsl).
#define LITE_SKY_PICTURE
#include <litelights:hooks.glsl>
#include <litelights:hooks/turned_shadow.glsl>
#include <litelights:smooth_gradients.glsl>
#else
#include <litelights:lightmap.glsl>
#include <vibrancy:pixel_alignment.glsl>
#endif
#include <litelights:hooks/ambient.glsl>
#include <litelights:hooks/relief.glsl>
#ifdef LITE_TERRAIN_SHADOWS
#include <litelights:hooks/sun_surface.glsl>
#endif

layout(location = 0) in vec4 lite_vertexColor;
layout(location = 1) in vec2 lite_atlasUv;
#ifdef USE_FOG
layout(location = 2) in vec2 lite_fogDistance;
#endif
layout(location = 3) in float lite_fadeIn;
layout(location = 4) in vec3 lite_cameraRelative;
layout(location = 5) in vec2 lite_lightCoord;
#ifdef LITE_TERRAIN_FOG
layout(location = 6) in float lite_mistWisps;
#endif
#ifdef LITE_TERRAIN_SWAY
layout(location = 7) in vec3 lite_stillPosition;
#else
#define lite_stillPosition lite_cameraRelative
#endif

#if !defined(OIT_ALPHA_ONLY) && !defined(LITE_HOST_LIGHTMAP)
uniform sampler2D u_LightTex;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LITE_TERRAIN_LITELIGHTS
// LiteLights' fog where it replaces vanilla's, otherwise vanilla's own terrain fog (hooks/sky_fog.glsl).
vec4 lite_apply_fog(vec4 color, LiteSurface surface) {
    vec4 fogColor = u_FogColor;
    #ifdef OIT_ACCUMULATE
        color = sampleColorForAccumulation(color);
        // The accumulation stage works in premultiplied colour; so must the fog.
        fogColor.rgb *= color.a;
    #endif

    #ifdef LITE_TERRAIN_FOG
    if (lite_feature(LITE_FEATURE_VERTEX_WISPS)) {
        lite_given_wisps = lite_mistWisps;
    }
    if (lite_world_pass() && lite_fog(color, surface, fogColor)) {
        // Sodium fades newly loaded sections in inside its fog function, which LiteLights' fog
        // replaces. lite_fadeIn is Sodium's own fade value (from its section times and fade
        // period), applied here on top of LiteLights' fog, from the colour the land fades into. Only
        // while a section is still fading in: the rest of the time the mix gives the colour back.
        if (lite_fadeIn < 1.0) {
            color.rgb = mix(lite_fade_in_color(color, surface, fogColor), color.rgb, lite_fadeIn);
        }
        return color;
    }
    #endif
    // Vanilla's fog, worked out from the distances the game set this frame (LiteVanillaFog). On 26.4
    // with Sodium 0.9.4 the fog through Sodium's own function (behind USE_FOG) never showed: the
    // land stayed unfogged at the render distance and under water. With Improved Fog the land gives
    // way to the sky picture toward the far edge, as vanilla's terrain does.
    #ifdef OIT_ACCUMULATE
    float premultiply = color.a;
    #else
    float premultiply = 1.0;
    #endif
    return lite_vanilla_fog(color, surface.position, u_FogColor.rgb, premultiply, lite_fadeIn);
}
#endif

// Reads the block atlas the way Sodium's chunks look. Each texel stays flat, and its edges are
// anti-aliased over one screen pixel: the lookup is pulled to the nearest texel edge and only
// crosses it within half a pixel, where the sampler's bilinear filter blends the two texels. With
// Sodium's RGSS setting on, surfaces far enough away that a pixel spans more than a texel fade into
// the average of four rotated-grid taps, so distant pixel art doesn't shimmer.
vec4 lite_sample_atlas(sampler2D atlas, vec2 uv, vec2 alongX, vec2 alongY, vec2 texelSize, bool supersample) {
    // How far across the atlas one screen pixel reaches, in u and in v.
    vec2 pixelReach = sqrt(alongX * alongX + alongY * alongY);

    vec2 inTexels = uv / texelSize;
    vec2 nearestEdge = floor(inTexels + 0.5);
    vec2 pixelsPastEdge = (inTexels - nearestEdge) * texelSize / max(pixelReach, vec2(1.0e-9));
    vec2 crisp = (nearestEdge + clamp(pixelsPastEdge, -0.5, 0.5)) * texelSize;
#ifdef LITE_TERRAIN_LITELIGHTS
    // The render scale's LOD bias (1 unless FSR 3 draws the world smaller than the window).
    float biasScale = lite_mip_gradient_scale();
#else
    float biasScale = 1.0;
#endif
    vec4 color = textureGrad(atlas, crisp, alongX * biasScale, alongY * biasScale);
    if (!supersample) {
        return color;
    }

    float smallestTexel = min(texelSize.x, texelSize.y);
    float texelsPerPixel = max(pixelReach.x, pixelReach.y) / smallestTexel;
    // Skipping the four taps where they would be blended in by nothing is a technique from Vectors
    // 1.6.0 (MIT; CREDITS.md): near surfaces, where a pixel covers a texel or less, keep the crisp
    // read exactly. The taps use an explicit level, so the branch needs no derivatives.
    float supersampleWeight = smoothstep(1.0, 2.0, texelsPerPixel);
    if (supersampleWeight <= 0.0) {
        return color;
    }
    // The mip level of the geometric mean of the two screen axes.
    float level = max(0.0, 0.5 * log2(length(alongX) * length(alongY)) - log2(smallestTexel));
    vec4 average = 0.25 * (
        textureLod(atlas, uv + vec2(0.125, 0.375) * texelSize, level)
        + textureLod(atlas, uv + vec2(0.375, -0.125) * texelSize, level)
        + textureLod(atlas, uv + vec2(-0.125, -0.375) * texelSize, level)
        + textureLod(atlas, uv + vec2(-0.375, 0.125) * texelSize, level));
    return mix(color, average, supersampleWeight);
}

vec4 lite_sample_atlas(sampler2D atlas, vec2 uv, vec2 texelSize, bool supersample) {
    return lite_sample_atlas(atlas, uv, dFdx(uv), dFdy(uv), texelSize, supersample);
}

#ifdef LITE_CUTOUT_DEPTH_KNOWN
// Another shader has left out the holes of the texture by then (LITE_CUTOUT_DEPTH_FIRST). They are only left out here where
// something else lies in the very same place, and with a little room so that no rounding takes away what is known to be there.
#define LITE_LEAST_ALPHA (ALPHA_CUTOUT - 0.01)
#elif defined(ALPHA_CUTOUT)
#define LITE_LEAST_ALPHA ALPHA_CUTOUT
#endif

#ifdef LITE_CUTOUT_DEPTH_FIRST

// Only for the depth of what has holes (Vibrancy's CutoutDepth): the same as in the shaders below up to where they know
// whether there is one. Relief isn't among it, as textures with holes have none.
void main() {
    vec4 color = lite_sample_atlas(u_BlockTex, lite_atlasUv, u_TexelSize, u_UseRGSS) * lite_vertexColor;
    #if defined(LITE_TERRAIN_LITELIGHTS) && defined(LITE_TERRAIN_GLASS)
    // frost, snow and sand fill the holes of a window
    vec2 atlasTexels = 1.0 / u_TexelSize;
    vec3 normal = lite_still_normal(lite_stillPosition, lite_cameraRelative);
    lite_find_texel(lite_atlasUv * atlasTexels, dFdx(lite_atlasUv) * atlasTexels, dFdy(lite_atlasUv) * atlasTexels,
        dFdx(lite_stillPosition), dFdy(lite_stillPosition));
    if (lite_glass_active()) {
        lite_glass_surface(color, lite_stillPosition, normal, lite_atlasUv, lite_lightCoord, lite_material(lite_atlasUv));
    }
    #endif
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
}

#elif defined(LITE_TERRAIN_LITELIGHTS)

void main() {
    vec2 atlasUv = lite_atlasUv;
    vec4 vertexColor = lite_vertexColor;
    vec4 cornerShare = lite_cornerShare;
    vec4 cornerShade = lite_cornerShade;
    lite_stay_on_face(atlasUv, vertexColor, cornerShare, cornerShade);
    vec4 faceColor = lite_ease_corner_shade(vertexColor, cornerShare, cornerShade);
    vec4 color = lite_sample_atlas(u_BlockTex, atlasUv, dFdx(lite_atlasUv), dFdy(lite_atlasUv), u_TexelSize, u_UseRGSS) * faceColor;
    vec2 atlasTexels = 1.0 / u_TexelSize;
    vec3 normal = lite_still_normal(lite_stillPosition, lite_cameraRelative);
    lite_relief_surface(color, u_BlockTex, atlasUv, faceColor, lite_stillPosition, normal);
    lite_relief_to_light(normal, LiteShadowLightDirection.xyz);
    #ifdef LITE_TERRAIN_SHADOWS
    lite_read_sun_surface(atlasUv, lite_stillPosition, normal);
    #endif
    lite_find_texel(atlasUv * atlasTexels, dFdx(lite_atlasUv) * atlasTexels, dFdy(lite_atlasUv) * atlasTexels,
        dFdx(lite_stillPosition), dFdy(lite_stillPosition));
    int material = lite_material(atlasUv);
    #ifdef LITE_TERRAIN_GLASS
    lite_glass_surface(color, lite_stillPosition, normal, atlasUv, lite_lightCoord, material);
    #endif

#ifdef ALPHA_CUTOUT
    if (color.a < LITE_LEAST_ALPHA) {
        discard;
    }
#endif
    #if defined(LITE_TERRAIN_CAUSTICS) && !defined(OIT_ALPHA_ONLY)
    vec3 uncovered = color.rgb;
    lite_ground_leaves(color, faceColor, lite_stillPosition, normal, lite_lightCoord);
    lite_snow_cover(color, faceColor, lite_stillPosition, normal, lite_lightCoord, material);
    lite_covered = lite_is_covered(uncovered, color.rgb) ? 1.0 : 0.0;
    lite_relief_covered(uncovered, color.rgb);
    #endif
    lite_relief_leave_open();

    // The light the block is lit by. lite_lightCoord stays the game's own: what lies on the block and
    // the hooks after the light tell from it whether the sky is open and how dark the night is.
    vec2 lightCoord = lite_lightCoord;
    float blockGain = lite_ambient_coord(lightCoord, lite_stillPosition, normal);
    lite_read_ambient_bounce(lite_stillPosition, normal);

    LiteSurface surface;
    surface.position = lite_stillPosition;
    surface.normal = normal;
    surface.uv = atlasUv;
    surface.textureTexels = atlasTexels;
    surface.lightCoord = lite_lightCoord;
    surface.material = material;
    surface.kind = LITE_SURFACE_TERRAIN;
    surface.facing = lite_material_is_foliage(surface.material) ? 1.0 : lite_light_facing(dot(normal, LiteShadowLightDirection.xyz) + lite_relief_lean());
    #ifdef LITE_TERRAIN_SHADOWS
    // With no sky light a shadow takes nothing from the light, and glint, caustics and the sunbeams'
    // landing draw nothing there; only the mirrors of water and ice still read it.
    bool shadowShows = lightCoord.y > 0.0 || lite_water_reads_shadow(atlasUv, material) || lite_feature(LITE_FEATURE_DEBUG_SHADOWS);
    // The sun glints on water that is seen from below as well, and shines through glass (isGlass below, which what glows
    // counts as once its share of the glow is in its alpha).
    bool isLitFromBehind = material == LITE_MATERIAL_WATER || lite_material_is_emissive(material) || lite_reads_shadow_behind(surface);
    #ifndef ALPHA_CUTOUT
    isLitFromBehind = isLitFromBehind || color.a < 1.0;
    #endif
    float facing = isLitFromBehind ? 1.0 : surface.facing;
    #ifdef LITE_TERRAIN_SWAY
    lite_drawnShift = lite_cameraRelative - lite_stillPosition;
    #endif
    surface.shadow = lite_world_pass() && shadowShows
        ? lite_solid_shadow_visibility(lite_locked_position(lite_stillPosition), normal, facing) : 1.0;
    surface.shadow *= lite_relief_shadow();
    #else
    surface.shadow = 1.0;
    #endif

    #ifndef OIT_ALPHA_ONLY
    #ifdef LITE_TERRAIN_SHADOWS
    #if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
    lite_shade_neutral = lite_material_is_emissive(material) ? 0.0 : lite_ambient_neutral_shade();
    #endif
    vec4 light = lite_world_light(u_LightTex, lightCoord, surface.shadow, surface.facing, blockGain);
    #else
    vec4 light = lite_sample_lightmap(u_LightTex, lightCoord, blockGain);
    #endif
    if (!lite_material_is_emissive(material)) {
        light.rgb = lite_ambient_bounce(light.rgb, normal, surface.facing);
    }
    lite_given_light = light.rgb;
    vec3 albedo = color.rgb;
    color *= light;
    if (lite_world_pass()) {
        lite_water_surface(color, surface);
        #ifdef LITE_TERRAIN_CAUSTICS
        lite_puddles(color, surface);
        #endif
        #ifdef LITE_REFLECTIONS
        lite_mirrors(color, surface, albedo);
        #endif
        #ifdef LITE_TERRAIN_LIGHT
        lite_light_surface(color, surface);
        #endif
    }
    // Last, as light that is drawn on top of the land would be.
    #ifdef LITE_TERRAIN_SHADOWS
    vec3 sunTint = lite_seen_sun_tint(lite_sun_tint(lite_locked_position(lite_stillPosition)));
    #ifdef LITE_SUN_SURFACE
    color.rgb = lite_add_sun_on_texture(color.rgb, albedo, surface, lightCoord.y, sunTint);
    #else
    #ifdef ALPHA_CUTOUT
    bool isGlass = false;
    #else
    bool isGlass = color.a < 1.0;
    #endif
    color.rgb = lite_add_sun_in_first_draw(color.rgb, albedo * lite_sun_tint_share(sunTint), normal, lightCoord.y, surface.shadow, surface.facing,
        isGlass ? LITE_SUN_ON_GLASS : LITE_SUN_ON_LAND, isGlass ? lite_cloud_shade(lite_stillPosition).x : 1.0);
    #endif
    #endif
    #endif

    #ifdef OIT_ALPHA_ONLY
    #ifdef LITE_TERRAIN_WATER
    if (lite_world_pass()) {
        lite_water_oit_alpha(color, surface);
    }
    #endif
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = lite_apply_fog(color, surface);
    #ifndef OIT_ACCUMULATE
    lite_hand_alpha(fragColor);
    fragColor.rgb = lite_smooth_gradient(fragColor.rgb);
    #endif
    #endif
}

#else

// Use vanilla terrain shading (Mac troubleshooting): Sodium's own shading, with none of LiteLights'
// includes. The lightmap is looked up here because LiteLights' vertex stage hands on the light
// coordinate instead of the lightmap's colour (in vanilla's units, as Sodium's half texel is taken out).
void main() {
    vec4 color = lite_sample_atlas(u_BlockTex, lite_atlasUv, u_TexelSize, u_UseRGSS) * lite_vertexColor;
    #ifndef OIT_ALPHA_ONLY
    vec3 normal = faceNormal(dFdx(lite_cameraRelative), dFdy(lite_cameraRelative), lite_cameraRelative);
    lite_relief_surface(color, u_BlockTex, lite_atlasUv, lite_vertexColor, lite_cameraRelative, normal);
    lite_relief_leave_open();
    vec2 lightCoord = lite_lightCoord;
    float blockGain = lite_ambient_coord(lightCoord, lite_cameraRelative, normal);
    vec4 light = lite_sample_lightmap(u_LightTex, lightCoord, blockGain);
    lite_read_ambient_bounce(lite_cameraRelative, normal);
    light.rgb = lite_ambient_bounce(light.rgb, normal, 1.0);
    color *= light;
    #endif

#ifdef ALPHA_CUTOUT
    if (color.a < LITE_LEAST_ALPHA) {
        discard;
    }
#endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    vec4 fogColor = u_FogColor;
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    fogColor.rgb *= color.a;
    #endif
    #ifdef USE_FOG
    color = _linearFog(color, lite_fogDistance, fogColor, u_EnvironmentFog, u_RenderFog, lite_fadeIn);
    #endif
    fragColor = color;
    #endif
}

#endif
