#ifndef LIGHTWORK_WATER_SURFACE_GLSL
#define LIGHTWORK_WATER_SURFACE_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:pixel_lock.glsl>
#include <lightwork:surface.glsl>
#include <lightwork:water/uniforms.glsl>
#include <lightwork:water/common.glsl>
#include <lightwork:water/reflection.glsl>
#include <lightwork:clouds/cloud_shade.glsl>
#include <lightwork:water/large_textures.glsl>
#include <lightwork:water/waves.glsl>
#include <lightwork:terrain_parts.glsl>
#include <lightwork:leaf_scatter.glsl>
#include <lightwork:late_derivatives.glsl>

// Water, lava and ice surfaces, and caustics on blocks under water. Called from the terrain and
// block-model fragment shaders after lighting, before fog (see hooks/water.glsl). Mac
// troubleshooting can compile the surfaces (LIGHTWORK_TERRAIN_WATER) and the caustics and swash
// (LIGHTWORK_TERRAIN_CAUSTICS) out of lightwork_water_surface (terrain_parts.glsl).

const vec3 LIGHTWORK_FOAM_COLOUR = vec3(0.90, 0.95, 1.0);

// Four long-crested waves. Their wave vectors are whole multiples of 2*pi/2048, so the pattern
// repeats exactly with the 2048-block anchor (see lightwork_water_anchored).
// distance is how far the surface is from the camera: farther water calms down, as ripples smaller
// than a pixel would only turn the reflection into noise.
vec3 lightwork_water_wave_normal(vec2 p, float time, float distance) {
    const float K = 6.28318530718 / 2048.0;
    const vec2 WAVES[4] = vec2[4](vec2(310.0, 140.0), vec2(-190.0, 370.0), vec2(430.0, -260.0), vec2(90.0, 520.0));
    const float SPEEDS[4] = float[4](1.1, 1.4, 1.9, 2.3);
    float calm = 1.0 / (1.0 + distance / 20.0);
    float amplitude = (0.045 + 0.04 * LightworkWeather.x) * calm;
    vec2 slope = vec2(0.0);
    for (int i = 0; i < 4; i++) {
        vec2 k = WAVES[i] * K;
        float phase = dot(p, k) + time * SPEEDS[i];
        slope += normalize(k) * cos(phase) * amplitude;
        amplitude *= 0.8;
    }
    // A little fine chop from noise, so the waves never look like a printed pattern.
    float chopX = lightwork_water_value_noise(p * 2.0 + vec2(time * 0.6, 0.0)) - 0.5;
    float chopZ = lightwork_water_value_noise(p * 2.0 + vec2(17.0, time * 0.5)) - 0.5;
    slope += vec2(chopX, chopZ) * 0.05 * calm;
    return normalize(vec3(-slope.x, 1.0, -slope.y));
}

// Small pixel-art leaves floating on the water under trees (the scatter is shared with the leaves
// lying under trees, leaf_scatter.glsl), drifting a texel or so around their spots, in four colours
// from dark green to brown. Returns 1 on a leaf texel.
const vec3 LIGHTWORK_LEAF_COLOURS[4] = vec3[4](vec3(0.22, 0.36, 0.11), vec3(0.32, 0.47, 0.13), vec3(0.52, 0.55, 0.16), vec3(0.46, 0.31, 0.13));

float lightwork_water_leaf(vec2 anchored, float density, float time, out vec3 colour) {
    uint look;
    ivec2 texel;
    float leaf = lightwork_leaf_scatter(anchored, density, time, 1.0, look, texel);
    colour = leaf > 0.0 ? LIGHTWORK_LEAF_COLOURS[int((look >> 5) & 3u)] * (0.88 + 0.12 * lightwork_water_hash(texel)) : vec3(0.0);
    return leaf;
}

// The axis a face lies across, for pixel lock and for stepping into the fluid column beside it.
// Faces whose normal is steeper than vertical count as horizontal.
vec3 lightwork_water_axis_normal(vec3 normal, float vertical) {
    return abs(normal.y) > vertical ? vec3(0.0, sign(normal.y), 0.0)
        : (abs(normal.x) > abs(normal.z) ? vec3(sign(normal.x), 0.0, 0.0) : vec3(0.0, 0.0, sign(normal.z)));
}

// The water's own colour, from its texture and its tint times light. hue returns the tint at full
// light, which the depth, see-through and reflection steps reuse. Natural keeps a faint trace of the
// texture; Enhanced keeps all of its pixels, each relative to the texture's average colour (mean),
// so a resource pack's brighter or coloured water keeps its pattern without shifting Natural's
// colour.
vec3 lightwork_water_body(vec3 texel, vec3 mean, vec3 tintLight, vec3 light, bool realistic, bool enhanced, out vec3 hue) {
    vec3 body = texel * tintLight;
    hue = clamp(tintLight / max(light, vec3(0.03)), 0.0, 1.0);
    if (realistic) {
        if (!lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH)) {
            hue = LIGHTWORK_REALISTIC_WATER;
        } else {
            hue = mix(hue, LIGHTWORK_REALISTIC_WATER, 0.3);
        }
        vec3 detail = enhanced ? clamp(texel / max(mean, vec3(0.02)), 0.35, 2.2)
            : vec3(mix(1.0, dot(texel, vec3(1.0 / 3.0)) / 0.7, 0.35));
        body = hue * light * detail * 0.6;
    }
    return body;
}

