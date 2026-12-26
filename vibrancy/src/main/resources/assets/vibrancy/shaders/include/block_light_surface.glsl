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
#include <litelights:smooth_gradients.glsl>
#ifdef LAYERS
#include <vibrancy:entity_layers.glsl>
#endif

layout(location = 0) in vec3 v_Position; // relative to the light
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
#ifdef HELD
#include <vibrancy:held_lights.glsl>
#include <vibrancy:shadow_darkness.glsl>
#endif

layout(location = 0) out vec4 fragColor;

// Rays go by how bright the light is, and relief also changes what is in shadow
#if defined(SHADOW_MAPS) && !defined(RELIEF) && !defined(HELD)
#define SHADOW_FIRST
#endif

// What getting to the surface or not does to the light, once all of the rest is known
struct Shadow {
    vec3 light; // how much of the lamp gets there
    float diffuse;
    float relief; // what the relief of the texture leaves of the light that was there before
};

// Lamps are drawn one after the other here. Each has a grain of its own, or that of many would add up.
float grainPhase() {
#ifdef TERRAIN
    vec3 lamp = u_Origin.xyz + u_LightPosition.xyz;
#else
    vec3 lamp = u_LightPosition.xyz + LiteCameraFraction.xyz;
#endif
    ivec3 block = (LiteCameraBlock.xyz + ivec3(floor(lamp))) & 63;
    return fract(dot(vec3(block), vec3(0.8191725, 0.6710436, 0.5497005)));
}

// Writes what the light adds without any shadow, and hands out the shadow
Shadow lightSurface() {
    float lightRadius = u_Origin.w;
    Shadow found = Shadow(vec3(1.0), 1.0, 1.0);

    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_Position);
    vec3 positionDy = dFdy(v_Position);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
#ifdef TERRAIN
    vec3 stillPosition = v_Position + (u_LightPosition.xyz + u_Origin.xyz - u_CameraOffset); // relative to the camera
#else
#define stillPosition v_ViewPosition
#endif

    fragColor = vec4(0.0);
#ifdef RELIEF
    fragColor.a = 1.0; // what is there is multiplied by it
#endif

    // Most of what is drawn for a light is out of its reach, so this comes before anything that reads a texture. One texel of
    // slack, alignPixel can move the position by that much.
    if (dot(v_Position, v_Position) > (lightRadius + 0.1) * (lightRadius + 0.1)) {
        return found;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return found;
    }
#endif

    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);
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

#ifndef HELD
    // Held lights bring the game's part of the light along, which goes around corners to these faces.
    if (diffuse <= 0.0) {
        return found;
    }
#endif

    if (isInWaterMask() || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
        return found;
    }

#ifdef HELD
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
    Relief depth = findRelief(v_TexCoord, texCoordDx, texCoordDy, stillPosition, positionDx, positionDy, normal);
    alignedPosition = depth.strength > 0.0 ? position + depth.shift : alignedPosition;
    vec2 texCoord = depth.texCoord;
#else
#define texCoord v_TexCoord
#endif
    // the light is the texel's own either way: only where its shadow is looked up follows Pixel-locked shadows
    vec3 shadowPosition = lite_shadows_at_texels() ? alignedPosition : position;
#ifdef SURFACE_DEPTH
    // relief shows another texel here than the one under the pixel, and the shadow has to be that one's
    shadowPosition = depth.strength > 0.0 ? alignedPosition : shadowPosition;
#endif
    float distanceToLight = length(alignedPosition);

    if (distanceToLight >= lightRadius) {
        return found;
    }

#ifdef SHADOW_FIRST
    // a map is quicker to read than everything the surface is made of, none of which matters in the dark
    vec3 shadow = blockLightShadow(shadowPosition, litNormal, lightRadius, 1.0, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));

    if (shadow == vec3(0.0) && LiteShadowParams.x >= 1.0) {
        return found;
    }
#endif

    float visibility = lightFogFade(v_ViewPosition) * v_Fade;

    if (visibility <= 0.0) {
        return found;
    }

#ifdef TERRAIN
    vec4 faceColor = lite_ease_corner_shade(v_Color);
#else
    vec4 faceColor = v_Color;
#endif
    vec4 color = textureGrad(u_BlockTex, texCoord, texCoordDx, texCoordDy) * faceColor;
