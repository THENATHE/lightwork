// All lamps with shadow maps in one go. Everything about a single lamp is as in block_light_surface.glsl, and it is
// rounded by itself like on the screen. Graphics cards don't round quite like round() there, so the last digit can differ. What the
// surface looks like is only read once, and not at all where no light arrives.
//
// With SHADES it also takes from the game's light what the shadows of the lamps do, see lamp_shade.glsl. SHADE_ONLY does
// nothing else, for lamps whose light is drawn one by one: their shadows on it have to be there before any of them.
#ifdef SHADE_ONLY
#define SHADES
#endif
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
#include <litelights:smooth_gradients.glsl>
#ifdef SHADES
#include <vibrancy:lamp_shade.glsl>
#endif
#ifdef LAYERS
#include <vibrancy:entity_layers.glsl>
#endif

layout(location = 0) in vec3 v_Position; // relative to u_Origin, where it is without wind
layout(location = 1) in vec3 v_ViewPosition; // relative to the camera
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in vec4 v_Color;
layout(location = 4) in float v_Fade;
#if defined(TERRAIN) || defined(SHADE_ONLY)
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
// With Smooth gradients those are left out as well, but only the sum of the others is rounded.
vec3 asOnScreen(vec3 light) {
#ifdef EIGHT_BITS
    if (LiteUpscale.z > 0.0) {
        return max(light.r, max(light.g, light.b)) < LEAST_VISIBLE ? vec3(0.0) : light;
    }

    return round(light * 255.0) / 255.0;
#else
    return light;
#endif
}

#ifdef RAY_QUERY
// For shareLamps: what the lamps would add without their shadows, whether lightOfLamps got to its end, and whether it
// worked out what the shadows take from the game's own light.
vec3 unshaded = vec3(0.0);
bool isLitByLamps = false;
bool hasLampShade = false;

// Soften shadow edges and Softer with distance where rays find the shadows, see shared_rays.glsl. The rays to all lamps of
// a pixel start in the same place, and what the four pixels of a square share is what the shadows leave of the light of
// all of them together.
void startSharingLamps() {
    if (!lite_blurs(LITE_SOFT_EDGES | LITE_SOFT_DISTANCE)) {
        return;
    }

    vec2 size = vec2(textureSize(u_BlockTex, 0));
    vec2 texel = v_TexCoord * size;
    vec3 alongU;
    vec3 alongV;
    texelSteps(size, dFdx(v_TexCoord), dFdy(v_TexCoord), dFdx(v_Position), dFdy(v_Position), alongU, alongV);
    vec3 normal = stillNormal(dFdx(v_Position), dFdy(v_Position), dFdx(v_ViewPosition), dFdy(v_ViewPosition), v_ViewPosition);

    // where shadows are locked to texels, the pixel asks about the centre of its own
    vec2 toCentre = floor(texel) + 0.5 - texel;
    vec3 asked = lite_shadows_at_texels() ? v_Position + alongU * toCentre.x + alongV * toCentre.y : v_Position;
    startSharing(asked + u_Origin.xyz - normal * 0.5, normal, texel, alongU, alongV, true, lite_blurs(LITE_BLUR_OVER_TEXELS));
}

void shareLamps() {
    if (lite_blurs(LITE_SOFT_EDGES | LITE_SOFT_DISTANCE)) {
        vec3 left = mix(vec3(1.0), fragColor.rgb / max(unshaded, vec3(1e-6)), step(vec3(1e-6), unshaded));
        fragColor.rgb = unshaded * averageOfSquare(left);
#ifdef SHADES
        hasAnswer = hasLampShade;
        fragColor.a = averageOfSquare(vec3(fragColor.a)).x;
#endif
    }

#ifndef SHADE_ONLY
    if (isLitByLamps) {
        fragColor.rgb = lite_smooth_gradient(fragColor.rgb, 0.5);
    }
#endif
}
#endif

// Leaves in fragColor what the lamps add.
void lightOfLamps() {
    fragColor = vec4(0.0);
#ifdef SHADES
    fragColor.a = 1.0; // what is there is multiplied by it
#endif

    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_Position);
    vec3 positionDy = dFdy(v_Position);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
#ifdef TERRAIN
    vec3 stillPosition = v_Position + (u_Origin.xyz - u_CameraOffset); // relative to the camera
#else
#define stillPosition v_ViewPosition
#endif

    int list = findLamps(v_Position + u_Origin.xyz);

    if (list == 0 || isInWaterMask()) {
        return;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return;
    }
#endif

    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);
    // to the middle of the texel
    vec3 shift = alignPixel(vec2(textureSize(u_BlockTex, 0)), v_TexCoord, vec3(0.0), texCoordDx, texCoordDy, positionDx, positionDy);
    vec3 cameraToFrag = stillPosition + shift;
    vec3 reflected = normalize(reflect(cameraToFrag, normal));

    bool isRead = false;
    vec4 color = vec4(0.0);
    float material = 0.0;
    float visibility = 0.0;
#ifdef FAUX_PBR
    Surface shiny;
#endif
#ifdef SHADES
    LampShade shade = noLamps(clamp(v_LightCoord.x / 16.0, 0.0, 15.0));
    // plants are lit through
    bool isLitThrough = max(abs(normal.x), max(abs(normal.y), abs(normal.z))) < 0.95;
    bool hasShade = false;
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

        // barely in front of the surface, so that rounding can't put it behind
        vec3 position = lightToFrag + litNormal * 1e-3 + shift;
        float distanceToLight = length(position);

        if (distanceToLight >= lamp.radius) {
            continue;
        }

        float falloff = 1.0 - distanceToLight / lamp.radius;
        bool isLit = diffuse > 0.0;

