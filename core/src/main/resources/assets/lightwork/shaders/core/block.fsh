#version 460
#extension GL_ARB_separate_shader_objects : require
// Rays to the sun, for devices with ray tracing only. Extensions have to come before anything else.
#ifdef LIGHTWORK_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <lightwork:terrain_parts.glsl>
#ifdef LIGHTWORK_TERRAIN_SHADING
#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:lighting.glsl>
#endif
// The water hook reads the block atlas through this shader's own sampler rather than binding the
// atlas a second time.
uniform sampler2D Sampler0;
#ifdef LIGHTWORK_TERRAIN_SHADING
#define LIGHTWORK_HOST_BLOCK_ATLAS Sampler0
#include <lightwork:hooks.glsl>
#include <lightwork:hooks/turned_shadow.glsl>
#include <lightwork:smooth_gradients.glsl>
#endif

#if !defined(OIT_ALPHA_ONLY) && !defined(LIGHTWORK_SHADOW_CASTER)
uniform sampler2D Sampler2;
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in vec3 cameraRelativePosition;
layout(location = 5) in vec2 lightCoord;

#if !defined(OIT_ALPHA_ONLY) && !defined(LIGHTWORK_SHADOW_CASTER)
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LIGHTWORK_SHADOW_CASTER

void main() {
    if (texture(Sampler0, texCoord0).a < 0.5) {
        discard;
    }
}

#elif defined(LIGHTWORK_TERRAIN_SHADING)

vec4 calculateFinalColor(vec4 color, LightworkSurface surface) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif
    #ifdef LIGHTWORK_TERRAIN_FOG
    if (lightwork_world_pass() && lightwork_fog(color, surface, fogColor)) {
        return color;
    }
    #endif
    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}

void main() {
    vec2 atlasTexels = vec2(textureSize(Sampler0, 0));
    vec4 color = texture(Sampler0, texCoord0, lightwork_mip_bias()) * vertexColor * ColorModulator;
    vec3 normal = lightwork_face_normal(cameraRelativePosition);
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    vec3 shadowPosition = lightwork_shadow_position(cameraRelativePosition, normal, texCoord0, atlasTexels);
    #else
    lightwork_find_texel(texCoord0 * atlasTexels, dFdx(texCoord0) * atlasTexels, dFdy(texCoord0) * atlasTexels,
        dFdx(cameraRelativePosition), dFdy(cameraRelativePosition));
    #endif
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    LightworkSurface surface;
    surface.position = cameraRelativePosition;
    surface.normal = normal;
    surface.uv = texCoord0;
    surface.textureTexels = atlasTexels;
    surface.lightCoord = lightCoord;
    surface.material = lightwork_material(texCoord0);
    surface.kind = LIGHTWORK_SURFACE_BLOCK_MODEL;
    surface.facing = lightwork_material_is_foliage(surface.material) ? 1.0 : lightwork_light_facing(normal);
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    // With no sky light a shadow takes nothing from the light, and glint, caustics and the sunbeams'
    // landing draw nothing there; only the mirrors of water and ice still read it.
    bool shadowShows = lightCoord.y > 0.0 || lightwork_water_reads_shadow(texCoord0, surface.material) || lightwork_feature(LIGHTWORK_FEATURE_DEBUG_SHADOWS);
    float facing = surface.material == LIGHTWORK_MATERIAL_WATER || lightwork_reads_shadow_behind(surface) ? 1.0 : surface.facing;
    surface.shadow = lightwork_world_pass() && shadowShows ? lightwork_solid_shadow_visibility(shadowPosition, normal, facing) : 1.0;
    #else
    surface.shadow = 1.0;
    #endif

    #ifndef OIT_ALPHA_ONLY
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    vec4 light = lightwork_world_light(Sampler2, lightCoord, surface.shadow, surface.facing);
    #else
    vec4 light = lightwork_sample_lightmap(Sampler2, lightCoord);
    #endif
    lightwork_given_light = light.rgb;
    vec3 albedo = color.rgb;
    color *= light;
    #ifdef LIGHTWORK_TERRAIN_SHADOWS
    color.rgb = lightwork_add_sun_in_first_draw(color.rgb, albedo * lightwork_sun_tint_share(lightwork_seen_sun_tint(vec3(1.0))), normal, lightCoord.y, surface.shadow, surface.facing, LIGHTWORK_SUN_ON_MOBS, 1.0);
    #endif
    if (lightwork_world_pass()) {
        lightwork_water_surface(color, surface);
        #ifdef LIGHTWORK_TERRAIN_LIGHT
        lightwork_light_surface(color, surface);
        #endif
    }
    #endif

    #ifdef OIT_ALPHA_ONLY
    #ifdef LIGHTWORK_TERRAIN_WATER
    if (lightwork_world_pass()) {
        lightwork_water_oit_alpha(color, surface);
    }
    #endif
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color, surface);
    #ifndef OIT_ACCUMULATE
    lightwork_hand_alpha(fragColor);
    fragColor.rgb = lightwork_smooth_gradient(fragColor.rgb);
    #endif
    #endif
}

#else

// Use vanilla terrain shading (Mac troubleshooting): vanilla's block-model fragment stage, with none
// of Lightwork's includes. The lightmap is looked up here because Lightwork's vertex stage hands on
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
