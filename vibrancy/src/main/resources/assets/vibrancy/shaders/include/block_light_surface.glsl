// The fragment shader of block lights. Ray queries need a newer GLSL version than anything else, which has to be in the first
// line of the file, so there are two files with this in it.
#include <sodium:globals.glsl>
#include <vibrancy:block_light.glsl>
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

layout(location = 0) in vec3 v_Position; // relative to the light
layout(location = 1) in vec3 v_ViewPosition; // relative to the camera
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_Fade;
#if defined(TERRAIN) || defined(DARKEN)
layout(location = 5) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level
#endif

uniform sampler2D u_BlockTex;
uniform sampler2D u_MaterialTex;

#ifdef TERRAIN
#include <vibrancy:terrain_colour.glsl>
#endif
#ifdef HELD
#include <vibrancy:held_lights.glsl>
#endif

layout(location = 0) out vec4 fragColor;

// Rays go by how bright the light is, and relief also changes what is in shadow
#if defined(SHADOW_MAPS) && !defined(RELIEF) && !defined(DARKEN)
#define SHADOW_FIRST
#endif

#ifdef DARKEN
// What Extra darkness leaves of a surface in a lamp's shadow. The game lights the whole surroundings of a lamp, shadows or
// not, so this takes from what is there: only from the light of blocks, as far as the lamp lights the place, and with the
// same step per percent as the shadows of the sun (LiteLights' ShadowDepth, which keeps 0.54 of the light at 0 %).
float darkened(float shadow, float reached) {
    float left = (1.0 - LiteShadowParams.y) / 0.54;
    vec2 level = clamp(v_LightCoord / 240.0, 0.0, 1.0);
    float ofBlocks = level.x * (1.0 - level.y * LiteSunColor.a);
    float lamp = min(max(u_LightColor.r, max(u_LightColor.g, u_LightColor.b)) * 2.0, 1.0) * smoothstep(0.0, 0.5, reached);
    return 1.0 - (1.0 - left) * LiteShadowParams.x * (1.0 - shadow) * ofBlocks * lamp;
}
#endif

void main() {
    float lightRadius = u_Origin.w;

    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    vec3 positionDx = dFdx(v_ViewPosition);
    vec3 positionDy = dFdy(v_ViewPosition);

    fragColor = vec4(0.0);
#if defined(RELIEF) || defined(DARKEN)
    fragColor.a = 1.0; // what is there is multiplied by it
#endif

    // Most of what is drawn for a light is out of its reach, so this comes before anything that reads a texture. One texel of
    // slack, alignPixel can move the position by that much.
    if (dot(v_Position, v_Position) > (lightRadius + 0.1) * (lightRadius + 0.1)) {
        return;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return;
    }
#endif

    vec3 normal = faceNormal(positionDx, positionDy, v_ViewPosition);
    float diffuse = dot(normal, normalize(-v_Position));
    vec3 litNormal = normal;

#if defined(TRANSLUCENT) || defined(HELD)
#ifdef TRANSLUCENT
    const bool isLitThrough = true;
#else
    // plants are, and the game's light has no sides on anything
    bool isLitThrough = max(abs(normal.x), max(abs(normal.y), abs(normal.z))) < 0.95;
#endif
    // seen from the other side, light shines through
    if (diffuse < 0.0 && isLitThrough) {
        diffuse = -diffuse;
        litNormal = -normal;
    }
#endif

    if (diffuse <= 0.0 || isInWaterMask() || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
        return;
    }

#if defined(DARKEN) || defined(HELD)
    // far enough in front for the pixels of a shadow map: where light grazes a surface they are long, and mistakes that
    // don't show in the little light that is added there would show in this
    const float offset = 0.05;
#else
    // barely in front of the surface, so that rounding can't put it behind
    const float offset = 1e-3;
#endif
    vec3 position = v_Position + litNormal * offset;
    vec3 alignedPosition = alignPixel(vec2(textureSize(u_BlockTex, 0)), v_TexCoord, position, texCoordDx, texCoordDy, positionDx, positionDy);
#ifdef SURFACE_DEPTH
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, v_ViewPosition, positionDx, positionDy, normal);
    alignedPosition = depth.strength > 0.0 ? position + depth.shift : alignedPosition;
    vec2 texCoord = depth.texCoord;
#else
#define texCoord v_TexCoord
#endif
    float distanceToLight = length(alignedPosition);

    if (distanceToLight >= lightRadius) {
        return;
    }

#ifdef SHADOW_FIRST
    // a map is quicker to read than everything the surface is made of, none of which matters in the dark
    vec3 shadow = blockLightShadow(alignedPosition, litNormal, lightRadius, 1.0, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));

    if (shadow == vec3(0.0) && LiteShadowParams.x >= 1.0) {
        return;
    }
