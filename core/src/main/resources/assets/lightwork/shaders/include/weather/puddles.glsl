#ifndef LIGHTWORK_WEATHER_PUDDLES_GLSL
#define LIGHTWORK_WEATHER_PUDDLES_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:pixel_lock.glsl>
#include <lightwork:material.glsl>
#include <lightwork:surface.glsl>
#include <lightwork:water/uniforms.glsl>
#include <lightwork:water/common.glsl>
#include <lightwork:water/reflection.glsl>

// Puddles in the rain (Weather details, rain099). Thin sheets of water on the tops of the blocks
// rain falls on, in low patches of a fixed world-space noise, so they stay put, have organic
// outlines, grow out from their lowest spots as it rains and dry back into them afterwards. Their
// look is the ocean swash's thin water (water/waves.glsl, lightwork_ocean_swash): the ground darkened
// and seen through a little of the water's own colour under the chosen Water colours, catching
// the sky, in the texels of the block's own texture (pixel_lock.glsl).
//
// Values from com.thenathe.lightwork.render.feature.weather.Puddles (the LightworkFrame block):
//   LightworkPuddles  x how far they have grown (0: none, one uniform test), y rain falling on them,
//                z the biome's water tint near the camera, packed 0xRRGGBB, w 1 while the settings screen
//                previews rain, which falls on any land
// and from the water stream's column map, the rain tops (RainTopGrid): a face holds a puddle only
// if rain, not snow or nothing, is what falls there (asked of the game for every column), and if it
// is the top of the highest block rain stops on in its column, so none forms under a roof,
// an overhang or a tree's leaves, and none under water, but it runs on under a fence; and only on level ground, drawing back from
// any of the eight columns around it that is lower (lightwork_puddle_to_drop).

// The noise the puddles lie in: low where it is small. Its cells are 4, 2 and 1 blocks, and each
// octave's lattice wraps with the 2048-block anchor (see lightwork_water_anchored).
float lightwork_puddle_octave(vec2 p, int period) {
    ivec2 cell = ivec2(floor(p));
    vec2 f = fract(p);
    vec2 s = f * f * (3.0 - 2.0 * f);
    int wrap = period - 1;
    float a = lightwork_water_hash(cell & wrap);
    float b = lightwork_water_hash((cell + ivec2(1, 0)) & wrap);
    float c = lightwork_water_hash((cell + ivec2(0, 1)) & wrap);
    float d = lightwork_water_hash((cell + ivec2(1, 1)) & wrap);
    return mix(mix(a, b, s.x), mix(c, d, s.x), s.y);
}

float lightwork_puddle_ground(vec2 anchored) {
    return 0.6 * lightwork_puddle_octave(anchored * 0.25, 512) + 0.28 * lightwork_puddle_octave(anchored * 0.5, 1024)
        + 0.12 * lightwork_puddle_octave(anchored + vec2(37.0, 71.0), 1024);
}

// The ground below which water lies, from how far the puddles have grown: about 4 % of open
// ground holds water at 0.4 (a minute of rain), 18 % at 1 and 25 % at 1.3 (the noise's lowest
// shares, measured over its distribution). Growing and drying move this line, so the puddles
// spread from their lowest spots and shrink back into them, edges first.
float lightwork_puddle_level(float cover) {
    return 0.12 + 0.235 * pow(cover, 0.7);
}

// Blocks whose tops can hold a puddle: plain ground and building blocks (grass, dirt, paths, stone,
// gravel, bricks, planks and the like) and metal. Not sand, snow, farmland, leaves, plants, glass,
// ice, fluids or anything that glows.
bool lightwork_puddle_material(int material) {
    return material == LIGHTWORK_MATERIAL_DEFAULT || material == LIGHTWORK_MATERIAL_METAL;
}

// How much the ground counts as rising at a drop's very edge, against the noise's 0 to 1: the deepest
// puddles reach about half a block into the block beside a drop, most only its far rim.
const float LIGHTWORK_PUDDLE_DRAIN = 0.6;

// Whether rain is what falls on a column, from its texel's G: not snow, and not a desert's nothing.
// A rain previewed from the settings screen falls everywhere.
bool lightwork_puddle_rains(int texelG) {
    return texelG >= 128 || LightworkPuddles.w > 0.5;
}

// The rain's top in a column's texel: 12 bits, 0 where the map doesn't know it (RainTopGrid).
bool lightwork_puddle_top_unknown(ivec4 texel) {
    return texel.r + (texel.g & 15) * 256 == 0;
}

