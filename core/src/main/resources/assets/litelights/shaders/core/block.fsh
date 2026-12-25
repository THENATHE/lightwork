#version 460
#extension GL_ARB_separate_shader_objects : require
// Rays to the sun, for devices with ray tracing only. Extensions have to come before anything else.
#ifdef LITE_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <litelights:terrain_parts.glsl>
#ifdef LITE_TERRAIN_LITELIGHTS
#include <litelights:frame.glsl>
#include <litelights:material.glsl>
#include <litelights:shadow.glsl>
#include <litelights:lighting.glsl>
#endif
// The water hook reads the block atlas through this shader's own sampler rather than binding the
// atlas a second time.
uniform sampler2D Sampler0;
#ifdef LITE_TERRAIN_LITELIGHTS
#define LITE_HOST_BLOCK_ATLAS Sampler0
#include <litelights:hooks.glsl>
#include <litelights:hooks/turned_shadow.glsl>
#include <litelights:smooth_gradients.glsl>
#endif

#if !defined(OIT_ALPHA_ONLY) && !defined(LITELIGHTS_SHADOW_CASTER)
uniform sampler2D Sampler2;
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in vec3 cameraRelativePosition;
layout(location = 5) in vec2 lightCoord;

#if !defined(OIT_ALPHA_ONLY) && !defined(LITELIGHTS_SHADOW_CASTER)
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LITELIGHTS_SHADOW_CASTER

void main() {
    if (texture(Sampler0, texCoord0).a < 0.5) {
        discard;
    }
}

#elif defined(LITE_TERRAIN_LITELIGHTS)

vec4 calculateFinalColor(vec4 color, LiteSurface surface) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif
    #ifdef LITE_TERRAIN_FOG
    if (lite_world_pass() && lite_fog(color, surface, fogColor)) {
        return color;
    }
    #endif
    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}

void main() {
    vec2 atlasTexels = vec2(textureSize(Sampler0, 0));
    vec4 color = texture(Sampler0, texCoord0, lite_mip_bias()) * vertexColor * ColorModulator;
    vec3 normal = lite_face_normal(cameraRelativePosition);
    #ifdef LITE_TERRAIN_SHADOWS
    vec3 shadowPosition = lite_shadow_position(cameraRelativePosition, normal, texCoord0, atlasTexels);
    #else
    lite_find_texel(texCoord0 * atlasTexels, dFdx(texCoord0) * atlasTexels, dFdy(texCoord0) * atlasTexels,
        dFdx(cameraRelativePosition), dFdy(cameraRelativePosition));
    #endif
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    LiteSurface surface;
    surface.position = cameraRelativePosition;
    surface.normal = normal;
    surface.uv = texCoord0;
    surface.textureTexels = atlasTexels;
    surface.lightCoord = lightCoord;
    surface.material = lite_material(texCoord0);
    surface.kind = LITE_SURFACE_BLOCK_MODEL;
    surface.facing = lite_material_is_foliage(surface.material) ? 1.0 : lite_light_facing(normal);
    #ifdef LITE_TERRAIN_SHADOWS
    // With no sky light a shadow takes nothing from the light, and glint, caustics and the sunbeams'
    // landing draw nothing there; only the mirrors of water and ice still read it.
    bool shadowShows = lightCoord.y > 0.0 || lite_water_reads_shadow(texCoord0, surface.material) || lite_feature(LITE_FEATURE_DEBUG_SHADOWS);
    float facing = surface.material == LITE_MATERIAL_WATER || lite_reads_shadow_behind(surface) ? 1.0 : surface.facing;
    surface.shadow = lite_world_pass() && shadowShows ? lite_solid_shadow_visibility(shadowPosition, normal, facing) : 1.0;
    #else
    surface.shadow = 1.0;
    #endif

    #ifndef OIT_ALPHA_ONLY
    #ifdef LITE_TERRAIN_SHADOWS
    vec4 light = lite_world_light(Sampler2, lightCoord, surface.shadow, surface.facing);
    #else
    vec4 light = lite_sample_lightmap(Sampler2, lightCoord);
    #endif
    lite_given_light = light.rgb;
    vec3 albedo = color.rgb;
    color *= light;
    #ifdef LITE_TERRAIN_SHADOWS
    color.rgb = lite_add_sun_in_first_draw(color.rgb, albedo * lite_sun_tint_share(lite_seen_sun_tint(vec3(1.0))), normal, lightCoord.y, surface.shadow, surface.facing, LITE_SUN_ON_MOBS, 1.0);
    #endif
    if (lite_world_pass()) {
        lite_water_surface(color, surface);
        #ifdef LITE_TERRAIN_LIGHT
        lite_light_surface(color, surface);
        #endif
    }
    #endif

    #ifdef OIT_ALPHA_ONLY
    #ifdef LITE_TERRAIN_WATER
    if (lite_world_pass()) {
        lite_water_oit_alpha(color, surface);
    }
    #endif
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color, surface);
    #ifndef OIT_ACCUMULATE
    lite_hand_alpha(fragColor);
    fragColor.rgb = lite_smooth_gradient(fragColor.rgb);
    #endif
    #endif
}

#else

// Use vanilla terrain shading (Mac troubleshooting): vanilla's block-model fragment stage, with none
// of LiteLights' includes. The lightmap is looked up here because LiteLights' vertex stage hands on
// the light coordinate instead of the lightmap's colour.
void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    #ifndef OIT_ALPHA_ONLY
    color *= texture(Sampler2, clamp(lightCoord / 256.0 + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
    #endif
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    #endif
}

#endif
