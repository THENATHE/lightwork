#ifndef LITELIGHTS_SHADING_RATE_VERTEX_GLSL
#define LITELIGHTS_SHADING_RATE_VERTEX_GLSL

// The vertex side of shading_rate.glsl, which picks the faces. The host asks for GL_EXT_fragment_shading_rate at its top.
#ifdef LITE_COARSE_FACES
#include <litelights:frame.glsl>
#include <litelights:material.glsl>
#include <litelights:lightmap.glsl>
#include <litelights:hooks/vegetation.glsl>
#include <litelights:skyfog/atmosphere.glsl>

uniform sampler2D u_LightTex;

// Up to here from the camera, in blocks, a face has to be half as light, as an edge in its texture is long there.
const float LITE_COARSE_NEAR = 4.0;
const float LITE_COARSE_FAR = 24.0;

// Whatever glows, glints or mirrors shows in the dark as well.
bool lite_is_dull(int material) {
    return material == LITE_MATERIAL_DEFAULT || material == LITE_MATERIAL_FARMLAND || material == LITE_MATERIAL_SNOW
        || material == LITE_MATERIAL_SAND || lite_material_is_foliage(material);
}

// atlasUv and corner are as for lite_vegetation_material, lightCoord is the game's and position is relative to the camera.
// One vertex of each triangle has the last word.
void lite_pass_shading_rate(vec2 atlasUv, vec2 corner, vec2 lightCoord, vec3 position) {
    gl_PrimitiveShadingRateEXT = 0;
    // 0 while the row is off
    if (LiteFeatureValuesB.w <= 0.0) {
        return;
    }
    vec3 light = lite_sample_lightmap(u_LightTex, lightCoord).rgb;
    // the wisps of the mist are too fine to matter here
    lite_given_wisps = 1.0;
    float shown = max(light.r, max(light.g, light.b)) * lite_fog_passes(position, lite_feature(LITE_FEATURE_LITE_FOG));
    float enough = LiteFeatureValuesB.w * mix(0.5, 1.0, smoothstep(LITE_COARSE_NEAR, LITE_COARSE_FAR, length(position)));
    if (shown < enough && lite_is_dull(lite_vegetation_material(atlasUv, corner))) {
        gl_PrimitiveShadingRateEXT = gl_ShadingRateFlag2VerticalPixelsEXT | gl_ShadingRateFlag2HorizontalPixelsEXT;
    }
}

#else

void lite_pass_shading_rate(vec2 atlasUv, vec2 corner, vec2 lightCoord, vec3 position) {
}

#endif

#endif
