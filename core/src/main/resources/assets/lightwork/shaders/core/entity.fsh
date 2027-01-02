#version 460
#extension GL_ARB_separate_shader_objects : require
// Rays to the sun, for devices with ray tracing only. Extensions have to come before anything else.
#ifdef LIGHTWORK_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#ifdef GLINT
#include <minecraft:globals.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:lighting.glsl>
#include <lightwork:hooks.glsl>
#include <lightwork:smooth_gradients.glsl>

uniform sampler2D Sampler0;

#if !defined(EMISSIVE) && !defined(OIT_ALPHA_ONLY) && !defined(LIGHTWORK_SHADOW_CASTER)
uniform sampler2D Sampler2;
#endif

#ifdef DISSOLVE
uniform sampler2D DissolveMaskSampler;
#endif

#if defined(GLINT) && !defined(LIGHTWORK_SHADOW_CASTER)
uniform sampler2D GlintSampler;
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#ifdef PER_FACE_LIGHTING
layout(location = 2) in vec4 vertexPerFaceColorBack;
layout(location = 3) in vec4 vertexPerFaceColorFront;
#else
layout(location = 2) in vec4 vertexColor;
#endif

#ifndef NO_OVERLAY
layout(location = 5) in vec4 overlayColor;
#endif

layout(location = 6) in vec2 texCoord0;
#ifdef GLINT
layout(location = 7) in vec2 texCoordGlint;
#endif
layout(location = 8) in vec3 cameraRelativePosition;
layout(location = 9) in vec2 lightCoord;
layout(location = 10) in vec3 worldNormal;

#if !defined(OIT_ALPHA_ONLY) && !defined(LIGHTWORK_SHADOW_CASTER)
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LIGHTWORK_SHADOW_CASTER

// Depth only, into the mob shadow map. Texture alpha decides what casts, as in the colour pass.
void main() {
    float alpha = texture(Sampler0, texCoord0).a;
    if (alpha < 0.5) {
        discard;
    }
}

#else

#ifndef OIT_ALPHA_ONLY
vec4 calculateFinalColor(vec4 color, LightworkSurface surface) {
    #ifndef NO_OVERLAY
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    #endif

    #ifndef EMISSIVE
    vec3 albedo = color.rgb;
    color *= lightwork_world_light(Sampler2, lightCoord, surface.shadow, surface.facing);
    color.rgb = lightwork_add_sun_in_first_draw(color.rgb, albedo * lightwork_sun_tint_share(lightwork_seen_sun_tint(vec3(1.0))), surface.normal, lightCoord.y, surface.shadow, surface.facing, LIGHTWORK_SUN_ON_MOBS, 1.0);
    #endif

    if (lightwork_world_pass()) {
        lightwork_light_surface(color, surface);
    }

    #ifdef GLINT
    vec4 glintColor = GlintAlpha * texture(GlintSampler, texCoordGlint);
    // Matches BlendFuntion.GLINT
    color.rgb += glintColor.rgb * glintColor.rgb;
    #endif

    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    if (lightwork_world_pass() && lightwork_fog(color, surface, fogColor)) {
        return color;
    }
    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}
#endif

void main() {
    vec4 color = texture(Sampler0, texCoord0, lightwork_mip_bias());
    vec3 normal = normalize(worldNormal);
    if (!gl_FrontFacing) {
        normal = -normal;
    }
    vec3 shadowPosition = lightwork_shadow_position(cameraRelativePosition, normal, texCoord0, vec2(textureSize(Sampler0, 0)));

    #ifdef OIT_ADDITIVE
    color.a = min(0.99, color.a);
    #endif

    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    #ifdef PER_FACE_LIGHTING
    vec4 faceVertexColor = gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack;
    #else
    vec4 faceVertexColor = vertexColor;
    #endif

    #ifdef DISSOLVE
    if (faceVertexColor.a < texture(DissolveMaskSampler, texCoord0).a) {
        discard;
    }
    // The dissolve effect entirely replaces translucency
    faceVertexColor.a = 1.0;
    #endif

    color *= faceVertexColor * ColorModulator;

    #ifdef GLINT
    color.a = max(color.a, GlintAlpha);
    #endif

    LightworkSurface surface;
    surface.position = cameraRelativePosition;
    surface.normal = normal;
    surface.uv = texCoord0;
    surface.textureTexels = vec2(textureSize(Sampler0, 0));
    surface.lightCoord = lightCoord;
    surface.material = 0;
    surface.kind = LIGHTWORK_SURFACE_ENTITY;
    surface.facing = lightwork_light_facing(normal);
    // a mob's own boxes in the block grid don't shade it
    lightwork_gridOnMover = true;
    surface.shadow = lightwork_world_pass() ? lightwork_solid_shadow_visibility(shadowPosition, normal, surface.facing) : 1.0;

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color, surface);
    #ifndef OIT_ACCUMULATE
    lightwork_hand_alpha(fragColor);
    fragColor.rgb = lightwork_smooth_gradient(fragColor.rgb);
    #endif
    #endif
}

#endif