// The average colour of the water sprite a texture coordinate lies in (see LightworkWaterSpriteMeans).
vec3 lightwork_water_sprite_mean(vec2 uv) {
    if (lightwork_in_sprite(uv, LightworkWaterStillSprite)) {
        return LightworkWaterSpriteMeans[0].rgb;
    }
    if (lightwork_in_sprite(uv, LightworkWaterFlowSprite)) {
        return LightworkWaterSpriteMeans[1].rgb;
    }
    if (lightwork_in_sprite(uv, LightworkWaterOverlaySprite)) {
        return LightworkWaterSpriteMeans[2].rgb;
    }
    return lightwork_in_sprite(uv, LightworkAlternateFluidSprites[0]) ? LightworkWaterSpriteMeans[3].rgb : LightworkWaterSpriteMeans[4].rgb;
}

// The water over the copied scene: what lies beneath shows through, tinted by the water so a pale
// bottom never reads as grey or white, and the water thickens and darkens with depth.

// How much water the view ray crosses before it reaches what lies beneath, from the copied scene's
// view depth (sceneW) and the surface's own.
float lightwork_water_thickness(float sceneW, vec3 position) {
    float surfaceW = 1.0 / gl_FragCoord.w;
    return clamp((sceneW - surfaceW) * length(position) / surfaceW, 0.0, 64.0);
}

// How far the water has darkened toward its deep colour, 0 to 1.
float lightwork_water_deepness(float thickness, bool realistic) {
    return 1.0 - exp(-thickness / (realistic ? 7.0 : 10.0));
}

// How much of what lies beneath the water hides: alpha (the texture's own) in the shallows,
// thickening with depth.
float lightwork_water_depth_opacity(float thickness, float alpha, bool realistic) {
    // Vanilla colours never get clearer than vanilla's own water; only deeper water thickens.
    return realistic
        ? mix(0.3, 0.96, 1.0 - exp(-thickness / 3.5))
        : mix(alpha, 0.94, lightwork_water_deepness(thickness, realistic));
}

// The water's own colour through this much of it. pattern is the texture's own variation, which Enhanced
// keeps in deep water too (1 otherwise).
vec3 lightwork_water_deep_body(vec3 body, vec3 hue, vec3 light, vec3 pattern, bool realistic, float thickness) {
    float deep = lightwork_water_deepness(thickness, realistic);
    if (!realistic) {
        return body * mix(1.0, 0.55, deep);
    }
    // Deep water loses red first, then green: deeper blues and greens.
    vec3 deepColour = (hue * vec3(0.16, 0.30, 0.45) + vec3(0.0, 0.015, 0.03)) * light * pattern;
    return mix(body, deepColour, deep);
}

vec3 lightwork_water_over_scene(vec4 scene, vec3 body, vec3 hue, vec3 light, vec3 pattern, bool realistic, float alpha, vec3 position) {
    float opacity = alpha;
    vec3 throughWater = vec3(1.0);
    if (lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH)) {
        float thickness = lightwork_water_thickness(scene.a, position);
        body = lightwork_water_deep_body(body, hue, light, pattern, realistic, thickness);
        opacity = lightwork_water_depth_opacity(thickness, alpha, realistic);
        vec3 tintOnly = hue / max(max(hue.r, hue.g), max(hue.b, 0.05));
        throughWater = mix(vec3(1.0), tintOnly, min(1.0, 0.2 + thickness / 8.0) * (realistic ? 0.6 : 0.25));
    }
    return mix(scene.rgb * throughWater, body, opacity);
}

// The alpha a water top face blends with under Improved Transparency, in every OIT stage.
//
// Improved Transparency blends a translucent surface over what lies behind it with the alpha its
// alpha-only stages saw, and the colour can't make up for that by going below zero: the composite
// writes into the 8-bit main target, which clamps it. With the texture's own alpha, deep water
// that should look darker than the bottom showing through would need such a colour, so its channels
// were cut off at zero and the bottom showed through too strongly, most in the red of a sand or
// dirt bottom: a purple tint over deep water. The classic path raises its alpha where needed
// (lightwork_water_blend_over_scene); here every stage raises it to the depth's own opacity instead,
// which the alpha-only stages can work out from the scene copy alone. The colour stage then solves
// for a colour in range, and the transmittance matches it.
float lightwork_water_coverage(float alpha, vec4 scene, vec3 position, bool realistic) {
    if (!lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH)) {
        return alpha;
    }
    float opacity = lightwork_water_depth_opacity(lightwork_water_thickness(scene.a, position), alpha, realistic);
    return max(alpha, opacity);
}

// How strongly a top face mirrors, and which way what it mirrors is. swellSlope tilts the surface by
// the ocean waves' swell (zero without them). The ripples are always on the water's grid, also where
// what is mirrored isn't.
float lightwork_water_mirror(vec3 surfacePosition, bool realistic, float time, vec2 swellSlope, out vec3 direction) {
    vec3 ripplePosition = lightwork_water_lock(surfacePosition, vec3(0.0, 1.0, 0.0));
    vec3 waveNormal = lightwork_water_wave_normal(lightwork_water_anchored(ripplePosition), time, length(ripplePosition));
    if (swellSlope != vec2(0.0)) {
        waveNormal = normalize(waveNormal + vec3(-swellSlope.x, 0.0, -swellSlope.y));
    }
    vec3 view = normalize(surfacePosition - lightwork_view_origin());
    direction = reflect(view, waveNormal);
    direction.y = max(direction.y, 0.02);
    direction = normalize(direction);
    float facing = clamp(dot(-view, waveNormal), 0.0, 1.0);
#ifdef LIGHTWORK_REFLECTIONS
    // As much as real water, and with Vanilla colours three quarters of it, which keeps some of their blue.
    return clamp(lightwork_fresnel(facing, 0.02) * LightworkWaterParams.x, 0.0, 1.0) * (realistic ? 1.0 : 0.75);
#endif
    float fresnel = 0.02 + 0.98 * pow(1.0 - facing, 5.0);
    // Reflections add to the water's colour rather than replace it: with Vanilla colours they
    // stay a light touch at grazing angles, Realistic lets them reach further.
    float reflectance = fresnel * LightworkWaterParams.x * (realistic ? 0.8 : 0.5);
    return min(reflectance, realistic ? 0.7 : 0.4);
}