#ifdef SHADES
        LampSource source = readLampSource(index);
        float level = levelOf(source.level, lightToFrag, normal);
        // ends before the lamp does, and leaves alone what is part of the lamp itself
        float shareOfShade = source.fade * smoothstep(0.0, 0.15, falloff) * smoothstep(0.9, 1.2, distanceToLight);
        bool isShaded = shareOfShade > 0.0 && level > 0.0 && shade.known > 0.0;
        float facing = isLitThrough ? abs(diffuse) : diffuse;
        litNormal = isLitThrough && !isLit ? -normal : litNormal;
        float shadowed = 1.0;
#else
        const bool isShaded = false;
        const float facing = 0.0;
#endif

#ifndef SHADE_ONLY
        if (!isLit && !isShaded) {
            continue;
        }

#if defined(EIGHT_BITS) && !defined(FAUX_PBR) && !defined(SHADES)
        // the most it can be on a white surface, and as much again to be safe
        if (falloff * diffuse * (0.5 + 2.0 * u_Surface.w) * max(lamp.color.r, max(lamp.color.g, lamp.color.b)) < LEAST_VISIBLE * 0.5) {
            continue;
        }
#endif
#endif

        if (!isRead) {
            isRead = true;
            visibility = lightFogFade(v_ViewPosition) * v_Fade;

            if (visibility <= 0.0 || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
                return;
            }

            color = textureGrad(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy);
#ifdef SHADE_ONLY
#ifdef LAYERS
            color = withLayersBelow(color, u_Surface.y);
#endif
#endif
#ifdef SHADES
            // holes in leaves and models show what is behind them, which has shadows of its own
            hasShade = color.a >= 0.1;
#endif
#ifndef SHADE_ONLY
#ifdef TERRAIN
            vec4 faceColor = lite_ease_corner_shade(v_Color);
#else
            vec4 faceColor = v_Color;
#endif
            color *= faceColor;
            material = textureGrad(u_MaterialTex, v_TexCoord, texCoordDx, texCoordDy).r;
#ifdef FAUX_PBR
            shiny = readSurface(v_TexCoord, texCoordDx, texCoordDy, positionDx, positionDy);
#endif
#ifdef TERRAIN
            bool isBuried = coverTerrain(color, faceColor, stillPosition, positionDx, positionDy, normal, v_TexCoord, texCoordDx, texCoordDy, v_LightCoord);
            material = isBuried ? 0.0 : material;
#ifdef FAUX_PBR
            shiny = coverSurface(shiny, isBuried);
#endif
#endif
#ifdef LAYERS
            color = withLayersBelow(color, u_Surface.y);
#endif
#endif
        }

        vec3 light = vec3(0.0);

#ifndef SHADE_ONLY
        if (isLit) {
            float specularDistance = distance(-position, reflected * distanceToLight);
            float specular = 0.5 + 2.0 * exp(-specularDistance * u_Surface.z) * material * u_Surface.w;
            light = color.rgb * (falloff * diffuse * specular * lamp.color) * color.a * visibility;

#ifdef FAUX_PBR
            vec3 toLight = -position / distanceToLight;

            // reflected by the side that is seen, however clear the block is
            if (dot(normal, toLight) > 0.0) {
                float opacity = min(color.a * 2.0, 1.0);
                light += highlight(shiny, normal, -normalize(cameraToFrag), toLight, color.rgb) * falloff * lamp.color * opacity * visibility;
            }
#endif
        }
#endif

        float brightness = max(light.r, max(light.g, light.b));
#ifdef RAY_QUERY
        unshaded += asOnScreen(light);
#endif

#ifdef SHADES
        // not for a lamp that is outshone by another one
        bool needsShadow = isShaded && facing > 0.0 && canCount(shade, level);
#else
        const bool needsShadow = false;
#endif

        if (brightness >= LEAST_VISIBLE || needsShadow) {
            // the light is the texel's own either way: only where its shadow is looked up follows Pixel-locked shadows
            vec3 shadowPosition = lite_shadows_at_texels() ? position : position - shift;
#ifdef RAY_QUERY
            u_ShadowData = rayDataOf(readLampPlaces(index));
#endif
            vec3 shadow = blockLightShadow(shadowPosition, litNormal, lamp.radius, brightness, readLightMaps(lamp.flags, readLampPlaces(index)));
            light *= mix(vec3(1.0), shadow, LiteShadowParams.x);
#ifdef SHADES
            shadowed = max(shadow.r, max(shadow.g, shadow.b));
#endif
        }

#ifdef SHADES
        float plain = 0.5 * falloff * max(diffuse, 0.0) * dot(lamp.fullColor, LUMINANCE);
        countLamp(shade, level, plain, reachedFace(shadowed, facing), shadowed, shareOfShade);
#endif
        fragColor.rgb += asOnScreen(light);
    }

#ifdef SHADES
    if (hasShade && shade.known > 0.0) {
        fragColor.a = mix(1.0, leftByLamps(shade, v_LightCoord), visibility);
#ifdef RAY_QUERY
        hasLampShade = true;
#endif
    }
#endif
#ifdef RAY_QUERY
    // the gradient comes after what the pixels of a square share
    isLitByLamps = true;
#else
#ifndef SHADE_ONLY
    fragColor.rgb = lite_smooth_gradient(fragColor.rgb, 0.5);
#endif
#endif
}

void main() {
#ifdef RAY_QUERY
    startSharingLamps();
#endif
    lightOfLamps();
#ifdef RAY_QUERY
    shareLamps();
#endif
}
