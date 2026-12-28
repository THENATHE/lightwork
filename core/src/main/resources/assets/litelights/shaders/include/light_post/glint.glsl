#ifndef LITELIGHTS_LIGHT_POST_GLINT_GLSL
#define LITELIGHTS_LIGHT_POST_GLINT_GLSL

#include <litelights:frame.glsl>
#include <litelights:material.glsl>
#include <litelights:surface.glsl>
#include <litelights:pixel_lock.glsl>
#include <litelights:light_post/ray_pattern.glsl>

// The sun's sparkle on blocks and water. A file of its own because light that is added to the terrain
// later asks it too, so that a surface doesn't shine twice from the same sun (highlights.glsl).

// The face's main axis, for snapping to the face's texel grid. Water surfaces tilt a little where
// they flow, but their texels still follow the block grid.
vec3 lite_lp_axis_normal(vec3 normal) {
    vec3 a = abs(normal);
    if (a.y >= a.x && a.y >= a.z) {
        return vec3(0.0, sign(normal.y), 0.0);
    }
    return a.x >= a.z ? vec3(sign(normal.x), 0.0, 0.0) : vec3(0.0, 0.0, sign(normal.z));
}

// How strongly the sun shines right now: day, sun above the horizon, not too much rain.
float lite_lp_sun_power() {
    float aboveHorizon = smoothstep(0.0, 0.12, LiteSunDirection.w);
    return LiteSunColor.a * aboveHorizon * (1.0 - 0.85 * LiteWeather.x);
}

// How open to the sky a surface is, from its sky light.
float lite_lp_sky_openness(vec2 lightCoord) {
    return smoothstep(0.55, 0.95, lightCoord.y / 240.0);
}

// --- Glint ------------------------------------------------------------------------------------

// LiteFeatureValuesC.y holds the glint switches (LightPostFrame): which materials glint above
// water, and how the water's sparkles move; above bit 8, the ground's softness and intensity.
// LiteFeatureValuesC.x holds the water's softness and intensity.
const int LITE_GLINT_WATER = 1;
const int LITE_GLINT_ICE_SNOW = 2;
const int LITE_GLINT_METAL_GLASS = 4;
const int LITE_GLINT_SAND_STONE = 8;
const int LITE_GLINT_MOTION_SHIFT = 4;   // 0 still (viewpoint only), 1 gentle, 2 lively
const int LITE_GLINT_ORES = 64;          // ores and crystals (light_post/ore_glint.glsl)

int lite_lp_glint_switches() {
    return int(LiteFeatureValuesC.y + 0.5);
}

// A softness and an intensity packed by GlintScale.pack: softness in hundredths from -1 in the
// low byte, intensity in hundredths in the next. Softness 0 to 1 is the scale of the old Glint
// softness slider; below 0 is crisper still, above 1 softer still.
vec2 lite_lp_glint_tuning(int packed) {
    return vec2(float(packed & 255) * 0.01 - 1.0, float((packed >> 8) & 255) * 0.01);
}

// The switch a material's glint belongs to, or 0 for materials that never glint (plants and
// leaves, glowing blocks). Stone and the other plain blocks go with sand, and so does the rock
// around the ore in an ore block. Crystals have only their own sparkle (ore_glint.glsl).
int lite_lp_glint_group(int material) {
    if (material == LITE_MATERIAL_WATER) {
        return LITE_GLINT_WATER;
    }
    if (material == LITE_MATERIAL_ICE || material == LITE_MATERIAL_SNOW) {
        return LITE_GLINT_ICE_SNOW;
    }
    if (material == LITE_MATERIAL_METAL || material == LITE_MATERIAL_GLASS) {
        return LITE_GLINT_METAL_GLASS;
    }
    if (material == LITE_MATERIAL_SAND || material == LITE_MATERIAL_DEFAULT || material == LITE_MATERIAL_FARMLAND
            || lite_material_is_ore(material)) {
        return LITE_GLINT_SAND_STONE;
    }
    return 0;
}

// How bright the glint of each group is, and what share of its cells can catch the sun.
float lite_lp_glint_weight(int group) {
    return group == LITE_GLINT_WATER || group == LITE_GLINT_ICE_SNOW ? 1.0 : group == LITE_GLINT_METAL_GLASS ? 0.75 : 0.5;
}

float lite_lp_glint_share(int group) {
    return group == LITE_GLINT_WATER ? 0.4 : group == LITE_GLINT_SAND_STONE ? 0.035 : 0.6;
}