// The same for ice.
float lightwork_ice_mirror(vec3 position, vec3 normal, out vec3 direction) {
    vec3 view = normalize(position - lightwork_view_origin());
    float facing = clamp(dot(-view, normal), 0.0, 1.0);
    float fresnel = 0.04 + 0.96 * pow(1.0 - facing, 5.0);
    direction = reflect(view, normal);
#ifdef LIGHTWORK_REFLECTIONS
    return clamp(fresnel * LightworkWaterParams.x, 0.0, 1.0);
#endif
    direction.y = max(direction.y, 0.02);
    direction = normalize(direction);
    return clamp(fresnel * LightworkWaterParams.x * 0.8, 0.0, 1.0);
}

// The sky's reflection on a top face, or with the other kinds the world's (rgb), and how much of it there is (a).
vec4 lightwork_water_reflection(vec3 surfacePosition, vec2 lightCoord, vec4 shade, bool realistic, float time, vec2 swellSlope) {
    vec3 direction;
    float reflectance = lightwork_water_mirror(surfacePosition, realistic, time, swellSlope, direction);
#if defined(LIGHTWORK_REFLECTIONS) && !defined(LIGHTWORK_REFLECTS_LAST_FRAME)
    int mirrorSteps = lightwork_mirror_steps();
    // Looking down into the water the reflection is too faint to see.
    float traced = smoothstep(0.02, 0.035, reflectance);
    #ifdef LIGHTWORK_WATER_TRACE_CAP
    mirrorSteps = min(mirrorSteps, LIGHTWORK_WATER_TRACE_CAP(surfacePosition) * 4);
    traced *= LIGHTWORK_WATER_TRACE_FADE(surfacePosition);
    #endif
    vec3 reflection = lightwork_reflected_world(surfacePosition, vec3(0.0, 1.0, 0.0), direction, shade,
        lightwork_water_sky_visibility(lightCoord), traced, mirrorSteps);
#else
    // Simple reflections: the sky's two colours and the sun or moon, and nothing of the world.
    vec3 reflection = lightwork_water_shaded_sky(direction, shade) * lightwork_water_sky_visibility(lightCoord);
#endif
    return vec4(reflection, reflectance);
}

vec3 lightwork_water_add_reflection(vec3 seen, vec4 reflection, vec3 hue, bool realistic) {
    if (!realistic) {
        // Seen through vanilla's tinted water, reflections keep some of the water's own colour.
        reflection.rgb *= mix(vec3(1.0), hue / max(max(hue.r, hue.g), max(hue.b, 0.05)), 0.35);
    }
    return mix(seen, reflection.rgb, reflection.a);
}

// --- Wakes (Wakes on the Water page; idea by Goby56, Wakes) ---

// How far a wake's slope tilts the reflections and the sun's glare in them.
const float LIGHTWORK_WAKE_TILT = 0.6;

// A wake's light on the water: its crests and the slopes facing the sun or moon catch the light,
// troughs and the far slopes fall into shade, in four bands on the texel grid; and foam, in whole
// texels, where the field has some, broken into lace by a fixed noise so it frays as it thins, with
// the same faint grain as the waves' and edge foam (waves097). Mirrored in WakeLook (tests), less the
// grain.
float lightwork_wake_lit(LightworkWake wake) {
    return clamp(0.5 + wake.height * 2.0 - dot(wake.slope, LightworkShadowLightDirection.xz) * 0.9, 0.0, 1.0);
}

vec3 lightwork_wake_colour(vec3 seen, float lit, float foam, float reach, vec3 light, vec3 surfacePosition) {
    vec2 anchored = lightwork_water_anchored(surfacePosition);
    float dither = lightwork_wave_dither(lightwork_water_texel(anchored));
    float bands = floor(lit * 4.0 + dither) / 4.0;
    seen *= 1.0 + (bands - 0.5) * 0.5 * reach;
    if (LightworkWakeParams.x > 0.5 && foam > 0.0) {
        float lace = lightwork_water_value_noise(anchored * 3.0);
        float amount = foam * 1.4 - 0.25 + (lace - 0.5) * 0.6;
        float fine = lightwork_wave_fine(lightwork_wave_footprint(surfacePosition));
        vec3 foamColour = LIGHTWORK_FOAM_COLOUR * light * lightwork_wave_grain(anchored, fine);
        seen = mix(seen, foamColour, lightwork_wave_foam_cover(amount, dither, fine) * 0.9 * reach);
    }
    return seen;
}

// --- Drifting foam (Foam motion: Drifting) ---

// How far foam travels in a second on water whose flow is 1 (vanilla's flowing water), in blocks.
const float LIGHTWORK_FOAM_DRIFT_SPEED = 0.6;
// Each of the two copies of a drifting pattern starts over once in this many seconds.
const float LIGHTWORK_FOAM_DRIFT_CYCLE = 4.0;

