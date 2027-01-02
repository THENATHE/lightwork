#version 460
#extension GL_ARB_separate_shader_objects : require

#include <lightwork:frame.glsl>
#include <lightwork:loop_caps.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:post_common.glsl>
#include <lightwork:clouds/cloud_shade.glsl>
#include <lightwork:light_post/ray_pattern.glsl>
#include <lightwork:light_post/rays_composite.glsl>
#include <lightwork:light_post/rays_sky.glsl>

// Sunbeams, drawn at a quarter, half or the full resolution. Each pixel walks its line of sight
// through a run of slices at growing distances and adds, for each slice, the sunlight scattered
// toward the camera by the air between it and the previous slice, where the sun shadow map says
// sunlight reaches; leaves, walls and cave mouths cut that light into beams. The walk stops at the
// level's surface. A small per-pixel dither of each slice's sample point hides the steps between
// slices.
//
// The slices share out the way from the first to the surface, or to the farthest where that is nearer.
// Until 2.2.0 they stood at the same distances in every picture, each half as far again as the one before,
// so five of the thirteen were spent on the first five blocks and one had to do for twenty or more further
// off, where a beam's edge came out as a flight of stairs.
//
// The slices were once camera-facing billboards, one instance each, blended into this texture one
// after another (perf-sunbeams-120). Walking them in one pass keeps every sample where it was and
// the sums in registers, so the texture is written once instead of read and written per slice.
//
// The target holds three sums along the pixel's view line and its distance: red the scattered light
// (the composite gives it the sun's colour), green the length of shaded air, blue the length of air
// looked at, alpha how far the level's surface is from the camera (the composite's depth test reads
// it instead of the depth). Air that is lit all the way (open ground, over a forest, the sky) only
// makes a flat haze, not beams, so in air the composite shows rays only where a good part of the
// view line is shaded: under trees, through windows, at cave mouths. Before the sky and the clouds they
// come in more slowly, for which the shaded length is changed here (light_post/rays_gate.glsl).

uniform sampler2D DepthSampler;