// Screen pixels per block on a surface at this camera-relative position, from the level's
// projection: the projection's vertical scale is the length of the y row of the view-projection
// matrix (the view part only rotates).
float lite_lp_pixels_per_block(vec3 position) {
    vec4 clip = LiteViewProjection * vec4(position, 1.0);
    float scale = length(vec3(LiteViewProjection[0][1], LiteViewProjection[1][1], LiteViewProjection[2][1]));
    return LiteScreen.y * 0.5 * scale / max(clip.w, 0.05);
}

// One glint cell: a texel of the texture on a block, or of the water's grid. Where texels are smaller
// than a screen pixel (a high-resolution pack a little way off) a cell is 2 x 2 of them, 4 x 4 and so
// on, still between the same lines, or the sparkles would only shimmer.
struct LiteGlintCell {
    vec3 centre;   // camera-relative
    ivec3 place;   // the block, or on water the cell itself
    ivec3 part;    // the cell inside the block's texture, and which way the face looks
};

int lite_lp_cell_doublings(float texelsPerPixel) {
    return clamp(int(ceil(log2(max(texelsPerPixel, 1.0e-4)))), 0, 8);
}

LiteGlintCell lite_lp_block_cell(LiteSurface surface, vec3 axis) {
    int doublings = lite_lp_cell_doublings(lite_texelsPerPixel);
    ivec2 cell = lite_texel() >> doublings;
    // Counted in whole texels first. With each middle as a number of its own, the texel is kept through the sun's ray
    // twice, once as whole numbers and once not.
    vec2 toCentre = vec2((cell << doublings) - lite_texel()) + 0.5 * float(1 << doublings) - 0.5;
    vec3 texelCentre = surface.position + lite_to_texel_centre();
    LiteGlintCell glint;
    glint.centre = texelCentre + lite_texelU * toCentre.x + lite_texelV * toCentre.y;
    glint.place = LiteCameraBlock.xyz + ivec3(floor(lite_block_local(texelCentre) - axis * (1.0 / 256.0)));
    glint.part = ivec3(cell, int(dot(axis, vec3(1.0, 2.0, 3.0))));
    return glint;
}

LiteGlintCell lite_lp_water_cell(vec3 position, vec3 axis, float texelsPerBlock, float texelsPerPixel) {
    int doublings = lite_lp_cell_doublings(texelsPerPixel);
    vec3 local = lite_block_local(position);
    ivec3 origin = LiteCameraBlock.xyz * int(texelsPerBlock);
    ivec3 cell = (origin + ivec3(floor((local - axis * (1.0 / 256.0)) * texelsPerBlock))) >> doublings;
    vec3 centre = (vec3((cell << doublings) - origin) + 0.5 * float(1 << doublings)) / texelsPerBlock;
    LiteGlintCell glint;
    glint.centre = lite_camera_relative(mix(centre, local, step(vec3(0.5), abs(axis))));
    glint.place = cell;
    glint.part = ivec3(0);
    return glint;
}