#endif

    float visibility = lightFogFade(v_ViewPosition) * v_Fade;

    if (visibility <= 0.0) {
        return;
    }

#ifdef DARKEN
    float reached = 1.0 - distanceToLight / lightRadius;
    vec3 reaching = blockLightShadow(alignedPosition, litNormal, lightRadius, reached, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));
    // holes in leaves and models show what is behind them, which has shadows of its own
    vec4 shown = textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy);
#ifdef LAYERS
    shown = withLayersBelow(shown, u_Surface.y);
#endif
    float isThere = step(0.1, shown.a);
    fragColor.a = mix(1.0, darkened(max(reaching.r, max(reaching.g, reaching.b)), reached), visibility * isThere * smoothstep(0.0, 0.1, diffuse));
    return;
#endif

    vec4 color = textureGrad(u_BlockTex, texCoord, texCoordDx, texCoordDy) * v_Color;
#ifdef TERRAIN
    bool isBuried = coverTerrain(color, v_Color, v_ViewPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
#endif
#ifdef LAYERS
    color = withLayersBelow(color, u_Surface.y);
#endif

    vec3 cameraToFrag = v_ViewPosition + (alignedPosition - position);

#if defined(FAUX_PBR) || defined(RELIEF)
    Surface surface = readSurface(texCoord, texCoordDx, texCoordDy, positionDx, positionDy);
    vec3 toLight = -alignedPosition / distanceToLight;
#endif
#if defined(FAUX_PBR) && defined(TERRAIN)
    Surface shiny = coverSurface(surface, isBuried);
#elif defined(FAUX_PBR)
    Surface shiny = surface;
#endif
#if defined(RELIEF) && defined(TERRAIN)
    if (isBuried) {
#ifdef SURFACE_DEPTH
        flatten(depth);
#endif
        flatten(surface);
    }
#endif
#if defined(SURFACE_DEPTH)
    float relief = applyRelief(surface, depth, normal, toLight, diffuse);
#elif defined(RELIEF)
    float relief = applyRelief(surface, normal, toLight, diffuse);
#endif

    vec3 reflected = normalize(reflect(cameraToFrag, normal)) * distanceToLight;
    float specularDistance = distance(-alignedPosition, reflected);
    float material = textureGrad(u_MaterialTex, texCoord, texCoordDx, texCoordDy).r;
#ifdef TERRAIN
    material = isBuried ? 0.0 : material;
#endif
    float specular = 0.5 + 2.0 * exp(-specularDistance * u_Surface.z) * material * u_LightColor.w;

    vec3 light = (1.0 - distanceToLight / lightRadius) * diffuse * specular * u_LightColor.rgb;
#ifdef HELD
    // the game takes the light of a face from the block in front of it
    light += heldLight(int(u_Held.x), v_ViewPosition + litNormal * 0.5, v_LightCoord) * smoothstep(0.0, 0.1, diffuse) * u_Held.y;
#endif
    fragColor = vec4(color.rgb * light * color.a * visibility, 0.0);
#ifdef RELIEF
    fragColor.a = 1.0;
#endif

#ifdef FAUX_PBR
    // reflected by the side that is seen, however clear the block is
    if (dot(normal, toLight) > 0.0) {
        float opacity = min(color.a * 2.0, 1.0);
        vec3 shine = highlight(shiny, normal, -normalize(cameraToFrag), toLight, color.rgb);
        fragColor.rgb += shine * (1.0 - distanceToLight / lightRadius) * u_LightColor.rgb * opacity * visibility;
    }
#endif

    // anything less rounds to nothing when it is added to the 8 bit colour of the screen, so its shadow can't be seen either
    float brightness = max(fragColor.r, max(fragColor.g, fragColor.b));

#ifdef RELIEF
    float falloff = 1.0 - distanceToLight / lightRadius;
    float shade = rakedShade(relief, falloff * max(u_LightColor.r, max(u_LightColor.g, u_LightColor.b)) * color.a * visibility);
    // hollows can be too dark to count, but still have to know whether the light gets there
    brightness = max(brightness, 1.0 - shade);
#endif

    if (brightness >= 0.5 / 255.0) {
#ifndef SHADOW_FIRST
        vec3 shadow = blockLightShadow(alignedPosition, litNormal, lightRadius, brightness, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));
#endif
        fragColor.rgb *= mix(vec3(1.0), shadow, LiteShadowParams.x);
#ifdef RELIEF
        fragColor.a = mix(1.0, shade, max(shadow.r, max(shadow.g, shadow.b)));
#endif
    }
}
