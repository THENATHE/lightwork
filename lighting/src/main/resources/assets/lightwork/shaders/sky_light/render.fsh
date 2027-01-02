#version 460
#extension GL_ARB_separate_shader_objects : require
// Rays to the sun, for devices with ray tracing only. Extensions have to come before anything else.
#ifdef LIGHTWORK_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <sodium:globals.glsl>
#include <lightwork:pixel_alignment.glsl>
#include <lightwork:light_fog.glsl>
#include <lightwork:water_mask.glsl>
#include <lightwork:sky_light.glsl>
#include <lightwork:sky_shadow_term.glsl>
#include <lightwork:surface_shading.glsl>
#include <lightwork:covered_sprite.glsl>
#include <lightwork:lighting.glsl>
#include <lightwork:smooth_gradients.glsl>
#ifdef LAYERS
#include <lightwork:entity_layers.glsl>
#endif
#ifdef SHEEN_ONLY
// no sun of its own, so what it reflects of the sun goes by the shadows that Lightwork has
#include <lightwork:shadow.glsl>
#include <lightwork:material.glsl>
#endif

layout(location = 0) in vec3 v_ShadowPosition;
layout(location = 1) in vec3 v_ViewPosition;
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_SkyLevel;
layout(location = 5) in float v_Fade;
#ifdef TERRAIN
layout(location = 6) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
layout(location = 10) in vec3 v_StillPosition;
#else
#define v_StillPosition v_ViewPosition
#endif

uniform sampler2D u_BlockTex;

#ifdef TERRAIN
#include <lightwork:terrain_colour.glsl>
#ifdef FAUX_PBR
#include <lightwork:light_post/highlights.glsl>
#endif
#endif

#ifdef TRANSLUCENT
#include <lightwork:clouds/cloud_shade.glsl>
#endif

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_StillPosition);
    vec3 positionDy = dFdy(v_StillPosition);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
#ifndef SHEEN_ONLY
    vec2 blockTexSize = vec2(textureSize(u_BlockTex, 0));
    vec3 shadowPosition = lightwork_locked(LIGHTWORK_LOCK_SHADOWS)
            ? alignPixel(blockTexSize, v_TexCoord, v_ShadowPosition, texCoordDx, texCoordDy, dFdx(v_ShadowPosition), dFdy(v_ShadowPosition))
            : v_ShadowPosition;
#endif
    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);
#ifdef SHEEN_ONLY
    float diffuse = 0.0;
#else
    float diffuse = dot(normal, u_LightDir.xyz);
#endif

    float visibility = lightFogFade(v_ViewPosition) * v_Fade;
#ifdef SHEEN_ONLY
    vec3 lockedPosition = lightwork_shadow_position(v_StillPosition, normal, v_TexCoord, vec2(textureSize(u_BlockTex, 0)));
#endif

#ifdef SURFACE_DEPTH
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, v_StillPosition, positionDx, positionDy, normal);
    vec2 texCoord = depth.texCoord;
#else
#define texCoord v_TexCoord
#endif
#if defined(FAUX_PBR) || defined(RELIEF)
    Surface surface = readSurface(texCoord, texCoordDx, texCoordDy, positionDx, positionDy);
#endif

    fragColor = vec4(0.0);
#ifdef RELIEF
    fragColor.a = 1.0; // what is there is multiplied by it
#endif

#ifdef TRANSLUCENT
    // seen from the other side, light shines through
    diffuse = abs(diffuse);
#endif

    if (isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
        return;
    }

#ifdef LAYERS
    if (isUnderLayer(u_LightDir.w)) {
        return;
    }
#endif

    if (v_SkyLevel <= 0.0 || visibility <= 0.0 || isInWaterMask()) {
        return;
    }
#ifndef FAUX_PBR
    // faces turned away from the light still reflect the sky
    if (diffuse <= 0.0) {
        return;
    }
#endif

#ifdef TERRAIN
    vec4 faceColor = lightwork_ease_corner_shade(v_Color);
#else
    vec4 faceColor = v_Color;
#endif
    vec4 color = textureGrad(u_BlockTex, texCoord, texCoordDx, texCoordDy) * faceColor;