// A foam noise pattern carried downstream. p is the pattern's coordinate and ownMotion the way the
// stationary pattern moves by itself (both in pattern cells, scale of them to a block); flow is the
// water's flow in blocks (lightwork_fluid_flow). On flowing water the pattern's own motion gives way to
// the current, down to keepOnFlow of it, so the travel downstream is what the eye follows. Two copies
// slide with the flow, each starting over where it began once a cycle while the other is at its
// strongest, so the pattern travels without stretching where the flow bends or slows. Blending two
// copies flattens the noise, which the last step undoes as far as the water flows. With no flow both
// copies are the stationary pattern itself, so still water keeps its foam as it is.
float lightwork_water_drifting_noise(vec2 p, vec2 ownMotion, float keepOnFlow, float scale, vec2 flow, float time) {
    float flowing = min(1.0, length(flow) * 8.0);
    vec2 start = p + ownMotion * mix(1.0, keepOnFlow, flowing);
    float phase = fract(time / LIGHTWORK_FOAM_DRIFT_CYCLE);
    float otherPhase = fract(phase + 0.5);
    vec2 travel = flow * (LIGHTWORK_FOAM_DRIFT_SPEED * LIGHTWORK_FOAM_DRIFT_CYCLE * scale);
    float first = lightwork_water_value_noise(start - travel * phase);
    float second = lightwork_water_value_noise(start - travel * otherPhase);
    float weight = 1.0 - abs(2.0 * phase - 1.0);
    float blended = mix(second, first, weight);
    float flattening = inversesqrt(weight * weight + (1.0 - weight) * (1.0 - weight));
    return clamp(0.5 + (blended - 0.5) * mix(1.0, flattening, flowing), 0.0, 1.0);
}

// Foam where falling water lands, carried downstream: the landing strength a little way upstream,
// fading with the distance it has come. The trail is as long as the foam travels in about four
// seconds, so it reaches further on faster water; on still water there is none.
float lightwork_water_landing_trail(vec3 surfacePosition, vec2 flow) {
    float landing = lightwork_fluid_landing(surfacePosition);
    if (dot(flow, flow) < 0.0025) {
        return landing;
    }
    vec3 stride = vec3(flow.x, 0.0, flow.y) * (LIGHTWORK_FOAM_DRIFT_SPEED * 1.4);
    landing = max(landing, 0.75 * lightwork_fluid_landing(surfacePosition - stride));
    landing = max(landing, 0.5 * lightwork_fluid_landing(surfacePosition - stride * 2.0));
    return max(landing, 0.25 * lightwork_fluid_landing(surfacePosition - stride * 3.0));
}

// The shore foam and the landing foam of lightwork_water_surface_details, with their patterns carried by
// the flow. The foam's place is unchanged: shore foam still only lines the real waterline.
vec3 lightwork_water_drifting_foam(vec3 seen, LightworkFluidColumn column, vec3 surfacePosition, vec2 anchored, vec3 light, float time) {
    vec2 flow = lightwork_fluid_flow(surfacePosition);
    if (lightwork_water(LIGHTWORK_WATER_SHORE_FOAM) && column.shoreMask != 0) {
        vec2 inColumn = fract(lightwork_block_local(surfacePosition).xz);
        float distanceToShore = lightwork_fluid_shore_distance(column.shoreMask, inColumn);
        float noise = lightwork_water_drifting_noise(anchored * 4.0, vec2(time * 0.35, -time * 0.2), 0.0, 4.0, flow, time);
        float reach = 0.09 + 0.15 * noise + 0.04 * sin(time * 1.6 + noise * 6.2831);
        float foam = 1.0 - smoothstep(reach - 0.025, reach + 0.025, distanceToShore);
        float wash = 0.5 + 0.5 * sin(time * 0.9 + noise * 2.0);
        float outer = reach + 0.12 + 0.1 * wash;
        foam = max(foam, (1.0 - smoothstep(0.0, 0.03, abs(distanceToShore - outer))) * 0.5 * (1.0 - wash));
        seen = mix(seen, lightwork_foam_grained(LIGHTWORK_FOAM_COLOUR, surfacePosition) * light, foam * 0.85 * column.inMap);
    }
    if (lightwork_water(LIGHTWORK_WATER_FALLING_WATER)) {
        float landing = lightwork_water_landing_trail(surfacePosition, flow);
        if (landing > 0.0) {
            // The water still churns where it lands, a little, while the current carries the foam off.
            float churn = lightwork_water_drifting_noise(anchored * 5.0, vec2(time * 1.3, time * 0.9), 0.3, 5.0, flow, time);
            churn = max(churn, lightwork_water_drifting_noise(anchored * 3.0, -vec2(time * 0.8, time * 1.4), 0.3, 3.0, flow, time));
            float foam = smoothstep(0.55, 0.75, churn + landing * 0.75 - 0.25) * min(1.0, landing * 1.6);
            seen = mix(seen, LIGHTWORK_FOAM_COLOUR * light, foam * 0.9 * column.inMap);
        }
    }
    return seen;
}