// The world height of the block that rain wets in a column: the highest, or the ground under the fences,
// panes, chains and signs that stand there, which rain falls past.
int lightwork_puddle_ground_block(ivec4 texel) {
    // The map holds the height of the highest block itself (the heightmap's first free height, less one).
    return texel.r + (texel.g & 15) * 256 - 1 + LightworkWaterFlags.w - ((texel.g >> 4) & 7);
}

// Rain reaches this face: it is the top of the block that rain wets in its column, and
// at least half a block above that block's floor (slabs, paths, full blocks; not carpets or snow
// layers). worldY is the face's height in the world.
bool lightwork_puddle_open_to_rain(ivec2 column, float worldY) {
    if (!lightwork_fluid_map_contains(column)) {
        return false;
    }
    ivec4 texel = ivec4(texelFetch(LightworkFluidData, (column & 255) + ivec2(0, 256), 0) * 255.0 + 0.5);
    if (lightwork_puddle_top_unknown(texel) || !lightwork_puddle_rains(texel.g)) {
        return false;
    }
    int block = int(floor(worldY - 0.02));
    return block == lightwork_puddle_ground_block(texel) && worldY - float(block) > 0.49;
}

// The height of the block rain wets in a column, or a very high value where the map
// doesn't say (outside it, or nothing there to stop the rain). A column it doesn't rain on counts as
// the lowest, so a puddle ends in its own curved outline at the edge of rainy land too.
int lightwork_puddle_rain_top(ivec2 column) {
    if (!lightwork_fluid_map_contains(column)) {
        return 1000000;
    }
    ivec4 texel = ivec4(texelFetch(LightworkFluidData, (column & 255) + ivec2(0, 256), 0) * 255.0 + 0.5);
    if (lightwork_puddle_top_unknown(texel)) {
        return 1000000;
    }
    return lightwork_puddle_rains(texel.g) ? lightwork_puddle_ground_block(texel) : -1000000;
}

// Water only pools on level ground: a block with lower ground beside it, on any of its eight sides,
// drains over that edge, so the edge of a step, a hillside's terraces, a pillar's top or a roof's
// eaves hold next to none. Higher ground beside it is fine (the foot of a wall, the bottom of a hollow).
// This is how far a spot in its block (within, 0 to 1 across it) is from the nearest lower column, in
// blocks: 0 at the drop, 1 a block back from it and wherever nothing around is lower. The ground is
// taken to rise toward the drop by it, so a puddle's own outline curves away from an edge instead of
// stopping square at the block before it.
float lightwork_puddle_to_drop(ivec2 column, float worldY, vec2 within) {
    int own = int(floor(worldY - 0.02));
    float nearest = 1.0;
    for (int dz = -1; dz <= 1; dz++) {
        for (int dx = -1; dx <= 1; dx++) {
            if ((dx != 0 || dz != 0) && lightwork_puddle_rain_top(column + ivec2(dx, dz)) < own) {
                vec2 away = vec2(dx < 0 ? within.x : (dx > 0 ? 1.0 - within.x : 0.0),
                    dz < 0 ? within.y : (dz > 0 ? 1.0 - within.y : 0.0));
                nearest = min(nearest, length(away));
            }
        }
    }
    return nearest;
}

// The water's colour for the sheet, as the water itself is drawn under each Water colours palette
// (lightwork_water_body, for the water texture's average texel), from the biome's water tint near the
// camera. The same rules as the swash's sheet (lightwork_swash_water); hue is the water's hue, for the
// ground seen through it.
vec3 lightwork_puddle_water(vec3 light, out vec3 hue) {
    int packed = int(LightworkPuddles.z + 0.5);
    vec3 tint = vec3(float((packed >> 16) & 255), float((packed >> 8) & 255), float(packed & 255)) / 255.0;
    hue = tint;
    if (lightwork_water(LIGHTWORK_WATER_REALISTIC) || lightwork_water(LIGHTWORK_WATER_ENHANCED)) {
        hue = lightwork_water(LIGHTWORK_WATER_BIOME_DEPTH) ? mix(tint, LIGHTWORK_REALISTIC_WATER, 0.3) : LIGHTWORK_REALISTIC_WATER;
        return hue * light * 0.6;
    }
    return LightworkWaterSpriteMeans[0].rgb * tint * light;
}

