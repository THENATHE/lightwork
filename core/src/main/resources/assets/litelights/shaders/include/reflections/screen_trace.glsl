#ifndef LITELIGHTS_REFLECTIONS_SCREEN_TRACE_GLSL
#define LITELIGHTS_REFLECTIONS_SCREEN_TRACE_GLSL

#include <litelights:frame.glsl>
#include <litelights:loop_caps.glsl>
#include <litelights:water/uniforms.glsl>
#include <litelights:reflections/layout.glsl>

// Follows a ray over the screen from pixel to pixel, so nothing it crosses is missed and what it finds has no
// steps in it. Where a tile of the screen (or eight by eight of them) is all behind the ray, or all in front of
// it by more than anything is thick, the ray passes it in one step.
//
// Surfaces of the solid pass mirror the frame before, as theirs isn't finished yet.

const int LITE_SCREEN_TRACE_MAX_STEPS = 192;
// View depths from here on are the sky's.
const float LITE_SKY_DEPTH = 60000.0;

vec4 lite_scene_clip(vec4 position) {
#ifdef LITE_REFLECTS_LAST_FRAME
    return LiteViewProjectionPrev * position;
#else
    return LiteViewProjection * position;
#endif
}

bool lite_can_mirror_screen() {
    return LiteReflectionFlags.z > 0 && textureSize(LiteReflections, 0).x > 1 && textureSize(LiteScene, 0).x > 1;
}

// How far behind what is on the screen a ray still counts as meeting it, as nobody knows how thick things are.
float lite_scene_thickness(float depth) {
    return 0.6 + depth * 0.02;
}

vec2 lite_tile_depths(ivec2 tile, int level) {
    return texelFetch(LiteReflections, (level == 1 ? LITE_TILES_AT : LITE_BLOCKS_AT) + tile, 0).rg;
}

// How much of a reflection to take from a pixel: less and less of it towards the edges of the screen.
float lite_screen_edge_fade(vec2 pixel) {
    vec2 edge = min(pixel, LiteScreen.xy - pixel) / (LiteScreen.xy * 0.08);
    float fade = clamp(min(edge.x, edge.y), 0.0, 1.0);
    return fade * fade * (3.0 - 2.0 * fade);
}

// The scene's colour between pixels, leaving out neighbours at another depth.
vec3 lite_scene_colour(vec2 pixel, float depth) {
    vec2 corner = floor(pixel - 0.5);
    vec2 across = pixel - 0.5 - corner;
    ivec2 last = ivec2(LiteScreen.xy) - 1;
    float allowed = lite_scene_thickness(depth);
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 offset = ivec2(i & 1, i >> 1);
        vec4 texel = texelFetch(LiteScene, clamp(ivec2(corner) + offset, ivec2(0), last), 0);
        vec2 share = mix(1.0 - across, across, vec2(offset));
        float weight = share.x * share.y * step(abs(texel.a - depth), allowed) + 1.0e-5;
        sum += texel.rgb * weight;
        weights += weight;
    }
    return sum / weights;
}

// The colour of a place, if the camera sees it, with how much of it to take.
vec4 lite_scene_at(vec3 position) {
    vec4 clip = lite_scene_clip(vec4(position, 1.0));
    if (clip.w <= 0.05 || !lite_can_mirror_screen()) {
        return vec4(0.0);
    }
    vec2 pixel = (clip.xy / clip.w * 0.5 + 0.5) * LiteScreen.xy;
    if (any(lessThan(pixel, vec2(0.0))) || any(greaterThanEqual(pixel, LiteScreen.xy))) {
        return vec4(0.0);
    }
    float depth = texelFetch(LiteScene, ivec2(pixel), 0).a;
    if (abs(depth - clip.w) > 0.05 + clip.w * 0.01) {
        return vec4(0.0);
    }
    return vec4(lite_scene_colour(pixel, depth), lite_screen_edge_fade(pixel));
}