// Shore foam, the foam where falling water lands, and floating leaves, on the top of the water.
// surfacePosition is the pixel-locked position. Stationary foam is drawn here as it always was; Drifting hands the two foams to lightwork_water_drifting_foam.
vec3 lightwork_water_surface_details(vec3 seen, LightworkFluidColumn column, vec3 surfacePosition, vec3 light, float time) {
    vec2 anchored = lightwork_water_anchored(surfacePosition);
    if (lightwork_water(LIGHTWORK_WATER_DRIFTING_FOAM)) {
        seen = lightwork_water_drifting_foam(seen, column, surfacePosition, anchored, light, time);
    } else {
        if (lightwork_water(LIGHTWORK_WATER_SHORE_FOAM) && column.shoreMask != 0) {
            vec2 inColumn = fract(lightwork_block_local(surfacePosition).xz);
            float distanceToShore = lightwork_fluid_shore_distance(column.shoreMask, inColumn);
            float noise = lightwork_water_value_noise(anchored * 4.0 + vec2(time * 0.35, -time * 0.2));
            float reach = 0.09 + 0.15 * noise + 0.04 * sin(time * 1.6 + noise * 6.2831);
            float foam = 1.0 - smoothstep(reach - 0.025, reach + 0.025, distanceToShore);
            // A thinner line farther out that washes in and out.
            float wash = 0.5 + 0.5 * sin(time * 0.9 + noise * 2.0);
            float outer = reach + 0.12 + 0.1 * wash;
            foam = max(foam, (1.0 - smoothstep(0.0, 0.03, abs(distanceToShore - outer))) * 0.5 * (1.0 - wash));
            seen = mix(seen, lightwork_foam_grained(LIGHTWORK_FOAM_COLOUR, surfacePosition) * light, foam * 0.85 * column.inMap);
        }
        if (lightwork_water(LIGHTWORK_WATER_FALLING_WATER)) {
            float landing = lightwork_fluid_landing(surfacePosition);
            if (landing > 0.0) {
                float churn = lightwork_water_value_noise(anchored * 5.0 + vec2(time * 1.3, time * 0.9));
                churn = max(churn, lightwork_water_value_noise(anchored * 3.0 - vec2(time * 0.8, time * 1.4)));
                float foam = smoothstep(0.55, 0.75, churn + landing * 0.75 - 0.25) * min(1.0, landing * 1.6);
                seen = mix(seen, LIGHTWORK_FOAM_COLOUR * light, foam * 0.9 * column.inMap);
            }
        }
    }
    if (lightwork_water(LIGHTWORK_WATER_FLOATING_LEAVES) && column.leaves > 0.0) {
        vec3 leafColour;
        float leaf = lightwork_water_leaf(anchored, column.leaves, time, leafColour);
        seen = mix(seen, leafColour * light, leaf * column.inMap);
    }
    return seen;
}

// The hardware blends this fragment over the real framebuffer with its alpha. Solve for the colour
// that gives "seen" over the copied scene. Outside Improved Transparency the alpha can be raised
// where needed to keep the colour in range; inside it the alpha must stay as the alpha-only stages
// saw it (lightwork_water_coverage, already in color.a).
void lightwork_water_blend_over_scene(inout vec4 color, vec3 seen, vec3 behind) {
    float alpha = color.a;
#ifdef OIT_ACCUMULATE
    color.rgb = max((seen - behind * (1.0 - alpha)) / alpha, vec3(0.0));
#else
    vec3 brighter = (seen - behind) / max(vec3(1.0) - behind, vec3(1.0e-3));
    vec3 darker = vec3(1.0) - seen / max(behind, vec3(1.0e-3));
    float needed = max(max(max(brighter.r, brighter.g), brighter.b), max(max(darker.r, darker.g), darker.b));
    float outputAlpha = clamp(max(alpha, needed), alpha, 1.0);
    color = vec4(clamp((seen - behind * (1.0 - outputAlpha)) / outputAlpha, 0.0, 1.0), outputAlpha);
#endif
}

// A water top face seen from above, with the opaque scene copied: the water is drawn over that copy.
bool lightwork_water_composites(LightworkSurface surface) {
    return surface.normal.y > 0.3 && !lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER) && lightwork_scene_copy_valid();
}

// The texel the water shows and its texture's average colour. texel is
// that of the block atlas, which one of the bundled large textures can stand in for.
void lightwork_water_texture(inout vec3 texel, out vec3 mean, vec3 position, vec3 normal, vec2 uv,
                        bool enhanced, vec3 dpdx, vec3 dpdy, vec2 duvdx, vec2 duvdy) {
    mean = lightwork_water_sprite_mean(uv);
    // The bundled large textures stand in for vanilla's water only: with Enhanced, a resource
    // pack's or another mod's water keeps its own pixels.
    if (lightwork_water(LIGHTWORK_WATER_LARGE_WATER) && (!enhanced || lightwork_water(LIGHTWORK_WATER_VANILLA_SPRITES))) {
        vec4 large;
        if (lightwork_large_fluid(position, normal, uv, false, dpdx, dpdy, duvdx, duvdy, large)) {
            texel = large.rgb;
            mean = lightwork_in_sprite(uv, LightworkWaterStillSprite) ? LightworkWaterSpriteMeans[5].rgb : LightworkWaterSpriteMeans[6].rgb;
        }
    }
}

