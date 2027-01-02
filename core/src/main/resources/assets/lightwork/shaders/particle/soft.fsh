#version 330
#extension GL_ARB_separate_shader_objects : require

// Soft particles keep their faint edges: vanilla's particle shader drops anything under 10 %
// opacity, which cut soft sprites into hard-edged squares. Only fully clear texels are dropped here.
// With LIGHTWORK_HARD_EDGES (rain, splashes, smoke, leaves) they are dropped as vanilla does, and the
// game's fog, which rain has always had, stays where it hides more than Lightwork's air does.
// With LIGHTWORK_OVER_MIST they are drawn after the mist (ParticlesOverMist) and fade into what of it is in front of them.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <lightwork:frame.glsl>

uniform sampler2D Sampler0;
#ifdef LIGHTWORK_OVER_MIST
// The Mist field's trace (post/mist_field.fsh): r what shows through of the scene here, g the mist's mean distance.
uniform sampler2D MistField;
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec2 texCoord0;
layout(location = 3) in vec4 vertexColor;
layout(location = 4) in vec4 airInFront;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifdef LIGHTWORK_HARD_EDGES
const float LEAST_OPACITY = 0.1;
#else
const float LEAST_OPACITY = 0.004;
#endif

// What is in front of the particle: a colour, and how much of the particle it hides.
vec4 air_in_front() {
    vec4 air = airInFront;
    #ifdef LIGHTWORK_HARD_EDGES
    float gameFog = FogColor.a * total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    air = gameFog > air.a ? vec4(FogColor.rgb, gameFog) : air;
    #endif
    return air;
}

#ifdef LIGHTWORK_OVER_MIST
// Where the mist thins out toward the eye: about the middle of mist_field.fsh's fade there.
const float MIST_STARTS = 4.0;

// How much of a particle shows through the mist in front of it. The trace has the mist up to the scene behind;
// taken as spread evenly around its mean distance, the particle has the share of it that is nearer than it is.
float mist_shows() {
    vec4 field = texture(MistField, gl_FragCoord.xy * LightworkScreen.zw);
    float nearer = clamp((sphericalVertexDistance - MIST_STARTS) / max(2.0 * (field.g - MIST_STARTS), 1.0), 0.0, 1.0);
    return pow(max(field.r, 1.0e-4), nearer);
}
#endif

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < LEAST_OPACITY) {
        discard;
    }
    #ifdef LIGHTWORK_OVER_MIST
    color.a *= mist_shows();
    #endif
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG)) {
        // Lightwork's fog replaces vanilla's here, as it does on the terrain behind.
        vec4 air = air_in_front();
        color.rgb = mix(color.rgb, air.rgb, air.a);
    }
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif
    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG)) {
        fragColor = color;
    } else {
        fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    }
    #endif
}
