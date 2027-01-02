#ifndef LIGHTWORK_LIGHT_POST_RAYS_COMPOSITE_GLSL
#define LIGHTWORK_LIGHT_POST_RAYS_COMPOSITE_GLSL

#include <lightwork:post_common.glsl>
#include <lightwork:light_post/rays_gate.glsl>

// Reads the light rays texture (a quarter, half or the full screen's size) with a depth-aware filter
// and returns the sRGB colour to screen-blend.
//
// Each rays texel was worked out along the view line of the screen pixel at its centre, with that
// pixel's depth. At Ultra the filter averages the 3 x 3 texels around a pixel, which is as wide as the slices'
// dither pattern and so takes it out, and weighs them by how close each texel's own depth is to the
// pixel's, so a leaf in front of bright sky takes the beams of the leaf, not of the sky: no
// stair-steps or halos along silhouettes. Where no texel matches (a thin
// twig) the plain average takes over. In every other quality light_rays_settle.fsh has averaged them.
//
// The rays texture holds the scattered light (red), the shaded length (green) and the total length
// (blue) of each view line, and in alpha the distance of the surface its texel was worked out for
// (light_rays.fsh), so the filter reads one texel per tap instead of the depth beside it. With
// shadeGate on (in air), rays only show where a good part of the view line is shaded (rays_gate.glsl).

// The sky's distance, and the farthest any surface counts: within what the rays texture's half
// floats hold (65504), far past any land.
const float LIGHTWORK_RAYS_SKY_DISTANCE = 60000.0;

float lightwork_rays_distance(vec2 uv, float depth) {
    return depth <= 0.0 ? LIGHTWORK_RAYS_SKY_DISTANCE : min(length(lightwork_position_from_depth(uv, depth)), LIGHTWORK_RAYS_SKY_DISTANCE);
}

// Where along the line of sight light in the air counts as being when the camera moves. It is spread over
// all of the line, and most of what can be seen of it is near.
const float LIGHTWORK_RAYS_AIR_DISTANCE = 24.0;

// Sunbeams aren't worked out in every frame ("Sunbeam updates"). Kept says how the camera stood when they last were
// (KeptSunbeams.write): the rows for x, y and w of the matrix from a place relative to today's camera to where it was on the
// screen then, and how far the camera has moved since, with 1 behind it if it is those beams that are shown now.
vec3 lightwork_rays_on_kept_screen(mat4 kept, vec3 position) {
    vec4 point = vec4(position, 1.0);
    return vec3(dot(kept[0], point), dot(kept[1], point), dot(kept[2], point));
}

// Where a point in the air was in a texture of this size when the beams were last worked out, in texture units. z is 1
// if that is this very texel, which has to be fetched then, as reading between texels would soften it time after
// time; 0 if it moved; below 0 if it was off the screen.
vec3 lightwork_rays_before(mat4 kept, vec3 position, ivec2 size) {
    vec3 before = lightwork_rays_on_kept_screen(kept, position);
    vec2 uv = before.xy / max(before.z, 1.0e-4) * 0.5 + 0.5;
    if (before.z <= 0.0 || any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
        return vec3(uv, -1.0);
    }
    vec2 moved = uv * vec2(size) - gl_FragCoord.xy;
    return vec3(uv, dot(moved, moved) < 0.75 ? 1.0 : 0.0);
}

// How surely a view line ends on the surface it ended on before: behind another there was another stretch of air.
float lightwork_rays_same_surface(float before, float now) {
    float tolerance = 0.05 * min(now, 4096.0) + 0.3;
    return exp(-max(abs(before - now) - tolerance, 0.0) / tolerance);
}

// Where a pixel finds its beams in the texture, and how far away what it shows was from the camera that they were
// worked out for. Both are its own in the frame that worked them out.
struct LightworkRaysPlace {
    vec2 uv;
    float surface;
};

LightworkRaysPlace lightwork_rays_place(mat4 kept, vec2 uv, float depth) {
    if (kept[3].w < 0.5) {
        return LightworkRaysPlace(uv, lightwork_rays_distance(uv, depth));
    }
    vec3 eye = lightwork_view_origin();
    vec3 direction = lightwork_view_direction(uv);
    vec3 surface = depth <= 0.0 ? direction * LIGHTWORK_RAYS_SKY_DISTANCE : lightwork_position_from_depth(uv, depth);
    vec3 before = lightwork_rays_on_kept_screen(kept, eye + direction * min(length(surface - eye), LIGHTWORK_RAYS_AIR_DISTANCE));
    return LightworkRaysPlace(before.xy / max(before.z, 1.0e-4) * 0.5 + 0.5,
        depth <= 0.0 ? LIGHTWORK_RAYS_SKY_DISTANCE : min(length(surface + kept[3].xyz), LIGHTWORK_RAYS_SKY_DISTANCE));
}

