// Reads the light volume in fragment shaders of terrain. Sodium's shader (ambient_light.glsl) and Lightwork's (its
// hooks/ambient.glsl) share it. They declare v_AmbientPosition, relative to the section, and v_AmbientTile, the first
// texel of the section's tile and its strength. The normal points at the camera, and view is relative to it.
#include <lightwork:ambient_volume.glsl>
#include <lightwork:bounce_fill.glsl>

#ifdef SMOOTH_LIGHT
uniform sampler2D u_AmbientLevels;
#endif
#ifdef BOUNCED_LIGHT
uniform sampler2D u_AmbientBounce;
#endif
#ifdef TRACED_LIGHT
#include <lightwork:traced_light.glsl>
#endif

// Below this the next layer makes no difference to a level of light
const float NO_LAYER = 1.0 / 512.0;

vec4 sampleAmbientLayer(sampler2D volume, vec2 texel, float layer) {
    vec2 origin = v_AmbientTile.xy + vec2(mod(layer, AMBIENT_LAYERS_PER_ROW), floor(layer / AMBIENT_LAYERS_PER_ROW)) * AMBIENT_GRID;
    return textureLod(volume, (origin + texel) / vec2(textureSize(volume, 0)), 0.0);
}

// Blocks without a value are black with an alpha of 0, dividing by it leaves them out of the filter
vec4 sampleAmbient(sampler2D volume, vec3 position) {
    vec3 texel = clamp(position + AMBIENT_MARGIN, 0.5, AMBIENT_GRID - 0.5);
    float layer = texel.z - 0.5;
    float base = floor(layer + NO_LAYER);
    float ofNext = layer - base;
    vec4 value = sampleAmbientLayer(volume, texel.xy, base);
    // a side that faces north or south is in the middle of a layer, but for a rounding error
    if (ofNext > NO_LAYER) {
        value = mix(value, sampleAmbientLayer(volume, texel.xy, min(base + 1.0, AMBIENT_GRID - 1.0)), ofNext);
    }
    return value.a > 0.02 ? vec4(value.rgb / value.a, 1.0) : vec4(0.0);
}

// Half a block in front of the surface is the middle of the block its light comes from
vec3 ambientPosition(vec3 normal) {
    return v_AmbientPosition + normal * 0.5;
}

// How much of an effect there is that has faded out this many blocks from the camera
float ambientStrength(vec3 view, float end) {
    vec3 away = abs(view);
    // the volume is lower than it is wide
    float reach = max(max(away.x, away.z), away.y * 1.4);
    return v_AmbientTile.z * clamp((end - reach) * u_AmbientRange.z, 0.0, 1.0);
}

#ifdef SMOOTH_LIGHT
// The level of the brightest light that moves
float heldLight(vec3 view) {
    float brightest = 0.0;

    for (uint i = 0u; i < u_AmbientTraced.w; i++) {
        brightest = max(brightest, u_AmbientHeld[i].w - distance(view, u_AmbientHeld[i].xyz) * HELD_FALLOFF);
    }

    return brightest;
}

// Less than a tenth of a level
const float NO_LIGHT = 1.0 / 256.0;

// How bright the game makes a coordinate in the light map, to compare two of them
float brightnessOf(float coord) {
    float level = clamp((coord * 256.0 - 8.0) / 240.0, 0.0, 1.0);
    return level / (4.0 - 3.0 * level);
}

// The game's light with a round falloff that is steep near lamps, and brighter on surfaces that face them. Both keep the
// average brightness of a lit place where it was. Takes and returns the coordinates in the light map, and how much stronger
// the light of lamps is than there.
vec2 roundLight(vec2 coord, vec3 normal, vec3 view, out float gain) {
    gain = 1.0;
    float strength = ambientStrength(view, u_AmbientRange.x);
    // most of the land in view is further away than the volume goes
    if (strength <= 0.0) {
        return coord;
    }

    vec3 position = ambientPosition(normal);
    vec4 levels = sampleAmbient(u_AmbientLevels, position);
    strength *= levels.a;

    // only blocks that glow themselves are at full strength
    float blockStrength = coord.x > 247.0 / 256.0 ? 0.0 : strength;

    // and where no light of a lamp gets to there is nothing to make stronger
    if (blockStrength > 0.0 && max(coord.x - 8.0 / 256.0, levels.x) > NO_LIGHT) {
        vec4 ahead = sampleAmbient(u_AmbientLevels, position + normal * 0.9);
        float towardsLight = ahead.a > 0.0 ? clamp((ahead.x - levels.x) * 14.0, -1.0, 1.0) : 0.0;
        // same as in AmbientSampler
        gain = mix(1.0, (0.6 + 1.6 * levels.x * levels.x * levels.x) * (1.0 + 0.4 * towardsLight), blockStrength);
    }

    vec2 smoothed = mix(coord, levels.xy * (240.0 / 256.0) + 8.0 / 256.0, vec2(blockStrength, strength));
    float held = min(heldLight(view + normal * 0.5) * (16.0 / 256.0) + 8.0 / 256.0, coord.x);

    // a torch in a hand is in the game's light, but not in the volume
    if (brightnessOf(held) > brightnessOf(smoothed.x) * gain) {
        smoothed.x = held;
        gain = 1.0;
    }

    return smoothed;
}
#endif

#ifdef BOUNCED_LIGHT
// The volume averages over whole blocks and follows fewer bounces, so it finds less light indoors than rays do. This brings the
// two closer together. AmbientLight has the same number.
const float VOLUME_GAIN = 1.25;

// What there is of it at a surface. For addBouncedLight.
vec3 bouncedLight(vec3 normal, vec3 view) {
    float strength = ambientStrength(view, u_AmbientRange.y);

#ifdef TRACED_LIGHT
    vec4 traced = tracedLight(v_AmbientPosition, normal, abs(view));
    // the volume's part is less where the section isn't known to it yet
    strength = mix(strength, 1.0, traced.a);
#endif

    if (strength > 0.0) {
        vec3 bounced = sampleAmbient(u_AmbientBounce, ambientPosition(normal)).rgb * VOLUME_GAIN;
#ifdef TRACED_LIGHT
        bounced = mix(bounced, traced.rgb, traced.a);
#endif
        return bounced * (strength * u_AmbientOrigin.w);
    }

    return vec3(0.0);
}

// Facing is how much a surface looks towards the sun or moon. One that does has the same light as what is in the sun next to
// it, and only its shadow is filled.
vec3 addBouncedLight(vec3 light, vec3 bounced, vec3 normal, float facing) {
    return light + bounceFill(bounced, light, mix(faceShade(normal), 1.0, facing));
}
#endif