#ifdef TERRAIN
    bool isBuried = coverTerrain(color, faceColor, stillPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
#endif
#ifdef LAYERS
    color = withLayersBelow(color, u_Surface.y);
#endif

    vec3 cameraToFrag = stillPosition + (alignedPosition - position);

#if defined(FAUX_PBR) || defined(RELIEF)
    Surface surface = readSurface(texCoord, texCoordDx, texCoordDy, positionDx, positionDy);
    vec3 toLight = -alignedPosition / distanceToLight;
#endif
#if defined(FAUX_PBR) && defined(TERRAIN)
    Surface shiny = coverSurface(surface, isBuried);
#elif defined(FAUX_PBR)
    Surface shiny = surface;
#endif
#ifdef RELIEF_EDGES
    // the terrain isn't there
    if (depth.isOpen && !isBuried) {
        return found;
    }
#endif
#if defined(RELIEF) && defined(TERRAIN)
    if (isBuried) {
#ifdef SURFACE_DEPTH
        flatten(depth);
#endif
        flatten(surface);
    }
#endif
    float towardsLight = diffuse;
#ifdef SURFACE_DEPTH
    color.rgb *= reliefForm(depth, toLight);
#endif
#if defined(SURFACE_DEPTH)
    float relief = applyRelief(surface, depth, normal, toLight, diffuse);
#elif defined(RELIEF)
    float relief = applyRelief(surface, normal, toLight, diffuse);
#endif

#ifdef RELIEF
    float falloff = 1.0 - distanceToLight / lightRadius;
    float shade = rakedShade(relief, falloff * max(u_LightColor.r, max(u_LightColor.g, u_LightColor.b)) * color.a * visibility);
#else
    const float shade = 1.0;
#endif

    vec3 reflected = normalize(reflect(cameraToFrag, normal)) * distanceToLight;
    float specularDistance = distance(-alignedPosition, reflected);
    float material = textureGrad(u_MaterialTex, texCoord, texCoordDx, texCoordDy).r;
#ifdef TERRAIN
    material = isBuried ? 0.0 : material;
#endif
    float specular = 0.5 + 2.0 * exp(-specularDistance * u_Surface.z) * material * u_LightColor.w;

    vec3 light = (1.0 - distanceToLight / lightRadius) * max(diffuse, 0.0) * specular * u_LightColor.rgb;
#ifdef HELD
    // the game takes the light of a face from the block in front of it
    light += heldLight(int(u_Held.x), stillPosition + litNormal * 0.5, v_LightCoord) * u_Held.y * shade;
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
    // hollows can be too dark to count, but still have to know whether the light gets there
    brightness = max(brightness, 1.0 - shade);
#endif

    found.diffuse = towardsLight;
    found.relief = shade;

    if (brightness >= 0.5 / 255.0 && diffuse > 0.0) {
#ifdef SHADOW_FIRST
        found.light = shadow;
#else
        found.light = blockLightShadow(shadowPosition, litNormal, lightRadius, brightness, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));
#endif
    }

    return found;
}

void main() {
#ifdef RAY_QUERY
    vec3 normal = stillNormal(dFdx(v_Position), dFdy(v_Position), dFdx(v_ViewPosition), dFdy(v_ViewPosition), v_ViewPosition);
    startSharing(v_Position, normal, v_TexCoord, vec2(textureSize(u_BlockTex, 0)), int(u_LightPosition.w));
#endif
    Shadow shadow = lightSurface();
#ifdef RAY_QUERY
    shadow.light = sharedWithSquare(shadow.light, int(u_LightPosition.w));
#endif

#ifdef HELD
    // the light goes around things as that of the game does around those near a lamp, but not through walls
    float left = mix(1.0 - LiteShadowParams.x, leftInShadow(), u_Held.z);
    float turned = smoothstep(0.0, 0.1, shadow.diffuse);
    fragColor.rgb *= mix(vec3(left), vec3(1.0), mix(vec3(TURNED_AWAY * u_Held.z), shadow.light, turned));
#else
    fragColor.rgb *= mix(vec3(1.0), shadow.light, LiteShadowParams.x);
#endif
    fragColor.rgb = lite_smooth_light(fragColor.rgb, grainPhase());
#ifdef RELIEF
    fragColor.a = mix(1.0, shadow.relief, max(shadow.light.r, max(shadow.light.g, shadow.light.b)));
#endif
}