// Quick sunbeam edges (an option, off by default; sunbeams-high-121): the plain bilinear blend of
// the four texels around the pixel, without the depth test. No depth read and four taps instead of
// up to sixteen, but where a texel's view line ended on something else (a leaf against the sky) its beams
// spread a texel onto the pixel beside it: a thin glow along edges at a quarter and half resolution.
vec3 lightwork_rays_between(sampler2D rays, vec2 uv, vec2 texel) {
    ivec2 last = ivec2(1.0 / texel + 0.5) - 1;
    vec2 position = uv * (1.0 / texel) - 0.5;
    ivec2 base = ivec2(floor(position));
    vec2 blend = position - vec2(base);
    vec3 a = texelFetch(rays, clamp(base, ivec2(0), last), 0).rgb;
    vec3 b = texelFetch(rays, clamp(base + ivec2(1, 0), ivec2(0), last), 0).rgb;
    vec3 c = texelFetch(rays, clamp(base + ivec2(0, 1), ivec2(0), last), 0).rgb;
    vec3 d = texelFetch(rays, clamp(base + ivec2(1, 1), ivec2(0), last), 0).rgb;
    return mix(mix(a, b, blend.x), mix(c, d, blend.x), blend.y);
}

// The three sums at a pixel, or whatever a texture holds in its place, from the texels around it.
vec3 lightwork_rays_filtered(sampler2D rays, LightworkRaysPlace place, vec2 texel) {
    vec2 size = 1.0 / texel;
    ivec2 last = ivec2(size + 0.5) - 1;
    float here = place.surface;
    float tolerance = 0.05 * min(here, 4096.0) + 0.3;
    vec2 position = place.uv * size - 0.5;
    // Texels closer than one and a half count whole and the next one in part, three texels' worth along
    // each axis. The march's dither repeats every three, so each of its steps weighs the same.
    vec2 corner = position - 1.0;
    ivec2 first = ivec2(floor(corner + 1.0e-3));
    vec2 past = max(corner - vec2(first), vec2(0.0));
    // At the full resolution a pixel lies on its texel and there is no fourth.
    past *= step(0.01, past);
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    vec3 plain = vec3(0.0);
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            float share = (x == 0 ? 1.0 - past.x : x == 3 ? past.x : 1.0) * (y == 0 ? 1.0 - past.y : y == 3 ? past.y : 1.0);
            if (share <= 0.0) {
                continue;
            }
            vec4 value = texelFetch(rays, clamp(first + ivec2(x, y), ivec2(0), last), 0);
            float match = exp(-abs(value.a - here) / tolerance);
            sum += value.rgb * (share * match);
            weights += share * match;
            plain += value.rgb * share;
        }
    }
    return weights > 0.02 * 9.0 ? sum / weights : plain / 9.0;
}

// The same from a texture whose dither is gone already (light_rays_settle.fsh), which the four texels around the
// pixel are enough for. Where none of them saw what the pixel shows, such as a thin twig, the wider look finds one.
vec3 lightwork_rays_settled(sampler2D rays, LightworkRaysPlace place, vec2 texel) {
    ivec2 last = textureSize(rays, 0) - 1;
    float here = place.surface;
    float tolerance = 0.05 * min(here, 4096.0) + 0.3;
    vec2 position = place.uv / texel - 0.5;
    ivec2 base = ivec2(floor(position));
    vec2 blend = position - vec2(base);
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 4; i++) {
        ivec2 corner = ivec2(i & 1, i >> 1);
        vec4 value = texelFetch(rays, clamp(base + corner, ivec2(0), last), 0);
        vec2 share = mix(1.0 - blend, blend, vec2(corner));
        sum += vec4(value.rgb, 1.0) * (share.x * share.y * exp(-abs(value.a - here) / tolerance));
    }
    return sum.w > 0.05 ? sum.rgb / sum.w : lightwork_rays_filtered(rays, place, texel);
}

// How the rays are read, by a number the passes get.
const float LIGHTWORK_RAYS_QUICK = 1.0;
const float LIGHTWORK_RAYS_SETTLED = 2.0;

vec3 lightwork_rays_to_add(sampler2D rays, LightworkRaysPlace place, vec2 texel, vec3 lightColor, bool shadeGate, float filtering) {
    vec3 sum = filtering == LIGHTWORK_RAYS_QUICK ? lightwork_rays_between(rays, place.uv, texel)
        : filtering == LIGHTWORK_RAYS_SETTLED ? lightwork_rays_settled(rays, place, texel) : lightwork_rays_filtered(rays, place, texel);
    float shadedShare = sum.g / max(sum.b, 1.0e-3);
    float gate = shadeGate ? smoothstep(LIGHTWORK_RAYS_GATE.x, LIGHTWORK_RAYS_GATE.y, shadedShare) : 1.0;
    return lightwork_linear_to_srgb(min(lightColor * (sum.r * gate), vec3(1.0)));
}

#endif
