// The fragment shader of lights that move, which another mod has added to the game's light. That is on screen already, up to
// the brightest of all lights, so this only darkens: where the light doesn't get to, down to what the place has without it.
#include <sodium:globals.glsl>
#include <lightwork:dynamic_light.glsl>
#include <lightwork:pixel_alignment.glsl>
#include <lightwork:light_fog.glsl>
#include <lightwork:shadow_term.glsl>
#include <lightwork:covered_sprite.glsl>
#include <lightwork:shadow_darkness.glsl>
#ifdef LAYERS
#include <lightwork:entity_layers.glsl>
#endif

layout(location = 0) in vec3 v_Position; // relative to where shadows come from
layout(location = 1) in vec3 v_ViewPosition; // relative to the camera
layout(location = 2) in vec2 v_TexCoord;
layout(location = 3) in float v_Fade;
layout(location = 4) in vec2 v_LightCoord; // of blocks and of the sky, 16 a level

uniform sampler2D u_BlockTex;
uniform sampler2D u_LightTex;
uniform sampler2D u_FloorTex;

layout(location = 0) out vec4 fragColor;

// same as in Glow and LightFloor
const float FALLOFF = 15.0 / 7.75;
const float FLOOR_SIZE = 20.0;
// added to the level in u_Glow.w, which is 15 at most
const float HIDES_CARRIER = 16.0;
const float FLOOR_LEVELS = 255.0 / 16.0;

vec2 sampleFloorLayer(vec2 texel, float layer) {
    vec2 origin = vec2(layer, u_Surface.z) * FLOOR_SIZE;
    return textureLod(u_FloorTex, (origin + texel) / vec2(textureSize(u_FloorTex, 0)), 0.0).rg;
}

// In levels: what is left without this light, and how bright all others are
vec2 sampleFloor(vec3 position) {
    vec3 texel = clamp(position - u_Floor.xyz, 0.5, FLOOR_SIZE - 0.5);
    float layer = texel.z - 0.5;
    float base = floor(layer);
    return FLOOR_LEVELS * mix(sampleFloorLayer(texel.xy, base), sampleFloorLayer(texel.xy, min(base + 1.0, FLOOR_SIZE - 1.0)), layer - base);
}

vec3 lightOf(float level) {
    return textureLod(u_LightTex, (vec2(level * 16.0, v_LightCoord.y) + 8.0) / 256.0, 0.0).rgb;
}

// What is in the way of the light, and what is left of the colour on screen in full shadow
struct Shadow {
    vec3 light;
    vec3 left;
    float strength;
};

Shadow findShadow() {
    Shadow found = Shadow(vec3(1.0), vec3(1.0), 0.0);
    vec2 texCoordDx = dFdx(v_TexCoord);
    vec2 texCoordDy = dFdy(v_TexCoord);
    // of where it is without wind, which everything on the surface goes by
    vec3 positionDx = dFdx(v_Position);
    vec3 positionDy = dFdy(v_Position);
    vec3 viewPositionDx = dFdx(v_ViewPosition);
    vec3 viewPositionDy = dFdy(v_ViewPosition);
    float radius = u_Origin.w;
#ifdef TERRAIN
    // Sodium's block of the camera isn't the one Lightwork counts from where a coordinate is negative
    g_LightInGrid = lightwork_block_local(u_Origin.xyz + u_LightPosition.xyz - u_CameraOffset);
#else
    g_LightInGrid = lightwork_block_local(u_LightPosition.xyz);
#endif
    // every light here is carried
    bool hidesCarrier = u_Glow.w >= HIDES_CARRIER;
    g_LightCarried = hidesCarrier ? 2.0 : 1.0;

    if (dot(v_Position, v_Position) > radius * radius || isCovered(u_BlockTex, v_TexCoord, texCoordDx, texCoordDy)) {
        return found;
    }

#ifdef LAYERS
    if (isUnderLayer(u_Surface.y)) {
        return found;
    }
#endif

    vec3 normal = stillNormal(positionDx, positionDy, viewPositionDx, viewPositionDy, v_ViewPosition);
    vec3 litNormal = normal;
    float towardsLight = dot(normal, normalize(-v_Position));

#ifdef TERRAIN
    // plants are lit through
    if (towardsLight < 0.0 && max(abs(normal.x), max(abs(normal.y), abs(normal.z))) < 0.95) {
        towardsLight = -towardsLight;
        litNormal = -normal;
    }

    // the game takes the light of a face from the block in front of it
    vec3 lightPosition = v_Position + normal * 0.5;
#else
    vec3 lightPosition = v_Position;
#endif

    // the part behind the comma is how much of the light goes around things
    float luminance = floor(u_Glow.w) - (hidesCarrier ? HIDES_CARRIER : 0.0);
    float level = max(luminance - distance(lightPosition, u_Glow.xyz) * FALLOFF, 0.0);
    vec2 surrounding = sampleFloor(lightPosition);
    float left = surrounding.x;
    float drawn = v_LightCoord.x / 16.0;

    // What is there now. The brightest light goes by what was drawn, those after it by what that has left.
    float known = max(level, surrounding.y);
    float start = max(left, level) + max(drawn - known, 0.0) * smoothstep(-0.5, 0.5, level - surrounding.y);
    start = min(start, max(drawn, left));

    // something else makes it bright, such as the block itself
    float strength = u_Floor.w * (1.0 - smoothstep(3.0, 5.0, drawn - known));
    strength *= lightFogFade(v_ViewPosition) * v_Fade;

    if (start - left < 0.05 || strength <= 0.0) {
        return found;
    }

    vec3 shadow = vec3(0.0);

    if (towardsLight > 0.0) {
        // far enough in front for the pixels of a shadow map, which are long where light grazes a surface
        vec3 position = v_Position + litNormal * 0.05;
        vec3 shadowPosition = lightwork_locked(LIGHTWORK_LOCK_SHADOWS)
                ? alignPixel(vec2(textureSize(u_BlockTex, 0)), v_TexCoord, position, texCoordDx, texCoordDy, positionDx, positionDy)
                : position;
        shadow = blockLightShadow(shadowPosition, litNormal, radius, 1.0, readLightMaps(int(u_LightPosition.w), int(u_Surface.w)));
    }

    float around = fract(u_Glow.w) * 2.0;
    float kept = (1.0 - LightworkShadowParams.y) * around;
    vec3 before = max(lightOf(start), 1e-3);
    found.left = mix(lightOf(left), before, kept) / before;
    found.light = mix(vec3(TURNED_AWAY * around), shadow, smoothstep(0.0, 0.1, towardsLight));
    found.strength = strength;
    return found;
}

void main() {
    Shadow shadow = findShadow();
    vec3 factor = mix(vec3(1.0), mix(shadow.left, vec3(1.0), shadow.light), LightworkShadowParams.x);

    // two methods can share a light, and what both leave is multiplied
    fragColor = vec4(pow(clamp(factor, 0.0, 1.0), vec3(shadow.strength)), 1.0);
}
