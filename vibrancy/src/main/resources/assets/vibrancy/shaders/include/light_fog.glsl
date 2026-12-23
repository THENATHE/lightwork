#include <litelights:terrain_parts.glsl>
#include <litelights:skyfog/atmosphere.glsl>

// Light is added on top of terrain that already has fog, so it has to fade out by the same amount
float lightFogFade(vec3 viewPosition) {
#ifdef LITE_TERRAIN_FOG
    return lite_fog_passes(viewPosition, lite_feature(LITE_FEATURE_LITE_FOG));
#else
    return lite_fog_passes(viewPosition, false);
#endif
}
