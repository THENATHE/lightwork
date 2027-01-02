#version 460 core
// Ray traced light is read by its address in memory. Extensions have to come before anything else,
// and only devices with ray tracing can compile these.
#if defined(TRACED_LIGHT) || defined(LIGHTWORK_TRACED_SUN) || defined(LIGHTWORK_REFLECTIONS_TRACED)
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif
#if defined(LIGHTWORK_TRACED_SUN) || defined(LIGHTWORK_REFLECTIONS_TRACED)
#extension GL_EXT_ray_query : require
#endif
#extension GL_EXT_fragment_shading_rate : enable

#include <sodium:globals.glsl>
#include <sodium:fog.glsl>
#include <sodium:chunk_material.glsl>
#include <minecraft:oit.glsl>
#include <lightwork:terrain_parts.glsl>
#ifdef LIGHTWORK_TERRAIN_SHADING
#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:lighting.glsl>
#include <lightwork:corner_shade.glsl>
#include <lightwork:shading_rate.glsl>
#include <lightwork:shading_rate_place.glsl>
#endif
// The water hook reads the block atlas through this shader's own sampler rather than binding the
// atlas a second time.
uniform sampler2D u_BlockTex;
#ifdef LIGHTWORK_TERRAIN_SHADING
#define LIGHTWORK_HOST_BLOCK_ATLAS u_BlockTex
#ifdef LIGHTWORK_REFLECTIONS_TRACED
uniform sampler2D u_LightTex;
#define LIGHTWORK_HOST_LIGHTMAP u_LightTex
#endif
// The far edge fades into vanilla's sky picture with Improved Fog (hooks/sky_fog.glsl).
#define LIGHTWORK_SKY_PICTURE
#include <lightwork:hooks.glsl>
#include <lightwork:hooks/turned_shadow.glsl>
#include <lightwork:smooth_gradients.glsl>
#else
#include <lightwork:lightmap.glsl>
#include <lightwork:pixel_alignment.glsl>
#endif
#include <lightwork:hooks/ambient.glsl>
#include <lightwork:hooks/relief.glsl>
#ifdef LIGHTWORK_TERRAIN_SHADOWS
#include <lightwork:hooks/sun_surface.glsl>
#endif

layout(location = 0) in vec4 lightwork_vertexColor;
layout(location = 1) in vec2 lightwork_atlasUv;
#ifdef USE_FOG
layout(location = 2) in vec2 lightwork_fogDistance;
#endif
layout(location = 3) in float lightwork_fadeIn;
layout(location = 4) in vec3 lightwork_cameraRelative;
layout(location = 5) in vec2 lightwork_lightCoord;
#ifdef LIGHTWORK_TERRAIN_FOG
layout(location = 6) in float lightwork_mistWisps;
#endif
#ifdef LIGHTWORK_TERRAIN_SWAY
layout(location = 7) in vec3 lightwork_stillPosition;
#else
#define lightwork_stillPosition lightwork_cameraRelative
#endif

#if !defined(OIT_ALPHA_ONLY) && !defined(LIGHTWORK_HOST_LIGHTMAP)
uniform sampler2D u_LightTex;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LIGHTWORK_TERRAIN_SHADING
// Lightwork's fog where it replaces vanilla's, otherwise vanilla's own terrain fog (hooks/sky_fog.glsl).
vec4 lightwork_apply_fog(vec4 color, LightworkSurface surface) {
    vec4 fogColor = u_FogColor;
    #ifdef OIT_ACCUMULATE
        color = sampleColorForAccumulation(color);
        // The accumulation stage works in premultiplied colour; so must the fog.
        fogColor.rgb *= color.a;
    #endif

    #ifdef LIGHTWORK_TERRAIN_FOG
    if (lightwork_feature(LIGHTWORK_FEATURE_VERTEX_WISPS)) {
        lightwork_given_wisps = lightwork_mistWisps;
    }
    if (lightwork_world_pass() && lightwork_fog(color, surface, fogColor)) {
        // Sodium fades newly loaded sections in inside its fog function, which Lightwork's fog
        // replaces. lightwork_fadeIn is Sodium's own fade value (from its section times and fade
        // period), applied here on top of Lightwork's fog, from the colour the land fades into. Only
        // while a section is still fading in: the rest of the time the mix gives the colour back.
        if (lightwork_fadeIn < 1.0) {
            color.rgb = mix(lightwork_fade_in_color(color, surface, fogColor), color.rgb, lightwork_fadeIn);
        }
        return color;
    }
    #endif
    // Vanilla's fog, worked out from the distances the game set this frame (LightworkVanillaFog). On 26.4
    // with Sodium 0.9.4 the fog through Sodium's own function (behind USE_FOG) never showed: the
    // land stayed unfogged at the render distance and under water. With Improved Fog the land gives
    // way to the sky picture toward the far edge, as vanilla's terrain does.
    #ifdef OIT_ACCUMULATE
    float premultiply = color.a;
    #else
    float premultiply = 1.0;
    #endif
    return lightwork_vanilla_fog(color, surface.position, u_FogColor.rgb, premultiply, lightwork_fadeIn);
}
#endif

