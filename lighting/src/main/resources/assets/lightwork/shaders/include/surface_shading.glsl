// Faux PBR (FAUX_PBR) and the kinds of relief for terrain, see SurfaceShading: raking light (RAKING_LIGHT), bumps (BUMPS) and
// real depth (SURFACE_DEPTH). Everything here is per texel of the block's texture, like the light it is added to.
#if defined(RAKING_LIGHT) || defined(BUMPS) || defined(SURFACE_DEPTH)
#define RELIEF
#endif
#ifdef SURFACE_DEPTH
#include <lightwork:relief.glsl>
#endif
#ifdef FAUX_PBR
#include <lightwork:light_post/reflections.glsl>
#endif

#if defined(FAUX_PBR) || defined(RELIEF)
const float RAKED_TILT = 2.4;
const float RAKED_HEIGHT = 0.9;
const float RAKED_LIGHT = 0.5;
const float RAKED_SHADE = 0.65;
const float BUMP_TILT = 2.0;
const float BUMP_LIMIT = 0.8; // never steeper than this
const float BUMP_SHADE = 1.2;
const float DEPTH_SHADE = 0.2; // of the game's own light, for what the relief hides from a light

layout(std140) uniform u_SurfaceShading {
    vec4 u_SurfaceStrength; // of faux PBR and raking light
    vec4 u_SkyAbove; // w: 1 if there is a sky to reflect
    vec4 u_SkyHorizon;
    vec4 u_SkyGlow; // sunrise and sunset, w: how much of it there is
    vec4 u_SkyGlowDirection;
};

uniform sampler2D u_SurfaceTex; // see SurfaceTexels

struct Surface {
    vec3 tilt; // which way the texel leans, along the face and as long as it is steep
    float roughness;
    float height; // -1 for hollows to 1 for bumps
};

vec3 normalizeOrZero(vec3 v) {
    float size = length(v);
    return size > 1e-12 ? v / size : vec3(0.0);
}

const uint LEVEL_TEXEL = 0x80008080u; // what u_SurfaceTex has for a texel that neither leans nor is high or low, packed

// texel is what u_SurfaceTex has. alongU and alongV are the directions of u and v on the face.
Surface surfaceOf(vec4 texel, vec3 alongU, vec3 alongV) {
    vec3 signedTexel = (texel.xyw * 255.0 - 128.0) / 127.0;
    // away from where it rises
    return Surface(-alongU * signedTexel.x - alongV * signedTexel.y, texel.z, signedTexel.z);
}

// The derivatives are the caller's, so that this can be used after an early return
Surface readSurface(vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec3 posDx, vec3 posDy) {
    vec4 texel = textureGrad(u_SurfaceTex, texCoord, texCoordDx, texCoordDy);

    // the directions of u and v on the face, whichever way the texture is turned or mirrored
    float side = texCoordDx.x * texCoordDy.y - texCoordDx.y * texCoordDy.x < 0.0 ? -1.0 : 1.0;
    vec3 alongU = normalizeOrZero(posDx * texCoordDy.y - posDy * texCoordDx.y) * side;
    vec3 alongV = normalizeOrZero(posDy * texCoordDx.x - posDx * texCoordDy.x) * side;
    return surfaceOf(texel, alongU, alongV);
}
#endif

#ifdef RELIEF
// How much more, or below 0 how much less, a texel gets of light that comes from the side. The shallower the light, the more
// it catches on bumps and leaves out hollows. Coming straight at the face, it can't tell them apart.
float reliefOf(Surface surface, vec3 toLight, float diffuse) {
    float raking = 1.0 - diffuse;
    float caught = dot(surface.tilt, toLight) * raking * RAKED_TILT;
    float shaded = surface.height * raking * raking * RAKED_HEIGHT;

    // fades out before the light goes behind the face, where it would end at once
    return clamp((caught + shaded) * u_SurfaceStrength.y, -1.0, 1.0) * smoothstep(0.0, 0.08, diffuse);
}

// The cosine of the light, with the bumps turned towards it and the hollows away
float rakedDiffuse(float relief, float diffuse) {
    return max(diffuse * (1.0 + relief) + relief * RAKED_LIGHT, 0.0);
}

// The game's own light is already there and comes from everywhere. What the light doesn't reach gets darker than that, by
// blending with this. brightness is that of the light, from 0 to 1.
float rakedShade(float relief, float brightness) {
    return 1.0 - max(-relief, 0.0) * min(brightness, 1.0) * RAKED_SHADE;
}

// Bumps as a surface that leans: the cosine between the light and the leaning texel
float bumpyDiffuse(Surface surface, vec3 normal, vec3 toLight, float diffuse) {
    float steepness = length(surface.tilt) * u_SurfaceStrength.y * BUMP_TILT;
    vec3 tilt = surface.tilt * u_SurfaceStrength.y * BUMP_TILT / (1.0 + steepness / BUMP_LIMIT);
    return max(mix(diffuse, dot(normalize(normal + tilt), toLight), smoothstep(0.0, 0.08, diffuse)), 0.0);
}

// For what lies under snow or fallen leaves, which fill the hollows
void flatten(inout Surface surface) {
    surface.tilt = vec3(0.0);
    surface.height = 0.0;
}

// Changes the cosine of the light by the relief that is on. Returns how much more light the texel catches, below 0 if less.
float applyRelief(Surface surface, vec3 normal, vec3 toLight, inout float diffuse) {
    float relief = 0.0;
#if defined(BUMPS)
    float bumpy = bumpyDiffuse(surface, normal, toLight, diffuse);
    relief = clamp((bumpy - diffuse) * BUMP_SHADE, -1.0, 1.0);
    diffuse = bumpy;
#elif defined(RAKING_LIGHT)
    relief = reliefOf(surface, toLight, diffuse);
    diffuse = rakedDiffuse(relief, diffuse);
#endif
    return relief;
}

#ifdef SURFACE_DEPTH
// The same where there is depth. Joints have their own sides and shadows, so raking light only shades the tops there.
// reached is how much of the light the relief lets through (reliefShadow), and 1 where the terrain has these shadows already:
// what is added goes by them like by all others then.
float applyRelief(Surface surface, Relief depth, vec3 normal, vec3 toLight, float reached, inout float diffuse) {
    float relief = 0.0;

    if (depth.isSide) {
        diffuse = mix(diffuse, max(dot(depth.normal, toLight), 0.0), min(depth.strength * 2.0, 1.0));
    } else {
        surface.tilt *= mix(1.0, 0.3, depth.strength);
        surface.height *= 1.0 - depth.strength;
        relief = applyRelief(surface, normal, toLight, diffuse);
    }

    diffuse *= reached;
    return min(relief, 1.0) - (1.0 - reached) * DEPTH_SHADE;
}
#endif
#endif

#ifdef FAUX_PBR
vec3 highlight(Surface surface, vec3 normal, vec3 toCamera, vec3 toLight, vec3 blockColor) {
    return lightwork_shine_highlight(normal, surface.tilt, surface.roughness, toCamera, toLight, blockColor) * u_SurfaceStrength.x;
}

vec3 skySheen(Surface surface, vec3 normal, vec3 toCamera) {
    LightworkSky sky = LightworkSky(u_SkyAbove.rgb, u_SkyHorizon.rgb, u_SkyGlow, u_SkyGlowDirection.xyz);
    return lightwork_shine_sky(normal, surface.tilt, surface.roughness, toCamera, sky) * u_SkyAbove.w * u_SurfaceStrength.x;
}
#endif
