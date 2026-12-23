#ifndef LITELIGHTS_FARTERRAIN_FAR_SHINE_GLSL
#define LITELIGHTS_FARTERRAIN_FAR_SHINE_GLSL

// Shiny surfaces: Full on far water and ice. Near terrain has it in Vibrancy's light passes, which
// don't draw far land; without this open water would lose its sheen where far terrain begins. The
// same reflections, from the same sky (LiteShine, com.thenathe.litelights.api.SkyReflections).

#include <litelights:light_post/highlights.glsl>
#include <litelights:light_post/reflections.glsl>

// Before the air, which hides it as it does the water. texelsPerBlock is the near water's (lite_mirror_grid),
// or 1 where the water is drawn too far away for its pixels to show.
void lite_far_shine(inout vec4 color, LiteSurface surface, float roughness, float texelsPerBlock) {
    if (LiteShine[0].w <= 0.0) {
        return;
    }
    vec3 toCamera = -normalize(surface.position);
    vec3 toLight = LiteShadowLightDirection.xyz;
    float skyLevel = clamp(surface.lightCoord.y / 240.0, 0.0, 1.0);
    LiteSky sky = LiteSky(LiteShine[0].rgb, LiteShine[1].rgb, LiteShine[2], toLight);
    vec3 shine = lite_shine_sky(surface.normal, vec3(0.0), roughness, toCamera, sky)
        * (skyLevel * skyLevel * (1.0 - lite_mirrored_share(surface)) * LiteShine[0].w);
    if (lite_feature(LITE_FEATURE_SHADOWS) && dot(surface.normal, toLight) > 0.0) {
        vec3 highlight = lite_shine_highlight(surface.normal, vec3(0.0), roughness, toCamera, toLight, color.rgb)
            * LiteShine[3].rgb * (surface.shadow * lite_cloud_shade(surface.position).y * skyLevel * LiteShine[0].w);
        shine += lite_unshown(highlight, toLight, surface, texelsPerBlock, color.a);
    }
    // Added to what is seen, but the blend only lets the water's own share through.
    color.rgb += shine * (1.0 - clamp(color.rgb, 0.0, 1.0)) / max(color.a, 0.05);
}

#endif