// A 4 x 4 ordered dither on the texel grid (as the waves'), so the sheet's soft edge turns into whole texels.
float lightwork_puddle_dither(ivec2 texel) {
    const int BAYER[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    return (float(BAYER[(texel.x & 3) + (texel.y & 3) * 4]) + 0.5) / 16.0;
}

// 1 where a detail of 1/perBlock of a block covers a pixel or more, 0 where three or more share one, from
// the screen derivatives of the face's position: such details give way to their average there.
float lightwork_puddle_fine(vec3 dpdx, vec3 dpdy, float perBlock) {
    float blocksPerPixel = max(length(dpdx), length(dpdy));
    return 1.0 - smoothstep(0.6, 1.6, blocksPerPixel * perBlock);
}

// Puddles fade out over the column map's last dozen columns instead of stopping in a straight line.
float lightwork_puddle_map_fade(ivec2 column) {
    ivec2 inMap = column - LightworkWaterFlags.yz;
    int toEdge = min(min(inMap.x, inMap.y), min(255 - inMap.x, 255 - inMap.y));
    return smoothstep(0.0, 12.0, float(toEdge));
}

// Rings where raindrops land on the water: each half-block cell has a drop now and then, at a
// hashed spot and moment near its middle, whose ring spreads three sixteenths of a block, staying inside
// the cell, and fades. centre is the texel's middle (lightwork_water_anchored). 1 on a ring texel.
float lightwork_puddle_ring(vec2 centre, float rain, float time) {
    const float CYCLE = 0.8;
    ivec2 cell = ivec2(floor(centre * 2.0));
    float offset = lightwork_water_hash(cell + ivec2(311, 97)) * CYCLE;
    float cycles = (time + offset) / CYCLE;
    int drop = int(floor(cycles));
    ivec2 dropCell = cell + ivec2(drop * 37, drop * 113);
    if (lightwork_water_hash(dropCell) > rain * 0.45) {
        return 0.0;
    }
    float age = fract(cycles);
    vec2 landing = vec2(cell << 3) + 3.5 + lightwork_water_hash2(dropCell + ivec2(53, 19));
    float radius = 0.4 + age * 2.7;
    float distance = length(centre * 16.0 - landing);
    return step(abs(distance - radius), 0.5) * (1.0 - age);
}

// A puddle at a point of the ground.
struct LightworkPuddle {
    float wet;    // how much darker the ground is, 0 where there is no puddle
    float sheet;  // how thick the water stands on it, 0 to 1, in steps
    float rings;  // how much of the drops' rings can be seen from here (lightwork_puddle_fine)
    vec2 centre;  // the middle of the texel (lightwork_water_anchored)
};

// Finds the puddle a terrain fragment is in, if any. Worked out at the centre of the fragment's texel,
// which lightwork_find_texel has found by now.
LightworkPuddle lightwork_find_puddle(vec3 position, vec3 normal, int material, vec2 lightCoord, vec3 dpdx, vec3 dpdy) {
    LightworkPuddle puddle = LightworkPuddle(0.0, 0.0, 0.0, vec2(0.0));
    if (LightworkPuddles.x <= 0.0 || normal.y < 0.9 || !lightwork_puddle_material(material) || lightCoord.y < 13.5 * 16.0
        || lightwork_feature(LIGHTWORK_FEATURE_CAMERA_UNDERWATER)) {
        return puddle;
    }
    vec3 local = lightwork_block_local(position);
    float worldY = float(LightworkCameraBlock.y) + local.y;
    ivec2 column = lightwork_water_world_column(position - vec3(0.0, 0.02, 0.0));
    if (!lightwork_puddle_open_to_rain(column, worldY)) {
        return puddle;
    }

    vec2 centre = lightwork_water_anchored(position + lightwork_to_texel_centre());
    puddle.centre = centre;
    float depth = lightwork_puddle_level(LightworkPuddles.x) - lightwork_puddle_ground(centre);
    if (depth < -0.03) {
        return puddle;
    }
    depth -= LIGHTWORK_PUDDLE_DRAIN * (1.0 - lightwork_puddle_to_drop(column, worldY, fract(centre)));
    if (depth < -0.03) {
        return puddle;
    }
    puddle.rings = lightwork_puddle_fine(dpdx, dpdy, 16.0);
    float texelsPerBlock = lightwork_block_grid();
    float fine = lightwork_puddle_fine(dpdx, dpdy, texelsPerBlock);
    float dither = mix(0.5, lightwork_puddle_dither(ivec2(floor(centre * texelsPerBlock))), fine);
    float fade = lightwork_puddle_map_fade(column);

    // Damp ground around the water's edge, darker under it; the sheet thickens from its edge in.
    puddle.wet = (depth >= 0.0 ? 1.0 : 0.5 * step(dither, 1.0 + depth / 0.03)) * fade;
    float sheet = clamp(depth / 0.05, 0.0, 1.0);
    puddle.sheet = mix(sheet, floor(sheet * 3.0 + dither) / 3.0, fine) * step(0.0, depth) * fade;
    return puddle;
}

// The ground through the puddle, before anything is mirrored in it. sky is what the water shows of the
// sky's colour from any angle, light how bright the light on the ground is.
vec3 lightwork_puddle_colour(vec3 color, LightworkPuddle puddle, float light, vec3 sky) {
    vec3 ground = color * (1.0 - 0.25 * puddle.wet);
    if (puddle.sheet <= 0.0) {
        return ground;
    }
    // The swash's sheet: the ground seen through a little of the water, which a sheet a few pixels
    // deep shows brighter than a body of water seen from above.
    vec3 hue;
    vec3 water = lightwork_puddle_water(vec3(light), hue) * 1.8;
    vec3 filtered = mix(vec3(1.0), hue / max(max(hue.r, hue.g), max(hue.b, 0.05)), 0.45) * 0.95;
    vec3 thinWater = mix(ground * filtered, water + sky, 0.4);
    return mix(ground, thinWater, 0.6 * puddle.sheet);
}

// How bright the light on a surface is, from its shaded colour over the texture.
float lightwork_puddle_light(vec3 color, vec3 albedo) {
    return max(color.r, max(color.g, color.b)) / max(max(albedo.r, max(albedo.g, albedo.b)), 0.04);
}

// How strongly a puddle mirrors the sky, and which way what it mirrors is: a light mirror, strongest at
// a low angle.
float lightwork_puddle_mirror(vec3 position, float sheet, out vec3 direction) {
    vec3 view = normalize(position - lightwork_view_origin());
    float fresnel = 0.03 + 0.97 * pow(1.0 - clamp(-view.y, 0.0, 1.0), 5.0);
    direction = normalize(vec3(view.x, max(-view.y, 0.02), view.z));
#ifdef LIGHTWORK_REFLECTIONS
    return fresnel * 0.85 * sheet;
#endif
    return fresnel * 0.55 * sheet;
}

// Lays a puddle over a shaded terrain fragment, if it holds one. color is lit, before fog.
void lightwork_puddle_surface(inout vec4 color, LightworkSurface surface, vec3 dpdx, vec3 dpdy) {
    LightworkPuddle puddle = lightwork_find_puddle(surface.position, surface.normal, surface.material, surface.lightCoord, dpdx, dpdy);
    if (puddle.wet <= 0.0) {
        return;
    }
    float light = lightwork_puddle_light(color.rgb, textureLod(LightworkWaterAtlas, surface.uv, 0.0).rgb);
    vec3 seen = lightwork_puddle_colour(color.rgb, puddle, light, LightworkWaterSkyColor.rgb * 0.2 * light);
    float sheet = puddle.sheet;
    lightwork_puddled = sheet;
    if (sheet <= 0.0) {
        color.rgb = seen;
        return;
    }

    // The sky and the sun, shaded where the ground is.
    vec3 direction;
#ifdef LIGHTWORK_REFLECTIONS
    float reflectance = lightwork_puddle_mirror(surface.position, sheet, direction);
    lightwork_asked_mirror = LightworkMirror(direction, reflectance, vec4(0.0));
#else
    float reflectance = lightwork_puddle_mirror(surface.position + lightwork_to_texel_centre(), sheet, direction);
    vec3 sky = lightwork_water_shaded_sky(direction, lightwork_mirror_shade(surface.shadow, surface.facing))
        * lightwork_water_sky_visibility(surface.lightCoord);
    seen = mix(seen, sky, reflectance);
#endif

    if (LightworkPuddles.y > 0.0 && puddle.rings > 0.0) {
        float ring = lightwork_puddle_ring(puddle.centre, LightworkPuddles.y, LightworkTime.y) * puddle.rings * step(0.34, sheet);
        // A ring catches the sky on its little crest: lighter than the water around it in any light.
        vec3 crest = LightworkWaterSkyColor.rgb * light * 0.4 + 0.04 * light;
#ifdef LIGHTWORK_REFLECTIONS
        lightwork_asked_mirror.crest = vec4(crest, ring * 0.85);
#else
        seen = mix(seen, seen * 1.5 + crest, ring * 0.85);
#endif
    }
    color.rgb = seen;
}

#endif