// The fluid's texel as the host drew it. A plain read blends neighbouring texels up close, where the
// host keeps them apart (sampleNearest of vanilla's texture_sampling.glsl), and the foam and waves lit
// by what is left of the colour without the texel would be uneven inside each pixel. From four screen
// pixels a texel down it goes over to the plain read, which far water relies on for its fine grain.
vec4 lightwork_fluid_texel(vec2 uv, vec2 duvdx, vec2 duvdy) {
    float plain = smoothstep(0.25, 0.5, lightwork_texelsPerPixel);
    if (plain < 1.0 && lightwork_texelsPerPixel > 0.0) {
        // All of this is worked out from the size of the atlas, though lightwork_texelPlace has the place in texels and
        // lightwork_sample_atlas the reach in uv: used again here, those would be kept through the sun's ray on all land.
        vec2 atlasSize = vec2(textureSize(LightworkWaterAtlas, 0));
        vec2 texelPlace = uv * atlasSize;
        vec2 alongX = duvdx * atlasSize;
        vec2 alongY = duvdy * atlasSize;
        vec2 across = max(sqrt(alongX * alongX + alongY * alongY), vec2(1.0e-6));
        vec2 between = round(texelPlace);
        vec2 place = between - 0.5 + clamp((texelPlace - between) / across + 0.5, 0.0, 1.0);
        uv = mix(place / atlasSize, uv, plain);
    }
    return textureGrad(LightworkWaterAtlas, uv, duvdx, duvdy);
}

// The fluid of the column that a place on a top face belongs to.
LightworkFluidColumn lightwork_water_column(vec3 surfacePosition) {
    return lightwork_fluid_column(lightwork_water_world_column(surfacePosition - vec3(0.0, 0.02, 0.0)));
}

// Whether a place is on top of its column's water.
bool lightwork_water_at_surface(LightworkFluidColumn column, vec3 position) {
    return column.present && !column.lava && abs(column.surfaceY - position.y) < 0.3;
}

void lightwork_shade_water(inout vec4 color, LightworkSurface surface, vec3 dpdx, vec3 dpdy, vec2 duvdx, vec2 duvdy) {
    float time = LightworkTime.y;
    bool topFace = surface.normal.y > 0.3;
    bool cameraUnderwater = lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER);
    // Enhanced is Natural's shading over the texture's own pixels.
    bool enhanced = lightwork_water(LIGHTWORK_WATER_ENHANCED);
    bool realistic = lightwork_water(LIGHTWORK_WATER_REALISTIC) || enhanced;

    // Split the shaded colour back into texture and tint-times-light, so the texture can be swapped
    // and the tint reused. The atlas holds the sprite as drawn: its current animation frame, turned
    // with the flow, whichever pack or mod it comes from.
    vec4 atlasTexel = lightwork_fluid_texel(surface.uv, duvdx, duvdy);
    vec3 tintLight = color.rgb / max(atlasTexel.rgb, vec3(0.04));
    vec3 light = vec3(lightwork_water_light_level(tintLight));
    // The clouds' shade: their shadows on the land are laid before water is drawn, so the water's
    // own light and the sun's glint take it here (what shows through it was shaded with the land).
    vec2 cloudShade = lightwork_cloud_shade(surface.position);
    light *= cloudShade.x;
    vec3 texel = atlasTexel.rgb;
    vec3 mean;
    lightwork_water_texture(texel, mean, surface.position, surface.normal, surface.uv, enhanced, dpdx, dpdy, duvdx, duvdy);

    vec3 axisNormal = lightwork_water_axis_normal(surface.normal, 0.3);
    // Where waves, the reflection's ripple, foam and wakes are looked up.
    vec3 surfacePosition = lightwork_water_lock(surface.position, axisNormal);

    vec3 hue;
    vec3 body = lightwork_water_body(texel, mean, tintLight, light, realistic, enhanced, hue);

    bool composite = lightwork_water_composites(surface);
    // What the water sees beneath it: the copied scene, or what the host says lies there instead.
    vec3 seenBehind = vec3(0.0);
    vec3 seen = body;
    float coverage = color.a;
    if (composite) {
        vec4 scene = texelFetch(LightworkScene, ivec2(gl_FragCoord.xy), 0);
        #ifdef LIGHTWORK_WATER_SCENE_BEHIND
        // A shader whose water may lack the land under it (far terrain leaves out deep sea floors)
        // says what to see through it instead; the blend still solves against what is really there.
        scene = LIGHTWORK_WATER_SCENE_BEHIND(scene, surface.position);
        #endif
        seenBehind = scene.rgb;
        vec3 pattern = enhanced ? clamp(texel / max(mean, vec3(0.02)), 0.35, 2.2) : vec3(1.0);
        seen = lightwork_water_over_scene(scene, body, hue, light, pattern, realistic, color.a, surface.position);
        coverage = lightwork_water_coverage(color.a, scene, surface.position, realistic);
    }

    LightworkSwell swell = lightwork_no_swell();
    if (topFace && !cameraUnderwater && lightwork_water(LIGHTWORK_WATER_OCEAN_WAVES)) {
        swell = lightwork_ocean_swell(surfacePosition);
    }
    // The wake field is flat (one height per column), so only the water's own top reads it.
    LightworkWake wake = lightwork_no_wake();
    if (topFace && !cameraUnderwater && lightwork_water(LIGHTWORK_WATER_WAKES)
            && lightwork_water_at_surface(lightwork_water_column(surfacePosition), surface.position)) {
        wake = lightwork_wake(surfacePosition);
    }
    float wakeLit = lightwork_wake_lit(wake);

    if (topFace && !cameraUnderwater && lightwork_water(LIGHTWORK_WATER_REFLECTIONS)) {
        vec4 shade = lightwork_mirror_shade(surface.shadow, surface.facing);
        shade.a *= cloudShade.y;
        vec2 tilt = swell.slope + wake.slope * (LIGHTWORK_WAKE_TILT * wake.reach);
#ifdef LIGHTWORK_REFLECTIONS
        // The world isn't made of the water's pixels, so its reflection isn't either.
        vec3 mirrorPosition = surface.position;
#else
        vec3 mirrorPosition = surfacePosition;
#endif
        // The two colours are kept as half floats, as the scene's are, while a reflection is looked for: it takes all the
        // registers there are.
        uvec3 kept = uvec3(packHalf2x16(seen.rg), packHalf2x16(vec2(seen.b, hue.r)), packHalf2x16(hue.gb));
        vec4 reflection = lightwork_water_reflection(mirrorPosition, surface.lightCoord, shade, realistic, time, tilt);
        vec2 between = unpackHalf2x16(kept.y);
        seen = lightwork_water_add_reflection(vec3(unpackHalf2x16(kept.x), between.x), reflection, vec3(between.y, unpackHalf2x16(kept.z)), realistic);
    }
    if (wake.reach > 0.0) {
        seen = lightwork_wake_colour(seen, wakeLit, wake.foam, wake.reach, light, surfacePosition);
    }

    if (topFace) {
        LightworkFluidColumn column = lightwork_water_column(surfacePosition);
        if (lightwork_water_at_surface(column, surface.position)) {
            seen = lightwork_water_surface_details(seen, column, surfacePosition, light, time);
        }
    }
    // After the foam, so a passing crest's light lies over it (waves097).
    if (swell.sea > 0.0) {
        seen = lightwork_ocean_swell_colour(seen, swell, light, surfacePosition);
    }

    if (composite) {
#ifdef OIT_ACCUMULATE
        color.a = coverage;
#endif
#if defined(LIGHTWORK_WATER_COVER_SCENE) && !defined(OIT_ACCUMULATE)
        // The host covers the scene with the water instead of blending over it (far water).
        color = LIGHTWORK_WATER_COVER_SCENE(color.a, seen, seenBehind, coverage, surface);
#else
        // Read again, not kept: looking for a reflection takes all the registers there are.
        lightwork_water_blend_over_scene(color, seen, texelFetch(LightworkScene, ivec2(gl_FragCoord.xy), 0).rgb);
#endif
    } else {
        color.rgb = seen;
    }
}

