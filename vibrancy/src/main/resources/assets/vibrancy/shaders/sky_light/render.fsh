#version 460
#extension GL_ARB_separate_shader_objects : require
// Rays to the sun, for devices with ray tracing only. Extensions have to come before anything else.
#ifdef LITE_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <sodium:globals.glsl>
#include <vibrancy:pixel_alignment.glsl>
#include <vibrancy:light_fog.glsl>
#include <vibrancy:water_mask.glsl>
#include <vibrancy:sky_light.glsl>
#include <vibrancy:sky_shadow_term.glsl>
#include <vibrancy:surface_shading.glsl>
#include <vibrancy:covered_sprite.glsl>
#include <litelights:lighting.glsl>
#ifdef LAYERS
#include <vibrancy:entity_layers.glsl>
#endif
#ifdef SHEEN_ONLY
// no sun of its own, so what it reflects of the sun goes by the shadows that LiteLights has
#define SHARED_SUN
#endif
#ifdef SHARED_SUN
#include <litelights:shadow.glsl>
#include <litelights:material.glsl>
#endif

layout(location = 0) in vec3 v_ShadowPosition;
layout(location = 1) in vec3 v_ViewPosition;
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_SkyLevel;
layout(location = 5) in float v_Fade;
#ifdef TERRAIN
layout(location = 6) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
#endif

uniform sampler2D u_BlockTex;

#ifdef TERRAIN
#include <vibrancy:terrain_colour.glsl>
#ifdef FAUX_PBR
#include <litelights:light_post/highlights.glsl>
#endif
#endif

#ifdef TRANSLUCENT
#include <litelights:clouds/cloud_shade.glsl>
#endif

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    vec3 positionDx = dFdx(v_ViewPosition);
    vec3 positionDy = dFdy(v_ViewPosition);
    vec3 shadowDx = dFdx(v_ShadowPosition);
    vec3 shadowDy = dFdy(v_ShadowPosition);
    vec3 normal = faceNormal(positionDx, positionDy, v_ViewPosition);
#ifdef SHEEN_ONLY
    float diffuse = 0.0;
#else
    float diffuse = dot(normal, u_LightDir.xyz);
#endif

    float visibility = lightFogFade(v_ViewPosition) * v_Fade;
#ifdef SHARED_SUN
    vec3 lockedPosition = lite_shadow_position(v_ViewPosition, normal, v_TexCoord, vec2(textureSize(u_BlockTex, 0)));
#endif

#ifdef SURFACE_DEPTH
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, v_ViewPosition, positionDx, positionDy, normal);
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

    vec4 color = textureGrad(u_BlockTex, texCoord, texCoordDx, texCoordDy) * v_Color;
#ifdef TERRAIN
    bool isBuried = coverTerrain(color, v_Color, v_ViewPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
#endif
#ifdef LAYERS
    color = withLayersBelow(color, u_LightDir.w);
#endif

#ifdef SHARED_SUN
#ifdef SHEEN_ONLY
    vec3 shadow = vec3(0.0); // looked up where there is a highlight
#else
#ifdef TRANSLUCENT
    float facing = 1.0;
#else
    float facing = lite_light_facing(normal);
#endif
#ifdef TERRAIN
    float sway = lite_material_sway(lite_material(v_TexCoord));
#else
    float sway = 0.0;
#endif
    float seen = lite_solid_shadow_visibility(lockedPosition, normal, sway, facing);
    vec3 tint = skyLightTint(lite_sun_fisheye((LiteSunShadowMatrixPrev * vec4(lockedPosition, 1.0)).xyz) * 0.5 + 0.5, int(u_Origin.w));
#ifdef LITE_TRACED_SUN
    tint = mix(tint, lite_tracedSunTint, lite_tracedSunShare);
#endif
    vec3 shadow = seen * tint;
#endif
#else
    vec3 alignedPosition = alignPixel(vec2(textureSize(u_BlockTex, 0)), v_TexCoord, v_ShadowPosition, texCoordDx, texCoordDy, shadowDx, shadowDy);
    vec3 shadow = skyLightShadow(alignedPosition, int(u_Origin.w));
#endif

#ifdef FAUX_PBR
    vec3 toCamera = -normalize(v_ViewPosition);
    float opacity = min(textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy).a * v_Color.a * 2.0, 1.0);
    Surface shiny = coverSurface(surface, isBuried);
    LiteSurface shown = LiteSurface(v_ViewPosition, normal, v_TexCoord, vec2(textureSize(u_BlockTex, 0)), v_LightCoord, lite_material(v_TexCoord),
            max(shadow.r, max(shadow.g, shadow.b)), lite_light_facing(normal), LITE_SURFACE_TERRAIN);

    // under a roof only a part of the sky can be seen
    vec3 shine = skySheen(shiny, normal, toCamera) * v_SkyLevel * v_SkyLevel * (1.0 - lite_mirrored_share(shown)) * opacity;

    if (dot(normal, u_LightDir.xyz) > 0.0) {
        vec3 reflected = highlight(shiny, normal, toCamera, u_LightDir.xyz, color.rgb) * v_SkyLevel * u_LightColor.rgb * opacity;
#ifdef SHEEN_ONLY
        // without any shadows there is no telling where the light gets
        if (lite_feature(LITE_FEATURE_SHADOWS) && max(reflected.r, max(reflected.g, reflected.b)) > 0.002) {
            shown.shadow = lite_shadow_visibility(lockedPosition, normal);
            shadow = vec3(shown.shadow);
        }
#endif
#ifdef TRANSLUCENT
        reflected *= lite_cloud_shade(v_ViewPosition).y;
#endif
        shine += lite_unshown(reflected * shadow, u_LightDir.xyz, shown, lite_mirror_grid(shown, positionDx, positionDy, texCoordDx, texCoordDy), color.a);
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
#ifdef SURFACE_DEPTH
        flatten(depth);
#endif
        flatten(surface);
    }
#endif
#ifdef SURFACE_DEPTH
    float relief = applyRelief(surface, depth, normal, u_LightDir.xyz, diffuse);
#else
    float relief = applyRelief(surface, normal, u_LightDir.xyz, diffuse);
#endif
    float brightness = max(u_LightColor.r, max(u_LightColor.g, u_LightColor.b)) * 3.0;
    fragColor.a = rakedShade(relief, brightness * max(shadow.r, max(shadow.g, shadow.b)) * v_SkyLevel * color.a * visibility);
#endif

    float darkness = LiteShadowParams.x;
    vec3 light = color.rgb * diffuse * v_SkyLevel * u_LightColor.rgb;
#ifdef SHARED_SUN
#ifdef SURFACE_DEPTH
    seen *= reliefShadow(depth, normal, u_LightDir.xyz);
#endif
    // the terrain below has the same shadow, so this goes by what it would look like without
    vec3 unshaded = color.rgb * v_SkyLevel * LiteSunColor.a;
    light = lite_realtime_sunlight(light, unshaded, (1.0 - seen) * smoothstep(-0.05, 0.3, diffuse)) * mix(vec3(1.0), tint, darkness);
#else
    light *= mix(vec3(1.0), shadow, darkness);
#endif

#ifdef TRANSLUCENT
    // the clouds' shadows are laid on the land before anything translucent is drawn
    light *= lite_cloud_shade(v_ViewPosition).x;
#endif

    fragColor.rgb = light * color.a * visibility;
#ifdef FAUX_PBR
    fragColor.rgb += shine * visibility;
#endif
#endif
}
