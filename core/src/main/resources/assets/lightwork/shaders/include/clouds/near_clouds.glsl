#ifndef LIGHTWORK_CLOUDS_NEAR_CLOUDS_GLSL
#define LIGHTWORK_CLOUDS_NEAR_CLOUDS_GLSL

// The Layered clouds round the camera as something to see through (render.feature.clouds.NearClouds): how much cloud a
// line of sight goes through, from the same boxes the faces are drawn from. A line that leaves the cloud a block away is
// nearly clear and one into its middle is white, so what is seen follows the cloud's shape on every side.

#include <lightwork:frame.glsl>
#include <lightwork:skyfog/lightning.glsl>
#include <lightwork:clouds/face_light.glsl>

// The boxes, one byte each and the layers of steps side by side: r of the shown build, g of the one it takes over from.
// b how deep in cloud a box is, in boxes across (render.feature.clouds.CloudDepths).
uniform sampler2D LayeredCloudsNear;

layout(std140) uniform LayeredNearInfo {
    vec4 NearCorner;    // xyz the lowest corner of the window of boxes, camera-relative; w how much of the shown build shows
    vec4 NearCount;     // x how many boxes the window has along x and z, y how many steps; z how full the moon is, w the most that a cloud hides
    vec4 NearColour;    // rgb the clouds' colour in this light and weather; a how thick they are, per block
    vec4 NearUnder;     // the undersides round the eye: x how near they are, 1 at them and under them, y how many steps of cloud
                        // over them, z how stormy they are; w the faces' colour as a multiple of NearColour, which the weather darkens
};

// The size of a box in blocks, and how many layers lie beside each other in the texture (NearClouds): numbers that the
// compiler knows, as every step of a line divides by them.
const vec3 NEAR_BOX = vec3(2.0, 4.0, 2.0);
const int NEAR_LAYERS_ACROSS = 4;
// The furthest a line is followed, in blocks: past it nothing shows through any more.
const float NEAR_REACH = 36.0;
// More boxes than there are on the way there.
const int NEAR_STEPS = 48;
// This far past the side of a box a line is surely in the next one, in blocks.
const float NEAR_NUDGE = 0.01;
// A line that starts at a face may just miss the box behind it, but not for longer than this.
const float NEAR_STARTS_WITHIN = 0.1;
// What still comes through at the reach, taken off everywhere so that it ends at none.
const float NEAR_LEFT = 0.013;

// A box: r and g its cloud, b how deep it is. The layers of steps lie beside each other.
vec3 lightwork_near_box(ivec3 box) {
    ivec2 corner = ivec2(box.y % NEAR_LAYERS_ACROSS, box.y / NEAR_LAYERS_ACROSS) * int(NearCount.x);
    return texelFetch(LayeredCloudsNear, corner + box.xz, 0).rgb;
}

bool lightwork_near_outside(ivec3 box) {
    // Below 0 is far over the count as well without a sign.
    return any(greaterThanEqual(uvec3(box), uvec3(NearCount.xyx)));
}

// Whether a place is in a box of cloud, as much as the build that has the box shows.
float lightwork_near_solid(vec3 position) {
    ivec3 box = ivec3(floor((position - NearCorner.xyz) / NEAR_BOX));
    if (lightwork_near_outside(box)) {
        return 0.0;
    }
    vec2 cloud = lightwork_near_box(box).rg;
    return mix(cloud.g, cloud.r, NearCorner.w);
}

// How much of what lies behind is hidden by the cloud that a line of sight starts in, up to where the line leaves it.
// The next cloud along the line has a face of its own, which answers for it. The line goes from box to box, and in the
// middle of a cloud over all the boxes at once that are sure to be cloud as well. Past what is enough it stops counting.
float lightwork_near_hides(vec3 start, vec3 direction, float end, float enough) {
    vec3 perBlock = 1.0 / mix(direction, vec3(1.0e-5), lessThan(abs(direction), vec3(1.0e-5)));
    vec3 ahead = vec3(greaterThan(perBlock, vec3(0.0)));
    vec3 from = start - NearCorner.xyz;
    float along = NEAR_NUDGE;
    float depth = 0.0;
    bool inCloud = false;
    end = min(end, NEAR_REACH);
    float most = -log(1.0 - min(enough, 1.0) * (1.0 - NEAR_LEFT));
    for (int count = 0; count < NEAR_STEPS && along < end && depth < most; count++) {
        ivec3 box = ivec3(floor((from + direction * along) / NEAR_BOX));
        if (lightwork_near_outside(box)) {
            break;
        }
        vec3 cloud = lightwork_near_box(box);
        float thickness = mix(cloud.g, cloud.r, NearCorner.w);
        if (thickness > 0.0) {
            inCloud = true;
        } else if (inCloud || along > NEAR_STARTS_WITHIN) {
            break;
        }
        // As deep as it is across, and up and down whole steps for that.
        float across = floor(cloud.b * 255.0 + 0.5);
        vec3 deep = vec3(across, ceil(across * 0.5), across);
        vec3 sides = ((vec3(box) - deep + ahead * (2.0 * deep + 1.0)) * NEAR_BOX - from) * perBlock;
        float next = min(min(sides.x, min(sides.y, sides.z)) + NEAR_NUDGE, end);
        depth += thickness * (next - along) * NearColour.a;
        along = next;
    }
    return clamp((1.0 - exp(-depth)) / (1.0 - NEAR_LEFT), 0.0, 1.0) * NearCount.w;
}

// The colour of the inside of a cloud, seen in a direction: lighter upwards, and warm toward a low sun, as its faces are.
// Close over its underside it is as grey as that, the more so the steeper the line goes up, and further in it clears to white.
vec3 lightwork_near_colour(vec3 direction) {
    float up = direction.y * 0.5 + 0.5;
    vec3 sunlit = mix(vec3(1.0), LightworkSunColor.rgb, 0.55);
    vec3 skyShade = mix(vec3(0.74, 0.78, 0.86), LightworkHazeColor.rgb * 1.1, 0.35);
    vec3 light = mix(skyShade, sunlit, 0.5 + 0.4 * up) * mix(0.84, 0.98, up);
    float lowSun = 1.0 - smoothstep(0.05, 0.45, abs(LightworkSunDirection.w));
    float toSun = max(dot(direction, LightworkSunDirection.xyz), 0.0);
    light += LightworkSunGlow.rgb * (0.35 + 0.65 * lowSun) * toSun * toSun * (1.0 - LightworkSunColor.a * 0.55) * 0.9;
    float under = NearUnder.x * up;
    light = mix(light, faceLight(DOWN, NearUnder.y, NearUnder.z) * NearUnder.w, under);
    vec3 colour = NearColour.rgb * light;
    float moonlit = mix(0.35 + 0.4 * up, 0.35 * (1.0 - 0.6 * NearUnder.z), under);
    colour += vec3(0.07, 0.08, 0.11) * NearCount.z * clamp(LightworkMoonDirection.w * 4.0, 0.0, 1.0) * LightworkAmbientColor.a * moonlit;
    return colour + lightwork_flash_cloud(direction * NEAR_REACH * 0.5) * 1.5;
}

#endif