// Sun sparkle on blocks and on the water surface. Each glint cell (LiteGlintCell)
// has its own fixed tilt: at low softness the tilts are large and the highlight sharp, so a few
// cells flash; at high softness the highlight spreads into a sheen. Which cells catch the sun
// depends on where they are seen from, so the sparkles shift as the viewer moves. On water a slow
// wave drift turns the tilts over a few seconds and each sparkle fades in and out over about a
// third of a second (Water sparkle motion: Still keeps only the viewpoint). Far water, where a cell
// is smaller than a pixel, gets a soft sheen instead of dots. Faces turned away from the sun never
// glint; sand and stone only glimmer, rarely, with the sun low.
vec3 lite_glint(LiteSurface surface) {
    bool underwater = lite_feature(LITE_FEATURE_CAMERA_UNDERWATER);
    if (underwater ? !lite_feature(LITE_FEATURE_UNDERWATER_GLINT) : !lite_feature(LITE_FEATURE_TERRAIN_GLINT)) {
        return vec3(0.0);
    }
    int switches = lite_lp_glint_switches();
    int group = lite_lp_glint_group(surface.material);
    bool water = group == LITE_GLINT_WATER;
    // Under water every lit surface may sparkle (Glint under water); above it, each group has its switch.
    if (group == 0 || (!underwater && (switches & group) == 0)) {
        return vec3(0.0);
    }

    vec3 axis = lite_lp_axis_normal(surface.normal);
    // Seen from below, the water surface's normal faces down, but the sun lights it from above.
    vec3 litSide = underwater && water ? vec3(0.0, 1.0, 0.0) : axis;
    float towardSun = dot(litSide, LiteSunDirection.xyz);
    float facesSun = water ? smoothstep(0.0, 0.06, towardSun) : smoothstep(0.03, 0.2, towardSun);
    float strength = lite_lp_glint_weight(group) * (underwater ? 0.6 : 1.0) * lite_lp_sky_openness(surface.lightCoord)
        * lite_lp_sun_power() * surface.shadow * facesSun;
    if (group == LITE_GLINT_SAND_STONE && !underwater) {
        // Sand and stone: only a glimmer while the sun is low.
        strength *= 1.0 - smoothstep(0.2, 0.42, LiteSunDirection.w);
    }
    // Snow and leaves hide the block, and a puddle is a mirror of its own.
    strength *= 1.0 - max(lite_covered, group == LITE_GLINT_SAND_STONE ? lite_puddled : 0.0);
    // Water's sliders also tune everything that glints while the camera is under water.
    vec2 tuning = lite_lp_glint_tuning(water || underwater ? int(LiteFeatureValuesC.x + 0.5) : switches >> 8);
    float smoothness = clamp(tuning.x, 0.0, 1.0);
    float crisp = max(-tuning.x, 0.0);           // ground below the old 0: rarer, smaller, crisper sparkles
    float spread = max(tuning.x - 1.0, 0.0);     // water past the old 1: a wider, flatter sheen
    strength *= tuning.y;
    if (strength <= 0.001) {
        return vec3(0.0);
    }

    float pixelsPerBlock = 1.0;
    LiteGlintCell cell;
    if (water) {
        float facing = max(abs(dot(normalize(surface.position - lite_view_origin()), axis)), 0.08);
        pixelsPerBlock = lite_lp_pixels_per_block(surface.position) * facing;
        float texelsPerBlock = lite_water_grid(axis);
        cell = lite_lp_water_cell(surface.position, axis, texelsPerBlock, texelsPerBlock / pixelsPerBlock);
    } else {
        cell = lite_lp_block_cell(surface, axis);
    }
    vec3 random = lite_place_random(cell.place, cell.part, 0) - 0.5;
    vec3 chance = lite_place_random(cell.place, cell.part, 1);
    float time = LiteTime.y;
    int motion = water ? (switches >> LITE_GLINT_MOTION_SHIFT) & 3 : 0;

    // Water's tilts stay within what its small waves give, so its sparkles gather around the sun's
    // reflection instead of dotting the whole lake.
    vec3 tilt = random * (mix(water ? 0.5 : 1.1, 0.04, smoothness) * (1.0 - 1.6 * spread));
    float sparkle = step(chance.x, lite_lp_glint_share(group));
    if (motion > 0) {
        // The slow wave drift: every cell's tilt turns a little over a few seconds (periods that
        // divide the 3600 s the clock wraps at, so nothing jumps).
        float drift = motion == 1 ? 0.10 : 0.22;
        float turn = 6.28318530718 * (time / (motion == 1 ? 4.0 : 2.0) + chance.y);
        tilt += vec3(cos(turn), 0.0, sin(turn)) * drift * (0.5 + chance.z);
        // And each sparkle comes and goes, fading over about a third of a second.
        float period = motion == 1 ? 3.0 : 1.5;
        float pulse = sin(6.28318530718 * (time / period + chance.z));
        sparkle *= smoothstep(0.0, 1.0, pulse * max(period * 0.48, 1.2));
    }
    vec3 microNormal = normalize(surface.normal + tilt);
    float shininess = mix(700.0, 28.0, smoothness) * (1.0 + 2.0 * crisp) / (1.0 + 4.0 * spread);
    float energy = mix(3.2, 0.35, smoothness) / (1.0 + 2.0 * spread);
    vec3 viewDirection = normalize(cell.centre - lite_view_origin());

    float highlight;
    if (underwater && water) {
        // Seen from below, the sun shows through the surface where the refracted sunlight comes
        // straight toward the eye.
        vec3 up = -microNormal;
        vec3 sunlight = refract(-LiteSunDirection.xyz, up, 1.0 / 1.33);
        highlight = pow(max(dot(-viewDirection, -sunlight), 0.0), shininess * 0.5);
    } else {
        vec3 halfway = normalize(LiteSunDirection.xyz - viewDirection);
        highlight = pow(max(dot(microNormal, halfway), 0.0), shininess);
        if (water) {
            // Far water: once a sixteenth of a block is smaller than a pixel the dots give way to a
            // soft sheen around the sun's reflection, at the same distance whatever the pack.
            float far = smoothstep(0.35, 1.2, 16.0 / pixelsPerBlock);
            float sheen = pow(max(dot(axis, halfway), 0.0), 90.0) * 0.12;
            return LiteSunColor.rgb * (mix(highlight * sparkle * energy, sheen, far) * strength);
        }
    }
    if (group == LITE_GLINT_SAND_STONE) {
        energy *= 0.5;
    }
    return LiteSunColor.rgb * (highlight * sparkle * energy * strength);
}

#endif