// Lava has a grid of its own: the still lava texture's.
float lightwork_lava_grid() {
    return max(LightworkWaterDepth.z, 1.0);
}

vec3 lightwork_lava_lock(vec3 cameraRelative) {
    vec3 local = lightwork_block_local(cameraRelative);
    local.xz = (floor(local.xz * lightwork_lava_grid()) + 0.5) / lightwork_lava_grid();
    return lightwork_camera_relative(local);
}

void lightwork_shade_lava(inout vec4 color, LightworkSurface surface, vec3 dpdx, vec3 dpdy, vec2 duvdx, vec2 duvdy) {
    float time = LightworkTime.y;
    bool topFace = surface.normal.y > 0.3;
    vec3 lava = color.rgb;
    if (lightwork_water(LIGHTWORK_WATER_LARGE_LAVA)) {
        vec4 large;
        if (lightwork_large_fluid(surface.position, surface.normal, surface.uv, true, dpdx, dpdy, duvdx, duvdy, large)) {
            vec4 atlasTexel = lightwork_fluid_texel(surface.uv, duvdx, duvdy);
            lava = large.rgb * color.rgb / max(atlasTexel.rgb, vec3(0.04));
        }
    }

    if (topFace && lightwork_water(LIGHTWORK_WATER_LAVA_CRUST)) {
        vec3 position = lightwork_lava_lock(surface.position);
        int shoreMask = lightwork_lava_surface(lightwork_water_world_column(position), surface.position.y);
        if (shoreMask >= 0) {
            vec2 anchored = lightwork_water_anchored(position);
            float edge = shoreMask != 0 ? lightwork_fluid_shore_distance(shoreMask, fract(lightwork_block_local(position).xz)) : 2.0;
            float noise = lightwork_water_value_noise(anchored * 1.5 + vec2(time * 0.03, -time * 0.02));
            float crust = 1.0 - smoothstep(0.38, 0.5, edge + (noise - 0.5) * 0.7);
            // Small rafts of cooled crust drifting on open lava.
            float rafts = lightwork_water_value_noise(anchored * 1.1 - vec2(time * 0.015, time * 0.01));
            crust = max(crust, smoothstep(0.86, 0.89, rafts));
            if (crust > 0.0) {
                float cracks = lightwork_water_cell_edges(anchored * 2.5, time * 0.05);
                float crack = 1.0 - smoothstep(0.04, 0.09, cracks);
                vec3 rock = vec3(0.16, 0.11, 0.08) * (0.8 + 0.4 * lightwork_water_hash(ivec2(floor(anchored * lightwork_lava_grid()))));
                // The crust still glows a little where it is thin, near its edge.
                vec3 thinGlow = lava * 0.35 * (1.0 - smoothstep(0.0, 0.5, crust));
                vec3 crustColour = mix(rock + thinGlow, lava * 1.15, crack);
                lava = mix(lava, crustColour, smoothstep(0.0, 0.25, crust));
            }
        }
    }
    color.rgb = lava;
}

void lightwork_shade_ice(inout vec4 color, LightworkSurface surface) {
    vec3 direction;
#ifdef LIGHTWORK_REFLECTIONS
    float reflectance = lightwork_ice_mirror(surface.position, surface.normal, direction);
    lightwork_asked_mirror = LightworkMirror(direction, reflectance, vec4(0.0));
    return;
#else
    vec3 position = surface.position + lightwork_to_texel_centre();
    float reflectance = lightwork_ice_mirror(position, surface.normal, direction);
    vec4 shade = lightwork_mirror_shade(surface.shadow, surface.facing);
    vec3 reflection = lightwork_water_shaded_sky(direction, shade) * lightwork_water_sky_visibility(surface.lightCoord);
    color.rgb = mix(color.rgb, reflection, reflectance);
#endif
}