// The colour a ray meets on the screen within a number of blocks, with how much of it to take. Nothing for the sky.
// Up to a distance of known everything but mobs and other loose things is known not to be in its way.
vec4 lite_screen_trace(vec3 origin, vec3 direction, float farthestAlong, float known, int steps) {
    steps = lite_loop_cap(steps, LITE_SCREEN_TRACE_MAX_STEPS);
    vec4 startClip = lite_scene_clip(vec4(origin, 1.0));
    vec4 endClip = lite_scene_clip(vec4(origin + direction * farthestAlong, 1.0));
    const float nearestW = 0.05;
    if (startClip.w < nearestW) {
        return vec4(0.0);
    }
    if (endClip.w < nearestW) {
        float inFront = (startClip.w - nearestW) / (startClip.w - endClip.w);
        endClip = mix(startClip, endClip, inFront);
        farthestAlong *= inFront;
    }
    vec2 start = (startClip.xy / startClip.w * 0.5 + 0.5) * LiteScreen.xy;
    vec2 delta = (endClip.xy / endClip.w * 0.5 + 0.5) * LiteScreen.xy - start;
    float longest = max(abs(delta.x), abs(delta.y));
    if (longest < 1.0) {
        return vec4(0.0);
    }
    delta += vec2(equal(delta, vec2(0.0))) * 1.0e-3;
    vec2 leaves = (mix(vec2(0.0), LiteScreen.xy, step(vec2(0.0), delta)) - start) / delta;
    float lastT = min(1.0, min(leaves.x, leaves.y));

    float startInverse = 1.0 / startClip.w;
    float endInverse = 1.0 / endClip.w;
    float onePixel = 1.0 / longest;
    vec2 ahead = step(vec2(0.0), delta);
    float tile = float(LiteReflectionFlags.z);
    float sizes[3] = float[](1.0, tile, tile * float(LITE_TILES_PER_BLOCK));
    // Past the surface's own pixel and the one beside it.
    float t = onePixel * 1.5;
    int level = 0;
    for (int i = 0; i < steps && t < lastT; i++) {
        vec2 pixel = start + delta * t;
        float size = sizes[level];
        vec2 cell = floor(pixel / size);
        vec2 crossing = ((cell + ahead) * size - start) / delta;
        float next = clamp(min(crossing.x, crossing.y), t + onePixel * 0.05, lastT);
        float here = 1.0 / mix(startInverse, endInverse, t);
        float there = 1.0 / mix(startInverse, endInverse, next);
        float nearest = min(here, there);
        float farthest = max(here, there);
        vec2 depths = level == 0 ? texelFetch(LiteScene, ivec2(pixel), 0).aa : lite_tile_depths(ivec2(cell), level);
        float thickness = lite_scene_thickness(depths.y);
        // how many blocks along the ray this is
        if (here * t * endInverse * farthestAlong < known) {
            thickness = min(thickness, 0.3);
        }
        bool passes = farthest < depths.x || nearest > depths.y + thickness;
        if (!passes) {
            if (level > 0) {
                level--;
                continue;
            }
            vec2 found = start + delta * (t + next) * 0.5;
            return vec4(lite_scene_colour(found, depths.x), lite_screen_edge_fade(found));
        }
        t = next + onePixel * 0.02;
        if (level < 2 && any(notEqual(floor((start + delta * t) / sizes[level + 1]), floor(pixel / sizes[level + 1])))) {
            level++;
        }
    }
    return vec4(0.0);
}

// The sky a direction shows on the screen itself, clouds, stars and all, with how much of it to take.
vec4 lite_screen_sky(vec3 direction) {
    vec4 clip = lite_scene_clip(vec4(direction, 0.0));
    if (clip.w <= 0.0) {
        return vec4(0.0);
    }
    vec2 pixel = (clip.xy / clip.w * 0.5 + 0.5) * LiteScreen.xy;
    if (any(lessThan(pixel, vec2(1.0))) || any(greaterThan(pixel, LiteScreen.xy - 1.0))) {
        return vec4(0.0);
    }
    float depth = texelFetch(LiteScene, ivec2(pixel), 0).a;
    return depth < LITE_SKY_DEPTH ? vec4(0.0) : vec4(lite_scene_colour(pixel, depth), lite_screen_edge_fade(pixel));
}

#endif
