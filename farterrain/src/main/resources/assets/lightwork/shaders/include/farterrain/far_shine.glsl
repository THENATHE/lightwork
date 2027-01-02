#ifndef LIGHTWORK_FARTERRAIN_FAR_SHINE_GLSL
#define LIGHTWORK_FARTERRAIN_FAR_SHINE_GLSL

// Shiny surfaces: Full on far water and ice. Near terrain has it in the lighting module's light passes, which
// don't draw far land; without this open water would lose its sheen where far terrain begins. The
// same reflections, from the same sky (LightworkShine, com.thenathe.lightwork.api.SkyReflections).

#include <lightwork:light_post/highlights.glsl>
#include <lightwork:light_post/reflections.glsl>

// Before the air, which hides it as it does the water.
void lightwork_far_shine(inout vec4 color, LightworkSurface surface, float roughness) {
    if (LightworkShine[0].w <= 0.0) {
        return;
    }
    vec3 toCamera = -normalize(surface.position);
    vec3 toLight = LightworkShadowLightDirection.xyz;
    float skyLevel = clamp(surface.lightCoord.y / 240.0, 0.0, 1.0);
    LightworkSky sky = LightworkSky(LightworkShine[0].rgb, LightworkShine[1].rgb, LightworkShine[2], toLight);
    vec3 shine = lightwork_shine_sky(surface.normal, vec3(0.0), roughness, toCamera, sky)
        * (skyLevel * skyLevel * (1.0 - lightwork_mirrored_share(surface)) * LightworkShine[0].w);
    if (lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) && dot(surface.normal, toLight) > 0.0) {
        vec3 highlight = lightwork_shine_highlight(surface.normal, vec3(0.0), roughness, toCamera, toLight, color.rgb)
            * LightworkShine[3].rgb * (surface.shadow * lightwork_cloud_shade(surface.position).y * skyLevel * LightworkShine[0].w);
        shine += lightwork_unshown(highlight, toLight, surface, color.a);
    }
    // Added to what is seen, but the blend only lets the water's own share through.
    color.rgb += shine * (1.0 - clamp(color.rgb, 0.0, 1.0)) / max(color.a, 0.05);
}

#endif
