// Added to Sodium's terrain fragment shader, see AmbientTerrain. Takes over the game's light from the vertex shader.
#ifndef OIT_ALPHA_ONLY
#include <lightwork:pixel_alignment.glsl>

layout(location = 5) in vec3 v_AmbientView;
#ifdef SMOOTH_LIGHT
layout(location = 6) in vec2 v_AmbientCoord;
#else
layout(location = 6) in vec3 v_AmbientLight;
#endif
#if defined(SMOOTH_LIGHT) || defined(BOUNCED_LIGHT)
layout(location = 4) in vec3 v_AmbientPosition;
layout(location = 7) flat in vec3 v_AmbientTile;

#include <lightwork:ambient_lookup.glsl>
#endif
#ifdef SURFACE_DEPTH
#include <lightwork:relief.glsl>

void showDepth(inout vec4 color, sampler2D blockTexture, vec2 texCoord, vec4 tint) {
    vec3 viewDx = dFdx(v_AmbientView);
    vec3 viewDy = dFdy(v_AmbientView);
    vec2 texCoordDx = dFdx(texCoord);
    vec2 texCoordDy = dFdy(texCoord);
    vec3 normal = faceNormal(viewDx, viewDy, v_AmbientView);
    Relief relief = findRelief(texCoord, texCoordDx, texCoordDy, v_AmbientView, viewDx, viewDy, normal);
    showRelief(color, relief, blockTexture, texCoord, texCoordDx, texCoordDy, tint, normal);
#ifdef RELIEF_EDGES

    if (relief.isOpen) {
        discard;
    }
#endif
}
#endif

#ifdef SMOOTH_LIGHT
uniform sampler2D u_LightTex;

vec3 smoothLight(vec3 normal) {
    float gain;
    vec2 coord = roundLight(v_AmbientCoord, normal, v_AmbientView, gain);
    vec3 light = textureLod(u_LightTex, coord, 0.0).rgb;

    if (gain != 1.0) {
        vec3 withoutLamps = textureLod(u_LightTex, vec2(8.0 / 256.0, coord.y), 0.0).rgb;
        light = withoutLamps + (light - withoutLamps) * gain;
    }

    return light;
}
#endif

vec3 ambientLight() {
    vec3 normal = faceNormal(dFdx(v_AmbientView), dFdy(v_AmbientView), v_AmbientView);

#ifdef SMOOTH_LIGHT
    vec3 light = smoothLight(normal);
#else
    vec3 light = v_AmbientLight;
#endif

#ifdef BOUNCED_LIGHT
    light = addBouncedLight(light, bouncedLight(normal, v_AmbientView), normal, 1.0);
#endif

    return light;
}
#endif
