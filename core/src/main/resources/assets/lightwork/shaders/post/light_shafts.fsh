#version 460
// Rays through the world, for devices with ray tracing only. Extensions have to come before anything else.
#extension GL_ARB_separate_shader_objects : require
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#define LIGHTWORK_TRACED_SUN

#include <lightwork:frame.glsl>
#include <lightwork:loop_caps.glsl>
#include <lightwork:shadow.glsl>
#include <lightwork:post_common.glsl>
#include <lightwork:skyfog/atmosphere.glsl>
#include <lightwork:clouds/cloud_shade.glsl>
#include <lightwork:light_post/ray_pattern.glsl>
#include <lightwork:light_post/rays_composite.glsl>
#include <lightwork:light_post/rays_sky.glsl>

// Ray traced sunbeams and lamp shafts, at half the resolution unless its row says otherwise. Like
// light_rays.fsh each pixel walks its line of sight, but at every step a ray goes to the sun, so beams have the edges and the colours of
// what they come through, and the air is as thick as the haze and mist drawn there. Two more rays go
// to lamps near the line of sight. Every frame looks at other points, which light_shafts_smooth.fsh
// averages.
//
// The steps can be spread over frames (SunbeamSpread): a pixel then sends rays from every Nth step only and
// counts them N times, the pixels around it take other steps, and after N frames each has had them all.
// How much of the line is shaded is joined over the frames right here, because the beams go by it
// in a way that isn't a straight line: a frame's few steps alone would settle on other beams.
//
// The first target holds the light to add (rgb) and how far the surface is that the line of sight ends at,
// the second the shaded share of the line and how many frames are in it.

uniform sampler2D DepthSampler;
uniform sampler2D HistorySampler;       // what light_shafts_smooth.fsh made the frame before
uniform sampler2D ShadeHistorySampler;  // the second target of the frame before