// Rippling light on blocks under water: two drifting layers of cell edges, offset toward the
// light's direction by the depth, strongest in shallow, sunlit water.
void lightwork_apply_caustics(inout vec4 color, LightworkSurface surface) {
    if (surface.lightCoord.y < 24.0) {
        return;
    }
    // Above every fluid surface in the map nothing is under water. Pixel lock moves the point by
    // less than a texel, well inside the half block allowed here unless a texture has only a texel or two.
    if (surface.position.y > lightwork_fluid_highest_surface() + 0.5) {
        return;
    }
    vec3 axisNormal = lightwork_water_axis_normal(surface.normal, 0.5);
    vec3 position = surface.position + lightwork_to_texel_centre();
    LightworkFluidColumn column = lightwork_fluid_column(lightwork_water_world_column(position + axisNormal * 0.02));
    if (!column.present || column.lava) {
        return;
    }
    float depth = column.surfaceY - position.y;
    if (depth < 0.05 || depth > 32.0) {
        return;
    }
    bool moon = LightworkShadowLightDirection.w > 0.5;
    float light = (moon ? 0.2 * (1.0 - LightworkSunColor.a) : LightworkSunColor.a) * (1.0 - 0.75 * LightworkWeather.x);
    if (light <= 0.01) {
        return;
    }
    vec3 towardLight = LightworkShadowLightDirection.xyz;
    towardLight.y = max(towardLight.y, 0.25);
    vec2 p = lightwork_water_anchored(position) + towardLight.xz / towardLight.y * depth;
    float time = LightworkTime.y;
    float first = 1.0 - smoothstep(0.02, 0.26, lightwork_water_cell_edges(p, time * 0.9));
    float second = 1.0 - smoothstep(0.02, 0.26, lightwork_water_cell_edges(p * 1.5 + 0.37, time * 1.1));
    // Where the two layers' bright lines cross, light gathers most; elsewhere they glow faintly.
    float pattern = first * second + 0.25 * (first + second);
    // Light coming down through the surface falls mostly on upward faces; walls get a weaker share.
    float facingUp = mix(0.35, 1.0, max(surface.normal.y, 0.0));
    float strength = pattern * light * surface.shadow * exp(-depth * 0.15) * smoothstep(0.05, 0.6, depth) * facingUp * column.inMap
        * lightwork_water_sky_visibility(surface.lightCoord);
    color.rgb += color.rgb * LightworkSunColor.rgb * strength * 0.4;
}

// The Improved Transparency alpha-only stages' side of lightwork_water_coverage: the same alpha the
// colour stage blends a water top face with, so the transmittance matches it.
void lightwork_water_oit_alpha(inout vec4 color, LightworkSurface surface) {
    if (LightworkWaterFlags.x == 0 || !lightwork_is_water_sprite(surface.uv) || !lightwork_water_composites(surface)) {
        return;
    }
    bool realistic = lightwork_water(LIGHTWORK_WATER_REALISTIC) || lightwork_water(LIGHTWORK_WATER_ENHANCED);
    vec4 scene = texelFetch(LightworkScene, ivec2(gl_FragCoord.xy), 0);
    color.a = lightwork_water_coverage(color.a, scene, surface.position, realistic);
}

void lightwork_water_surface(inout vec4 color, LightworkSurface surface) {
#if defined(LIGHTWORK_TERRAIN_WATER) || defined(LIGHTWORK_TERRAIN_CAUSTICS)
    if (LightworkWaterFlags.x == 0) {
        return;
    }
    // Derivatives first, while every invocation is still running the same code.
    vec3 dpdx = lightwork_late_dx(surface.position, 2.0);
    vec3 dpdy = lightwork_late_dy(surface.position, 2.0);
    vec2 duvdx = lightwork_late_dx(surface.uv, 2.0);
    vec2 duvdy = lightwork_late_dy(surface.uv, 2.0);

    bool maybeFluid = lightwork_maybe_fluid_sprite(surface.uv);
    if (maybeFluid && lightwork_is_water_sprite(surface.uv)) {
#ifdef LIGHTWORK_TERRAIN_WATER
        lightwork_shade_water(color, surface, dpdx, dpdy, duvdx, duvdy);
#endif
    } else if (maybeFluid && lightwork_is_lava_sprite(surface.uv)) {
#ifdef LIGHTWORK_TERRAIN_WATER
        lightwork_shade_lava(color, surface, dpdx, dpdy, duvdx, duvdy);
#endif
    } else {
#ifdef LIGHTWORK_TERRAIN_WATER
        bool ice = surface.material == LIGHTWORK_MATERIAL_ICE || (maybeFluid && lightwork_is_ice_sprite(surface.uv));
        if (ice && lightwork_water(LIGHTWORK_WATER_ICE_REFLECTIONS)) {
            lightwork_shade_ice(color, surface);
        }
#endif
#ifdef LIGHTWORK_TERRAIN_CAUSTICS
        if (lightwork_water(LIGHTWORK_WATER_CAUSTICS)) {
            lightwork_apply_caustics(color, surface);
        }
        if (lightwork_water(LIGHTWORK_WATER_OCEAN_WAVES)) {
            lightwork_ocean_swash(color, surface);
        }
#endif
    }
#endif
}

#endif
