#include <lightwork:terrain_parts.glsl>
#include <lightwork:skyfog/atmosphere.glsl>

// Light is added on top of terrain that already has fog, so it has to fade out by the same amount
float lightFogFade(vec3 viewPosition) {
#ifdef LIGHTWORK_TERRAIN_FOG
    return lightwork_fog_passes(viewPosition, lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG));
#else
    return lightwork_fog_passes(viewPosition, false);
#endif
}