layout(push_constant) uniform LightShafts {
    uvec4 Scene;   // xy the address of the TracedSun, 0 while the scene around the camera isn't there; zw that of the ShaftLamps, 0 for none
    vec4 Slices;   // x slice count, 0 for no sunbeams, y first slice distance, z distance ratio between slices, w farthest distance
    vec4 Light;    // x strength of the sunbeams, y strength of the lamp shafts, z phase asymmetry g, w isotropic share
    vec4 Target;   // xy the most frames that are joined, x where the picture stands still, y where it moves, z the frame's place in the noise, w 1 when the histories can be used
    vec4 Spread;   // x frames the steps are spread over, y how much further a row of pixels is than the one below it, z the frame's turn, w the round's place in the noise
    vec4 KeptAcross;   // the first three columns of what light_post/rays_composite.glsl calls kept, the camera of the last time
    vec4 KeptUp;
    vec4 KeptAhead;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
layout(location = 1) out vec4 shade;

struct ShaftLamp {
    vec3 position; // relative to the camera
    float radius;
    vec3 color;
    uint mobMask; // 0 if no mobs are to be looked for
};

// Written by ShaftLamps.
layout(buffer_reference, std430, buffer_reference_align = 16) readonly buffer ShaftLamps {
    uvec2 scene;
    uvec2 sections;
    uvec2 mobScene;
    uvec2 mobTable;
    vec3 cameraInScene;
    uint count;
    ShaftLamp at[];
};

const int MAX_SLICES = 40;
const int MAX_SPREAD = 10;
// same as in ShaftLamps
const int MAX_LAMPS = 64;
const int LAMP_RAYS = 2;
// Rays end this far before a lamp, as those for its light on surfaces do.
const float LAMP_CLEARANCE = 0.05;

// How much light the air scatters compared to the even air of the other sunbeam qualities: a little
// less where it is clear, and up to three times as much in thick mist.
const float CLEAR_AIR = 0.75;
const float HAZE_SCATTER = 60.0;
const float MIST_SCATTER = 170.0;

float phase(float cosine, float g) {
    float g2 = g * g;
    float denominator = 1.0 + g2 - 2.0 * g * cosine;
    return (1.0 - g2) / (12.566 * denominator * sqrt(denominator));
}

// Noise that is even over any few pixels next to each other, moved on by the golden ratio each frame.
float shaftNoise(vec2 pixel, float index) {
    float gradient = fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
    return fract(gradient + index * 0.61803399);
}

// How much of the light on its way each block of air at a point takes away, in x by haze and in y by mist.
vec2 airAt(vec3 position, float distance) {
    vec2 air = vec2(0.0);
    if (lightwork_feature(LIGHTWORK_FEATURE_HAZE)) {
        air.x = LightworkHazeColor.a * exp(-LightworkHazeShape.x * max(LightworkHazeShape.y + position.y, 0.0));
    }
    if (lightwork_feature(LIGHTWORK_FEATURE_GROUND_MIST)) {
        air.y = LIGHTWORK_MIST_DENSITY * LightworkHazeShape.z * exp(-LIGHTWORK_MIST_FALLOFF * max(LightworkHazeShape.w + position.y, 0.0))
            * smoothstep(3.0, 20.0, distance) * lightwork_wisps(position, distance);
    }
    return air;
}

float scatteringOf(vec2 air) {
    return CLEAR_AIR + HAZE_SCATTER * air.x + MIST_SCATTER * air.y;
}

// Whether the sun gets to a point that hardware rays don't reach, by a ray through the block grid.
float litOnGrid(vec3 position) {
    return lightwork_has_grid() ? lightwork_grid_sun_hard(lightwork_block_local(position)) : 1.0;
}

// What the sun looks like from a point in the air, as far as hardware rays reach. A grid ray answers for what
// is further away, from a little before the ray's end so that nothing between the two is left out.
vec3 sunFromAir(TracedSun sun, vec3 position) {
    vec3 direction = LightworkShadowLightDirection.xyz;
    float rayLength = lengthInScene(sun, position, direction);
    float beyond = litOnGrid(position + direction * (rayLength - min(rayLength * 0.5, SUN_MAP_OVERLAP)));
    if (beyond <= 0.0) {
        return vec3(0.0);
    }
    vec3 origin = sun.cameraInScene + position;
    vec3 light = beyond * lightAlongRay(sun.scene, sun.sections, sun.farScene, sun.farSections, MASK_TERRAIN | MASK_PLANTS, origin, direction, rayLength);
    if ((sun.flags & SUN_HAS_MOBS) != 0u && light != vec3(0.0)) {
        light *= lightPastMobs(sun.mobScene, sun.mobTable, MASK_SUN_ENTITIES, origin, direction, rayLength);
    }
    return light;
}

// How much of the light at a point comes from rays, the rest being the kept map's (tracedSunShare for
// this pass, which has the address in its own constants).
float shareOfRays(vec3 position) {
    if (Scene.xy == uvec2(0u)) {
        return 0.0;
    }
    TracedSun sun = TracedSun(Scene.xy);
    if (sun.reach <= 0.0) {
        return 0.0;
    }
    vec3 inside = min(position - sun.boxMin, sun.boxMax - position);
    return smoothstep(0.0, SUN_BOX_FADE, min(inside.x, min(inside.y, inside.z)))
        * (1.0 - smoothstep(sun.reach * 0.75, sun.reach, length(position)));
}

vec3 sunlightAt(vec3 position) {
    float traced = shareOfRays(position);
    vec3 light = traced < 1.0 ? vec3(litOnGrid(position)) : vec3(0.0);
    return traced > 0.0 ? mix(light, sunFromAir(TracedSun(Scene.xy), position), traced) : light;
}

// A walk along the line of sight, and where it is.
struct Walk {
    vec3 eye;
    vec3 direction;
    float surface;
    int slice;
    float near;
    float hidden;    // how much of the light the air up to here takes away
    float shaded;
    float lookedAt;
};

// One step of it: the point it looks at and the air there.
struct Step {
    float along;
    float span;
    float reach;
    vec3 position;
    vec2 air;
};

bool isOver(Walk walk, int count) {
    return walk.slice >= count || walk.near >= min(min(walk.near * Slices.z, Slices.w), walk.surface);
}

Step stepOf(Walk walk) {
    Step here;
    here.span = min(min(walk.near * Slices.z, Slices.w), walk.surface) - walk.near;
    here.along = walk.near + here.span * shaftNoise(gl_FragCoord.xy, Spread.w + float(walk.slice) * 3.0);
    here.position = walk.eye + walk.direction * here.along;
    // Fades out toward the farthest slice and the end of the shadow map, like the other qualities.
    here.reach = (1.0 - smoothstep(Slices.w * 0.4, Slices.w, here.along))
        * (1.0 - smoothstep(LightworkShadowParams.w * 0.9, LightworkShadowParams.w, length(here.position.xz)));
    here.air = airAt(here.position, here.along);
    return here;
}

void goOn(inout Walk walk, Step here) {
    walk.lookedAt += here.reach * here.span;
    walk.hidden += (here.air.x + here.air.y) * here.span;
    walk.near *= Slices.z;
    walk.slice++;
}

// The light of the sun in the air, before the shaded share of the line decides how much of it shows. A
// pixel that has yet to see every step (isNew) asks the kept map about the others, for that share only.
vec3 sunbeams(vec3 eye, vec3 direction, float surface, bool isNew, out float shadedShare) {
    int count = lightwork_loop_count(Slices.x, MAX_SLICES);
    int frames = max(lightwork_loop_count(Spread.x, MAX_SPREAD), 1);
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    int turn = (pixel.x + pixel.y * int(Spread.y) + int(Spread.z)) % frames;
    mat2x3 axes = lightwork_lp_pattern_axes(false);
    vec3 light = vec3(0.0);
    Walk walk = Walk(eye, direction, surface, 0, Slices.y, 0.0, 0.0, 0.0);
    // Every pixel passes the steps that aren't its turn first, so that neighbours send their rays together.
    for (int taken = 0; taken < MAX_SLICES; taken++) {
        for (int passed = 0; passed < MAX_SPREAD; passed++) {
            if (walk.slice >= turn + taken * frames || isOver(walk, count)) {
                break;
            }
            Step other = stepOf(walk);
            if (isNew) {
                walk.shaded += (1.0 - litOnGrid(other.position)) * other.reach * other.span;
            }
            goOn(walk, other);
        }
        if (isOver(walk, count)) {
            break;
        }
        Step here = stepOf(walk);
        vec3 sunlight = sunlightAt(here.position);
        walk.shaded += (1.0 - max(sunlight.r, max(sunlight.g, sunlight.b))) * here.reach * here.span * (isNew ? 1.0 : float(frames));
        if (sunlight != vec3(0.0) && here.reach > 0.0) {
            vec3 world = lightwork_lp_pattern_position(here.position);
            float pattern = lightwork_lp_ray_pattern_on_plane(vec2(dot(world, axes[0]), dot(world, axes[1])), false);
            float extinction = here.air.x + here.air.y;
            // A cloud's shade dims the beams; it isn't counted as shaded air above (light_rays.fsh).
            light += sunlight * (here.reach * lightwork_cloud_shade(here.position).y * pattern * scatteringOf(here.air)
                * exp(-walk.hidden - extinction * (here.along - walk.near)) * here.span);
        }
        goOn(walk, here);
    }
    shadedShare = walk.shaded / max(walk.lookedAt, 1.0e-3);
    float scatter = mix(phase(dot(direction, LightworkSunDirection.xyz), Light.z), 0.08, Light.w);
    return light * LightworkSunColor.rgb * (Light.x * scatter * float(frames));
}

// A lamp whose light reaches the line of sight, with what is needed to pick a point on it.
struct NearLamp {
    int index;
    float weight;
    float closest;   // where the line passes closest to it
    float apart;     // and how close that is
    float fromAngle; // the ends of its reach along the line, as seen from the lamp
    float toAngle;
};

// Points are picked evenly by angle as seen from the lamp, so most are where it is bright. Which lamp a
// ray goes to is drawn by lot, with chances after how much light each could add at most.
vec3 lampShafts(vec3 eye, vec3 direction, float surface) {
    ShaftLamps lamps = ShaftLamps(Scene.zw);
    int count = lightwork_loop_cap(int(lamps.count), MAX_LAMPS);
    NearLamp chosen[LAMP_RAYS];
    float lots[LAMP_RAYS];
    for (int ray = 0; ray < LAMP_RAYS; ray++) {
        chosen[ray].index = -1;
        lots[ray] = shaftNoise(gl_FragCoord.xy + vec2(47.0, 17.0) * float(ray + 1), Target.z);
    }
    float total = 0.0;
    for (int i = 0; i < MAX_LAMPS; i++) {
        if (i >= count) {
            break;
        }
        ShaftLamp lamp = lamps.at[i];
        vec3 toLamp = lamp.position - eye;
        float closest = dot(toLamp, direction);
        float apartSquared = max(dot(toLamp, toLamp) - closest * closest, 0.0);
        float halfSquared = lamp.radius * lamp.radius - apartSquared;
        if (halfSquared <= 0.0) {
            continue;
        }
        float halfLength = sqrt(halfSquared);
        float from = max(closest - halfLength, 0.0);
        float to = min(closest + halfLength, surface);
        if (from >= to) {
            continue;
        }
        NearLamp near;
        near.index = i;
        near.closest = closest;
        near.apart = sqrt(apartSquared + 0.01);
        near.fromAngle = atan((from - closest) / near.apart);
        near.toAngle = atan((to - closest) / near.apart);
        float edge = 1.0 - sqrt(apartSquared) / lamp.radius;
        near.weight = max(lamp.color.r, max(lamp.color.g, lamp.color.b)) * edge * edge * (near.toAngle - near.fromAngle) / near.apart;
        if (near.weight <= 0.0) {
            continue;
        }
        total += near.weight;
        float chance = near.weight / total;
        for (int ray = 0; ray < LAMP_RAYS; ray++) {
            if (lots[ray] < chance) {
                chosen[ray] = near;
                lots[ray] /= chance;
            } else {
                lots[ray] = (lots[ray] - chance) / (1.0 - chance);
            }
        }
    }

    vec3 light = vec3(0.0);
    for (int ray = 0; ray < LAMP_RAYS; ray++) {
        NearLamp near = chosen[ray];
        if (near.index < 0) {
            continue;
        }
        ShaftLamp lamp = lamps.at[near.index];
        float angle = mix(near.fromAngle, near.toAngle, shaftNoise(gl_FragCoord.xy + vec2(5.0, 71.0) * float(ray + 1), Target.z));
        float offset = near.apart * tan(angle);
        float along = clamp(near.closest + offset, 0.0, surface);
        vec3 position = eye + direction * along;
        vec3 toLamp = lamp.position - position;
        float distanceToLamp = length(toLamp);
        float falloff = max(1.0 - distanceToLamp / lamp.radius, 0.0);
        if (falloff <= 0.0) {
            continue;
        }
        vec3 toward = toLamp / max(distanceToLamp, 1.0e-3);
        float rayLength = distanceToLamp - LAMP_CLEARANCE;
        vec3 seen = vec3(1.0);
        if (rayLength > 0.0) {
            vec3 origin = lamps.cameraInScene + position;
            seen = lightAlongRay(lamps.scene, lamps.sections, MASK_TERRAIN | MASK_PLANTS, origin, toward, rayLength);
            if (lamp.mobMask != 0u && seen != vec3(0.0)) {
                seen *= lightPastMobs(lamps.mobScene, lamps.mobTable, lamp.mobMask, origin, toward, rayLength);
            }
        }
        // The chance of this point along the line and of this lamp both divide out of most of it.
        float spread = near.apart * near.apart + offset * offset;
        float inverseChance = (near.toAngle - near.fromAngle) / near.apart * spread * total / near.weight;
        vec2 air = airAt(position, along);
        float reaching = falloff * falloff / (distanceToLamp * distanceToLamp + 0.35);
        light += lamp.color * seen * (reaching * scatteringOf(air) * exp(-(air.x + air.y) * along) * inverseChance / float(LAMP_RAYS));
    }
    return light * Light.y;
}

// The shaded share of the line of sight as the last frames had it, and how many of them count. None do
// where the pixel was off the screen or behind another surface.
vec2 shadeBefore(vec3 air, float distance) {
    vec3 found = lightwork_rays_before(mat4(KeptAcross, KeptUp, KeptAhead, vec4(0.0)), air, textureSize(HistorySampler, 0));
    if (found.z < 0.0) {
        return vec2(0.0);
    }
    bool still = found.z > 0.5;
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 before = still ? texelFetch(ShadeHistorySampler, pixel, 0).xy : texture(ShadeHistorySampler, found.xy).xy;
    float distanceBefore = still ? texelFetch(HistorySampler, pixel, 0).a : texture(HistorySampler, found.xy).a;
    float most = still ? Target.x : Target.y;
    return vec2(before.x, min(before.y, most - 1.0) * lightwork_rays_same_surface(distanceBefore, distance));
}

void main() {
    // The distance the upsample compares with, as in light_rays.fsh.
    vec2 centre = (vec2(ivec2(gl_FragCoord.xy)) + 0.5) / vec2(textureSize(HistorySampler, 0));
    float depth = texture(DepthSampler, centre).r;
    vec3 eye = lightwork_view_origin();
    vec3 direction = lightwork_view_direction(centre);
    vec3 end = lightwork_position_from_depth(centre, depth);
    float surface = depth <= 0.0 ? 1.0e9 : length(end - eye);

    float distance = lightwork_rays_distance(centre, depth);
    vec2 before = Target.w > 0.5 ? shadeBefore(eye + direction * min(distance, LIGHTWORK_RAYS_AIR_DISTANCE), distance) : vec2(0.0);
    float joined = before.y + 1.0;

    vec3 light = vec3(0.0);
    float shaded = 0.0;
    if (Slices.x > 0.0) {
        float shadedNow;
        light = sunbeams(eye, direction, surface, joined < Spread.x, shadedNow);
        shaded = mix(before.x, shadedNow, 1.0 / joined);
        // Air that is lit all the way is only a haze, which is drawn already (light_rays.fsh).
        vec2 gate = lightwork_rays_end_in_sky(depth, end, direction) ? LIGHTWORK_RAYS_SKY_GATE : LIGHTWORK_RAYS_GATE;
        light *= smoothstep(gate.x, gate.y, shaded);
    }
    if (Scene.zw != uvec2(0u)) {
        light += lampShafts(eye, direction, surface);
    }
    fragColor = vec4(min(light, vec3(4.0)), distance);
    shade = vec4(shaded, joined, 0.0, 0.0);
}