layout(push_constant) uniform LightRays {
    vec4 Slices;   // x most slices, of which the last can be a part of one, y first slice distance, z how short they may get, w farthest distance
    vec4 Light;    // x strength of the scattered light, y texels along a side of the square the dither fills (3 or 5), w phase asymmetry g
    vec4 Medium;   // x density per block, y absorption per block (under water), z underwater (0 or 1), w isotropic share
    vec4 Target;   // xy one texel of this texture in texture units, z 1 to interleave the slices (Ultra), w the frame's parity
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// More than any quality sends (Ultra: 20 in air, 16 under water); the count itself comes from Slices.x.
const int LIGHTWORK_RAYS_MAX_SLICES = 40;

float phase(float cosine, float g) {
    float g2 = g * g;
    float denominator = 1.0 + g2 - 2.0 * g * cosine;
    return (1.0 - g2) / (12.566 * denominator * sqrt(denominator));
}

// Nine even steps in a square of 3 x 3 texels, neighbours far from each other. The composite averages
// just such a square, wherever it lies, so the pattern leaves no dots; 4 x 4 steps did.
float dither3(ivec2 pixel) {
    const float pattern[9] = float[9](0.0, 5.0, 7.0, 6.0, 2.0, 3.0, 4.0, 8.0, 1.0);
    return (pattern[pixel.x % 3 + pixel.y % 3 * 3] + 0.5) / 9.0;
}

// The same with 25 steps in 5 x 5 texels, for every quality but Ultra: light_rays_settle.fsh averages over such
// a square. Every row and every column of any of them has a step from each fifth.
float dither5(ivec2 pixel) {
    return (float((pixel.x + 2 * pixel.y) % 5 * 5 + (2 * pixel.x + pixel.y) % 5) + 0.5) / 25.0;
}

// Where a slice begins, as a share of the way: they get longer with the distance, but slowly.
float lightwork_rays_slice_at(int slice, float parts) {
    float share = min(float(slice) / parts, 1.0);
    return share * sqrt(share);
}

// A texel's line of sight, worked out once: where the eye is, in the world and on the pattern's plane, and which way
// the line goes. What differs from texel to texel stays in registers while a grid ray is on its way, so what little work
// the plane and a slice's own point are is done again for each slice.
struct LightworkRayLine {
    vec3 eye;
    vec3 direction;
    vec2 planeAtEye;
    mat2x3 planeAxes;
    float dither;
    bool underwater;
};

// What one slice from near to far adds to the three sums, weighted.
vec3 lightwork_rays_slice(LightworkRayLine line, float near, float far, float weight) {
    float span = far - near;
    float share = span * weight;
    float sampleDistance = near + span * line.dither;

    // a grid ray from the point in the air says whether the sun gets there
    float lit = lightwork_has_grid() ? lightwork_grid_sun_hard(lightwork_block_local(line.eye) + line.direction * sampleDistance) : 1.0;
    vec3 position = line.eye + line.direction * sampleDistance;
    // The beams fade out gently over the far 60 % of the slices' reach (fog098), so walking toward a
    // beam it grows nearer instead of a wall of light sliding along ahead. Past the shadows' reach
    // every point would count as lit; the farthest slice stops short of it, and this makes sure.
    float reach = (1.0 - smoothstep(Slices.w * 0.4, Slices.w, sampleDistance))
        * (1.0 - smoothstep(LightworkShadowParams.w * 0.9, LightworkShadowParams.w, length(position.xz)));
    vec3 added = vec3(0.0, (1.0 - lit) * reach * share, reach * share);
    // Shaded air scatters nothing, so only lit air needs the pattern, the absorption and the clouds. A
    // cloud's shade dims the beams without counting as shaded air, which would draw beams on open ground.
    if (lit * reach > 0.0) {
        float pattern = lightwork_lp_ray_pattern_on_plane(line.planeAtEye + line.direction * line.planeAxes * sampleDistance, line.underwater);
        float transmittance = exp(-Medium.y * sampleDistance);
        added.x = lit * reach * pattern * transmittance * share * lightwork_cloud_shade(position).y;
    }
    return added;
}

void main() {
    // The screen pixel at this texel's centre, worked out as the upsample works it out. At a quarter and
    // half resolution that is a corner between four pixels, and taking another of them here than there
    // gave leaves the beams of the sky beside them, in rings around every gap.
    vec2 centre = (vec2(ivec2(gl_FragCoord.xy)) + 0.5) * Target.xy;
    float depth = texture(DepthSampler, centre).r;
    // Distances are along the line of sight from the eye, which view bobbing moves off the camera.
    vec3 eye = lightwork_view_origin();
    vec3 direction = lightwork_view_direction(texCoord);

    LightworkRayLine line;
    vec3 end = lightwork_position_from_depth(texCoord, depth);
    float surface = depth <= 0.0 ? 1.0e9 : length(end - eye);
    line.underwater = Medium.z > 0.5;
    float surfaceFromCamera = lightwork_rays_distance(centre, depth);
    line.dither = Light.y > 4.0 ? dither5(ivec2(gl_FragCoord.xy)) : dither3(ivec2(gl_FragCoord.xy));
    line.eye = eye;
    line.direction = direction;
    // The pattern's plane follows the line of sight linearly.
    line.planeAxes = lightwork_lp_pattern_axes(line.underwater);
    vec3 patternEye = lightwork_lp_pattern_position(eye);
    line.planeAtEye = vec2(dot(patternEye, line.planeAxes[0]), dot(patternEye, line.planeAxes[1]));

    float way = min(surface, Slices.w) - Slices.y;
    vec3 sums = vec3(0.0);
    if (way > 0.0) {
        // Close surfaces need fewer.
        int count = min(lightwork_loop_count(ceil(Slices.x), LIGHTWORK_RAYS_MAX_SLICES), int(way / Slices.z) + 1);
        bool interleaved = Target.z > 0.5;
        // Interleaved, for light_rays_gather.fsh to put together: of each pair of slices this pixel takes the
        // even or the odd one at twice its weight, the pixels beside it and the next frame the other, so
        // two frames' sums together are the full walk's.
        int apart = interleaved ? 2 : 1;
        count += interleaved ? count & 1 : 0;
        // In bad weather there are fewer, by parts of one: the farthest gets shorter until it is gone.
        float parts = min(float(count), Slices.x);
        int first = interleaved ? (int(gl_FragCoord.x) + int(gl_FragCoord.y) + int(Target.w)) & 1 : 0;
        for (int taken = 0; taken < LIGHTWORK_RAYS_MAX_SLICES; taken++) {
            int slice = first + taken * apart;
            if (slice >= count) {
                break;
            }
            sums += lightwork_rays_slice(line, Slices.y + way * lightwork_rays_slice_at(slice, parts),
                Slices.y + way * lightwork_rays_slice_at(slice + 1, parts), float(apart));
        }
    }
    if (!line.underwater && lightwork_rays_end_in_sky(depth, end, direction)) {
        sums.y = lightwork_rays_shaded_before_sky(sums.y, sums.z);
    }
    vec3 travel = lightwork_lp_ray_direction(line.underwater);
    float scatter = mix(phase(dot(direction, -travel), Light.w), 0.08, Medium.w);
    fragColor = vec4(Light.x * scatter * Medium.x * sums.x, sums.y, sums.z, surfaceFromCamera);
}