#ifdef TERRAIN
    bool isBuried = coverTerrain(color, faceColor, v_StillPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
#endif
#ifdef LAYERS
    color = withLayersBelow(color, u_LightDir.w);
#endif
#ifdef SURFACE_DEPTH
#ifdef TERRAIN
    if (isBuried) {
        flatten(depth);
    }
#endif
#ifdef RELIEF_EDGES
    // the terrain isn't there
    if (depth.isOpen) {
        return;
    }
#endif
    // as the terrain's own shader has it, whose colour this light is added to
    color.rgb *= reliefForm(depth, RELIEF_SKY);
#endif

#ifdef SHEEN_ONLY
    vec3 shadow = vec3(0.0); // looked up where there is a highlight
#else
    vec3 shadow = skyLightShadow(shadowPosition, int(u_Origin.w));
#endif

#ifdef FAUX_PBR
    vec3 toCamera = -normalize(v_StillPosition);
    float opacity = min(textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy).a * v_Color.a * 2.0, 1.0);
    Surface shiny = coverSurface(surface, isBuried);
    LightworkSurface shown = LightworkSurface(v_StillPosition, normal, v_TexCoord, vec2(textureSize(u_BlockTex, 0)), v_LightCoord, lightwork_material(v_TexCoord),
            max(shadow.r, max(shadow.g, shadow.b)), lightwork_light_facing(normal), LIGHTWORK_SURFACE_TERRAIN);

    // under a roof only a part of the sky can be seen
    vec3 shine = skySheen(shiny, normal, toCamera) * v_SkyLevel * v_SkyLevel * (1.0 - lightwork_mirrored_share(shown)) * opacity;

    if (dot(normal, u_LightDir.xyz) > 0.0) {
        vec3 reflected = highlight(shiny, normal, toCamera, u_LightDir.xyz, color.rgb) * v_SkyLevel * u_LightColor.rgb * opacity;
#ifdef SHEEN_ONLY
        // without any shadows there is no telling where the light gets
        if (lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) && max(reflected.r, max(reflected.g, reflected.b)) > 0.002) {
            shown.shadow = lightwork_shadow_visibility(lockedPosition, normal);
            shadow = vec3(shown.shadow);
        }
#endif
#ifdef TRANSLUCENT
        reflected *= lightwork_cloud_shade(v_ViewPosition).y;
#endif
        shine += lightwork_unshown(reflected * shadow, u_LightDir.xyz, shown, color.a);
    }

    fragColor.rgb = shine * visibility;
#endif

#ifndef SHEEN_ONLY
    if (diffuse <= 0.0) {
        return;
    }

#ifdef RELIEF
#ifdef TERRAIN
    if (isBuried) {
        flatten(surface);
    }
#endif
#ifdef SURFACE_DEPTH
    float relief = applyRelief(surface, depth, normal, u_LightDir.xyz, reliefShadow(depth, normal, u_LightDir.xyz), diffuse);
#else
    float relief = applyRelief(surface, normal, u_LightDir.xyz, diffuse);
#endif
    float brightness = max(u_LightColor.r, max(u_LightColor.g, u_LightColor.b)) * 3.0;
    fragColor.a = rakedShade(relief, brightness * max(shadow.r, max(shadow.g, shadow.b)) * v_SkyLevel * color.a * visibility);
#endif

    float darkness = LightworkShadowParams.x;
    vec3 light = color.rgb * diffuse * v_SkyLevel * u_LightColor.rgb;
    // what the terrain below would look like without its shadow
    vec3 unshaded = color.rgb * lightwork_sunlit_tint() * (v_SkyLevel * LightworkSunColor.a);
    // an End flash keeps its own colour
    if (lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) && !lightwork_feature(LIGHTWORK_FEATURE_SKYLESS)) {
        light = lightwork_realtime_sunlight(light, color.rgb, unshaded, 0.0);
    }
    light *= mix(vec3(1.0), shadow, darkness);

#ifdef TRANSLUCENT
    // the clouds' shadows are laid on the land before anything translucent is drawn
    light *= lightwork_cloud_shade(v_ViewPosition).x;
#endif

    fragColor.rgb = light * color.a * visibility;
#ifdef FAUX_PBR
    fragColor.rgb += shine * visibility;
#endif
#endif
    fragColor.rgb = lightwork_smooth_gradient(fragColor.rgb, 0.75);
}
