#version 330
#extension GL_ARB_separate_shader_objects : require

// All lamps with shadow maps in one go. Everything about a single lamp is as in block_light_surface.glsl, and it is
// rounded by itself like on the screen. Graphics cards don't round quite like round() there, so the last digit can differ. What the
// surface looks like is only read once, and not at all where no light arrives.
#include <sodium:globals.glsl>
#include <vibrancy:lamps_together.glsl>
#include <vibrancy:lamp_grid.glsl>
#include <vibrancy:pixel_alignment.glsl>
#include <vibrancy:light_fog.glsl>
#include <vibrancy:water_mask.glsl>
#include <vibrancy:shadow_term.glsl>
#include <vibrancy:surface_shading.glsl>
#include <vibrancy:covered_sprite.glsl>
#include <litelights:frame.glsl>
#ifdef LAYERS
#include <vibrancy:entity_layers.glsl>
#endif

layout(location = 0) in vec3 v_Position; // relative to u_Origin, where it is without wind
layout(location = 1) in vec3 v_ViewPosition; // relative to the camera
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_Fade;
#ifdef TERRAIN
layout(location = 5) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
#endif

uniform sampler2D u_BlockTex;
uniform sampler2D u_MaterialTex;

#ifdef TERRAIN
#include <vibrancy:terrain_colour.glsl>
#endif

layout(location = 0) out vec4 fragColor;

// anything less rounds to nothing when it is added to the 8 bit colour of the screen
const float LEAST_VISIBLE = 0.5 / 255.0;

// Added one after the other, each lamp would be rounded by itself, and the faintest ones would never show however many there are.
vec3 asOnScreen(vec3 light) {
#ifdef EIGHT_BITS
    return round(light * 255.0) / 255.0;
#else
    return light;
#endif
}

void main() {
    fragColor = vec4(0.0);

    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    vec3 positionDx = dFdx(v_ViewPosition);
    vec3 positionDy = dFdy(v_ViewPosition);

    int list = findLamps(v_Position + u_Origin.xyz);

    if (list == 0 || isInWaterMask()) {
        return;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return;
    }
#endif

    vec3 normal = faceNormal(positionDx, positionDy, v_ViewPosition);
    // to the middle of the texel
    vec3 shift = alignPixel(vec2(textureSize(u_BlockTex, 0)), v_TexCoord, vec3(0.0), texCoordDx, texCoordDy, positionDx, positionDy);
    vec3 cameraToFrag = v_ViewPosition + shift;
    vec3 reflected = normalize(reflect(cameraToFrag, normal));

    bool isRead = false;
    vec4 color = vec4(0.0);
    float material = 0.0;
    float visibility = 0.0;
#ifdef FAUX_PBR
    Surface shiny;
#endif

    int count = readLampList(list);

    for (int place = list + 1; place <= list + count; place++) {
        int index = readLampList(place);
        Lamp lamp = readLamp(index);
        vec3 lightToFrag = v_Position - (lamp.position - u_Origin.xyz);

        // one texel of slack, alignPixel can move the position by that much
        if (lamp.radius <= 0.0 || dot(lightToFrag, lightToFrag) > (lamp.radius + 0.1) * (lamp.radius + 0.1)) {
            continue;
        }

        float diffuse = dot(normal, normalize(-lightToFrag));
        vec3 litNormal = normal;

#ifdef TRANSLUCENT
        // seen from the other side, light shines through
        if (diffuse < 0.0) {
            diffuse = -diffuse;
            litNormal = -normal;
        }
#endif

        if (diffuse <= 0.0) {
            continue;
        }

        // barely in front of the surface, so that rounding can't put it behind
        vec3 position = lightToFrag + litNormal * 1e-3 + shift;
        float distanceToLight = length(position);

        if (distanceToLight >= lamp.radius) {
            continue;
        }

        float falloff = 1.0 - distanceToLight / lamp.radius;

#if defined(EIGHT_BITS) && !defined(FAUX_PBR)
        // the most it can be on a white surface, and as much again to be safe
        if (falloff * diffuse * (0.5 + 2.0 * u_Surface.w) * max(lamp.color.r, max(lamp.color.g, lamp.color.b)) < LEAST_VISIBLE * 0.5) {
            continue;
        }
#endif

        if (!isRead) {
            isRead = true;
            visibility = lightFogFade(v_ViewPosition) * v_Fade;

            if (visibility <= 0.0 || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
                return;
            }

            color = textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy) * v_Color;
            material = textureGrad(u_MaterialTex, v_TexCoord, texCoordDx, texCoordDy).r;
#ifdef FAUX_PBR
            shiny = readSurface(v_TexCoord, texCoordDx, texCoordDy, positionDx, positionDy);
#endif
#ifdef TERRAIN
            bool isBuried = coverTerrain(color, v_Color, v_ViewPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
            material = isBuried ? 0.0 : material;
#ifdef FAUX_PBR
            shiny = coverSurface(shiny, isBuried);
#endif
#endif
#ifdef LAYERS
            color = withLayersBelow(color, u_Surface.y);
#endif
        }

        float specularDistance = distance(-position, reflected * distanceToLight);
        float specular = 0.5 + 2.0 * exp(-specularDistance * u_Surface.z) * material * u_Surface.w;
        vec3 light = color.rgb * (falloff * diffuse * specular * lamp.color) * color.a * visibility;

#ifdef FAUX_PBR
        vec3 toLight = -position / distanceToLight;

        // reflected by the side that is seen, however clear the block is
        if (dot(normal, toLight) > 0.0) {
            float opacity = min(color.a * 2.0, 1.0);
            light += highlight(shiny, normal, -normalize(cameraToFrag), toLight, color.rgb) * falloff * lamp.color * opacity * visibility;
        }
#endif

        float brightness = max(light.r, max(light.g, light.b));

        if (brightness >= LEAST_VISIBLE) {
            vec3 shadow = blockLightShadow(position, litNormal, lamp.radius, brightness, readLightMaps(lamp.flags, readLampPlaces(index)));
            light *= mix(vec3(1.0), shadow, LiteShadowParams.x);
        }

        fragColor.rgb += asOnScreen(light);
    }
}
