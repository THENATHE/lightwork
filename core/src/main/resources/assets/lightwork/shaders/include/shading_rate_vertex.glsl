#ifndef LIGHTWORK_SHADING_RATE_VERTEX_GLSL
#define LIGHTWORK_SHADING_RATE_VERTEX_GLSL

// The vertex side of shading_rate.glsl, which picks the faces. The host asks for GL_EXT_fragment_shading_rate at its top.
#ifdef LIGHTWORK_COARSE_FACES
#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:lightmap.glsl>
#include <lightwork:hooks/vegetation.glsl>
#include <lightwork:skyfog/atmosphere.glsl>

uniform sampler2D u_LightTex;

// Up to here from the camera, in blocks, a face has to be half as light, as an edge in its texture is long there.
const float LIGHTWORK_COARSE_NEAR = 4.0;
const float LIGHTWORK_COARSE_FAR = 24.0;

// Whatever glows, glints or mirrors shows in the dark as well.
bool lightwork_is_dull(int material) {
    return material == LIGHTWORK_MATERIAL_DEFAULT || material == LIGHTWORK_MATERIAL_FARMLAND || material == LIGHTWORK_MATERIAL_SNOW
        || material == LIGHTWORK_MATERIAL_SAND || lightwork_material_is_foliage(material);
}

// atlasUv and corner are as for lightwork_vegetation_material, lightCoord is the game's and position is relative to the camera.
// One vertex of each triangle has the last word.
void lightwork_pass_shading_rate(vec2 atlasUv, vec2 corner, vec2 lightCoord, vec3 position) {
    gl_PrimitiveShadingRateEXT = 0;
    // 0 while the row is off
    if (LightworkFeatureValuesB.w <= 0.0) {
        return;
    }
    vec3 light = lightwork_sample_lightmap(u_LightTex, lightCoord).rgb;
    // the wisps of the mist are too fine to matter here
    lightwork_given_wisps = 1.0;
    float shown = max(light.r, max(light.g, light.b)) * lightwork_fog_passes(position, lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG));
    float enough = LightworkFeatureValuesB.w * mix(0.5, 1.0, smoothstep(LIGHTWORK_COARSE_NEAR, LIGHTWORK_COARSE_FAR, length(position)));
    if (shown < enough && lightwork_is_dull(lightwork_vegetation_material(atlasUv, corner))) {
        gl_PrimitiveShadingRateEXT = gl_ShadingRateFlag2VerticalPixelsEXT | gl_ShadingRateFlag2HorizontalPixelsEXT;
    }
}

#else

void lightwork_pass_shading_rate(vec2 atlasUv, vec2 corner, vec2 lightCoord, vec3 position) {
}

#endif

#endif