// Reads the block atlas the way Sodium's chunks look. Each texel stays flat, and its edges are
// anti-aliased over one screen pixel: the lookup is pulled to the nearest texel edge and only
// crosses it within half a pixel, where the sampler's bilinear filter blends the two texels. With
// Sodium's RGSS setting on, surfaces far enough away that a pixel spans more than a texel fade into
// the average of four rotated-grid taps, so distant pixel art doesn't shimmer.
vec4 lightwork_sample_atlas(sampler2D atlas, vec2 uv, vec2 alongX, vec2 alongY, vec2 texelSize, bool supersample) {
    // How far across the atlas one screen pixel reaches, in u and in v.
    vec2 pixelReach = sqrt(alongX * alongX + alongY * alongY);

    vec2 inTexels = uv / texelSize;
    vec2 nearestEdge = floor(inTexels + 0.5);
    vec2 pixelsPastEdge = (inTexels - nearestEdge) * texelSize / max(pixelReach, vec2(1.0e-9));
    vec2 crisp = (nearestEdge + clamp(pixelsPastEdge, -0.5, 0.5)) * texelSize;
#ifdef LIGHTWORK_TERRAIN_SHADING
    // The render scale's LOD bias (1 unless FSR 3 draws the world smaller than the window).
    float biasScale = lightwork_mip_gradient_scale();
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

vec4 lightwork_sample_atlas(sampler2D atlas, vec2 uv, vec2 texelSize, bool supersample) {
    return lightwork_sample_atlas(atlas, uv, dFdx(uv), dFdy(uv), texelSize, supersample);
}

#ifdef LIGHTWORK_CUTOUT_DEPTH_KNOWN
// Another shader has left out the holes of the texture by then (LIGHTWORK_CUTOUT_DEPTH_FIRST). They are only left out here where
// something else lies in the very same place, and with a little room so that no rounding takes away what is known to be there.
#define LIGHTWORK_LEAST_ALPHA (ALPHA_CUTOUT - 0.01)
#elif defined(ALPHA_CUTOUT)
#define LIGHTWORK_LEAST_ALPHA ALPHA_CUTOUT
#endif

#ifdef LIGHTWORK_CUTOUT_DEPTH_FIRST

// Only for the depth of what has holes (the lighting module's CutoutDepth): the same as in the shaders below up to where they know
// whether there is one. Relief isn't among it, as textures with holes have none.
void main() {
    vec4 color = lightwork_sample_atlas(u_BlockTex, lightwork_atlasUv, u_TexelSize, u_UseRGSS) * lightwork_vertexColor;
    #if defined(LIGHTWORK_TERRAIN_SHADING) && defined(LIGHTWORK_TERRAIN_GLASS)
    // frost, snow and sand fill the holes of a window
    vec2 atlasTexels = 1.0 / u_TexelSize;
    vec3 normal = lightwork_still_normal(lightwork_stillPosition, lightwork_cameraRelative);
    lightwork_find_texel(lightwork_atlasUv * atlasTexels, dFdx(lightwork_atlasUv) * atlasTexels, dFdy(lightwork_atlasUv) * atlasTexels,
        dFdx(lightwork_stillPosition), dFdy(lightwork_stillPosition));
    if (lightwork_glass_active()) {
        lightwork_glass_surface(color, lightwork_stillPosition, normal, lightwork_atlasUv, lightwork_lightCoord, lightwork_material(lightwork_atlasUv));
    }
    #endif
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
}

#elif defined(LIGHTWORK_TERRAIN_SHADING)

void main() {
    vec2 atlasUv = lightwork_atlasUv;
    vec4 vertexColor = lightwork_vertexColor;
    vec4 cornerShare = lightwork_cornerShare;
    vec4 cornerShade = lightwork_cornerShade;
    lightwork_stay_on_face(atlasUv, vertexColor, cornerShare, cornerShade);
    vec4 faceColor = lightwork_ease_corner_shade(vertexColor, cornerShare, cornerShade);
    vec4 color = lightwork_sample_atlas(u_BlockTex, atlasUv, dFdx(lightwork_atlasUv), dFdy(lightwork_atlasUv), u_TexelSize, u_UseRGSS) * faceColor;
    vec2 atlasTexels = 1.0 / u_TexelSize;
    vec3 normal = lightwork_still_normal(lightwork_stillPosition, lightwork_cameraRelative);
    lightwork_relief_surface(color, u_BlockTex, atlasUv, faceColor, lightwork_stillPosition, normal);
    lightwork_relief_to_light(normal, LightworkShadowLightDirection.xyz);
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    lightwork_read_sun_surface(atlasUv, lightwork_stillPosition, normal);
    #endif
    lightwork_find_texel(atlasUv * atlasTexels, dFdx(lightwork_atlasUv) * atlasTexels, dFdy(lightwork_atlasUv) * atlasTexels,
        dFdx(lightwork_stillPosition), dFdy(lightwork_stillPosition));
    int material = lightwork_material(atlasUv);
    #ifdef LIGHTWORK_TERRAIN_GLASS
    lightwork_glass_surface(color, lightwork_stillPosition, normal, atlasUv, lightwork_lightCoord, material);
    #endif

#ifdef ALPHA_CUTOUT
    if (color.a < LIGHTWORK_LEAST_ALPHA) {
        discard;
    }
#endif
    #if defined(LIGHTWORK_TERRAIN_CAUSTICS) && !defined(OIT_ALPHA_ONLY)
    vec3 uncovered = color.rgb;
    lightwork_ground_leaves(color, faceColor, lightwork_stillPosition, normal, lightwork_lightCoord);
    lightwork_snow_cover(color, faceColor, lightwork_stillPosition, normal, lightwork_lightCoord, material);
    lightwork_covered = lightwork_is_covered(uncovered, color.rgb) ? 1.0 : 0.0;
    lightwork_relief_covered(uncovered, color.rgb);
    #endif
    lightwork_relief_leave_open();

    // The light the block is lit by. lightwork_lightCoord stays the game's own: what lies on the block and
    // the hooks after the light tell from it whether the sky is open and how dark the night is.
    vec2 lightCoord = lightwork_lightCoord;
    float blockGain = lightwork_ambient_coord(lightCoord, lightwork_stillPosition, normal);
    lightwork_read_ambient_bounce(lightwork_stillPosition, normal);

    LightworkSurface surface;
    surface.position = lightwork_stillPosition;
    surface.normal = normal;
    surface.uv = atlasUv;
    surface.textureTexels = atlasTexels;
    surface.lightCoord = lightwork_lightCoord;
    surface.material = material;
    surface.kind = LIGHTWORK_SURFACE_TERRAIN;
    surface.facing = lightwork_material_is_foliage(surface.material) ? 1.0 : lightwork_light_facing(dot(normal, LightworkShadowLightDirection.xyz) + lightwork_relief_lean());
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    // With no sky light a shadow takes nothing from the light, and glint, caustics and the sunbeams'
    // landing draw nothing there; only the mirrors of water and ice still read it.
    bool shadowShows = lightCoord.y > 0.0 || lightwork_water_reads_shadow(atlasUv, material) || lightwork_feature(LIGHTWORK_FEATURE_DEBUG_SHADOWS);
    // The sun glints on water that is seen from below as well, and shines through glass (isGlass below, which what glows
    // counts as once its share of the glow is in its alpha).
    bool isLitFromBehind = material == LIGHTWORK_MATERIAL_WATER || lightwork_material_is_emissive(material) || lightwork_reads_shadow_behind(surface);
    #ifndef ALPHA_CUTOUT
    isLitFromBehind = isLitFromBehind || color.a < 1.0;
    #endif
    float facing = isLitFromBehind ? 1.0 : surface.facing;
    #ifdef LIGHTWORK_TERRAIN_SWAY
    lightwork_drawnShift = lightwork_cameraRelative - lightwork_stillPosition;
    #endif
    surface.shadow = lightwork_world_pass() && shadowShows
        ? lightwork_solid_shadow_visibility(lightwork_locked_position(lightwork_stillPosition), normal, facing) : 1.0;
    surface.shadow *= lightwork_relief_shadow();
    #else
    surface.shadow = 1.0;
    #endif

    #ifndef OIT_ALPHA_ONLY
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    #if defined(LIGHTWORK_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
    lightwork_shade_neutral = lightwork_material_is_emissive(material) ? 0.0 : lightwork_ambient_neutral_shade();
    #endif
    vec4 light = lightwork_world_light(u_LightTex, lightCoord, surface.shadow, surface.facing, blockGain);
    #else
    vec4 light = lightwork_sample_lightmap(u_LightTex, lightCoord, blockGain);
    #endif
    if (!lightwork_material_is_emissive(material)) {
        light.rgb = lightwork_ambient_bounce(light.rgb, normal, surface.facing);
    }
    lightwork_given_light = light.rgb;
    vec3 albedo = color.rgb;
    color *= light;
    if (lightwork_world_pass()) {
        lightwork_water_surface(color, surface);
        #ifdef LIGHTWORK_TERRAIN_CAUSTICS
        lightwork_puddles(color, surface);
        #endif
        #ifdef LIGHTWORK_REFLECTIONS
        lightwork_mirrors(color, surface, albedo);
        #endif
        #ifdef LIGHTWORK_TERRAIN_LIGHT
        lightwork_light_surface(color, surface);
        #endif
    }
    // Last, as light that is drawn on top of the land would be.
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    vec3 sunTint = lightwork_seen_sun_tint(lightwork_sun_tint(lightwork_locked_position(lightwork_stillPosition)));
    #ifdef LIGHTWORK_SUN_SURFACE
    color.rgb = lightwork_add_sun_on_texture(color.rgb, albedo, surface, lightCoord.y, sunTint);
    #else
    #ifdef ALPHA_CUTOUT
    bool isGlass = false;
    #else
    bool isGlass = color.a < 1.0;
    #endif
    color.rgb = lightwork_add_sun_in_first_draw(color.rgb, albedo * lightwork_sun_tint_share(sunTint), normal, lightCoord.y, surface.shadow, surface.facing,
        isGlass ? LIGHTWORK_SUN_ON_GLASS : LIGHTWORK_SUN_ON_LAND, isGlass ? lightwork_cloud_shade(lightwork_stillPosition).x : 1.0);
    #endif
    #endif
    #endif

    #ifdef OIT_ALPHA_ONLY
    #ifdef LIGHTWORK_TERRAIN_WATER
    if (lightwork_world_pass()) {
        lightwork_water_oit_alpha(color, surface);
    }
    #endif
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = lightwork_apply_fog(color, surface);
    #ifndef OIT_ACCUMULATE
    lightwork_hand_alpha(fragColor);
    fragColor.rgb = lightwork_smooth_gradient(fragColor.rgb);
    #endif
    #endif
}

#else

// Use vanilla terrain shading (Mac troubleshooting): Sodium's own shading, with none of Lightwork's
// includes. The lightmap is looked up here because Lightwork's vertex stage hands on the light
// coordinate instead of the lightmap's colour (in vanilla's units, as Sodium's half texel is taken out).
void main() {
    vec4 color = lightwork_sample_atlas(u_BlockTex, lightwork_atlasUv, u_TexelSize, u_UseRGSS) * lightwork_vertexColor;
    #ifndef OIT_ALPHA_ONLY
    vec3 normal = faceNormal(dFdx(lightwork_cameraRelative), dFdy(lightwork_cameraRelative), lightwork_cameraRelative);
    lightwork_relief_surface(color, u_BlockTex, lightwork_atlasUv, lightwork_vertexColor, lightwork_cameraRelative, normal);
    lightwork_relief_leave_open();
    vec2 lightCoord = lightwork_lightCoord;
    float blockGain = lightwork_ambient_coord(lightCoord, lightwork_cameraRelative, normal);
    vec4 light = lightwork_sample_lightmap(u_LightTex, lightCoord, blockGain);
    lightwork_read_ambient_bounce(lightwork_cameraRelative, normal);
    light.rgb = lightwork_ambient_bounce(light.rgb, normal, 1.0);
    color *= light;
    #endif

#ifdef ALPHA_CUTOUT
    if (color.a < LIGHTWORK_LEAST_ALPHA) {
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
    color = _linearFog(color, lightwork_fogDistance, fogColor, u_EnvironmentFog, u_RenderFog, lightwork_fadeIn);
    #endif
    fragColor = color;
    #endif
}

#endif
