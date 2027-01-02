#ifndef LIGHTWORK_MATERIAL_GLSL
#define LIGHTWORK_MATERIAL_GLSL

#include <lightwork:frame.glsl>

// The material texture is laid out like the block atlas: each sprite's area holds that sprite's
// material id, so terrain shaders read the material from the texture coordinate they already have.
// It is stored at a lower resolution than the atlas (LightworkFlags.w is the log2 of the reduction),
// which is safe because the stitcher aligns every sprite to that grid.
uniform sampler2D LightworkMaterials;

const int LIGHTWORK_MATERIAL_DEFAULT = 0;
const int LIGHTWORK_MATERIAL_WATER = 1;
const int LIGHTWORK_MATERIAL_LAVA = 2;
const int LIGHTWORK_MATERIAL_ICE = 3;
const int LIGHTWORK_MATERIAL_GLASS = 4;
const int LIGHTWORK_MATERIAL_LEAVES = 5;
const int LIGHTWORK_MATERIAL_PLANT = 6;
const int LIGHTWORK_MATERIAL_GLOWING = 7;
const int LIGHTWORK_MATERIAL_METAL = 8;
const int LIGHTWORK_MATERIAL_SNOW = 9;
const int LIGHTWORK_MATERIAL_SAND = 10;
const int LIGHTWORK_MATERIAL_FIRE = 11;
// Vegetation (see hooks/vegetation.glsl). Plants that sway are split by switch and by whether the
// sprite is the upper half of a two-block plant; plants whose model can't sway (flat, hanging or
// bush-shaped) are PLANT_STILL.
const int LIGHTWORK_MATERIAL_GRASS = 12;
const int LIGHTWORK_MATERIAL_GRASS_UPPER = 13;
const int LIGHTWORK_MATERIAL_PLANT_UPPER = 14;
const int LIGHTWORK_MATERIAL_PLANT_STILL = 15;
// Farmland: plain ground everywhere but for puddles, which leave its own wet look alone.
const int LIGHTWORK_MATERIAL_FARMLAND = 16;
// Ores, by the rock their texture is drawn on (render.material.OreRocks; LightworkOreRocks in frame.glsl
// describes each rock), and gem-like blocks (Glint on ores and crystals, light_post/ore_glint.glsl).
const int LIGHTWORK_MATERIAL_ORE_STONE = 17;
const int LIGHTWORK_MATERIAL_ORE_DEEPSLATE = 18;
const int LIGHTWORK_MATERIAL_ORE_NETHERRACK = 19;
const int LIGHTWORK_MATERIAL_CRYSTAL = 20;
// Smooth stone and the like. lightwork_material calls it LIGHTWORK_MATERIAL_DEFAULT, only what mirrors asks for it.
const int LIGHTWORK_MATERIAL_POLISHED = 21;

int lightwork_stored_material(vec2 atlasUv) {
    if (!lightwork_feature(LIGHTWORK_FEATURE_MATERIALS)) {
        return LIGHTWORK_MATERIAL_DEFAULT;
    }
    ivec2 size = textureSize(LightworkMaterials, 0);
    ivec2 cell = clamp(ivec2(atlasUv * vec2(size)), ivec2(0), size - 1);
    return int(texelFetch(LightworkMaterials, cell, 0).r * 255.0 + 0.5);
}

int lightwork_material(vec2 atlasUv) {
    int material = lightwork_stored_material(atlasUv);
    return material == LIGHTWORK_MATERIAL_POLISHED ? LIGHTWORK_MATERIAL_DEFAULT : material;
}

bool lightwork_material_is_foliage(int material) {
    return material == LIGHTWORK_MATERIAL_LEAVES || material == LIGHTWORK_MATERIAL_PLANT
        || (material >= LIGHTWORK_MATERIAL_GRASS && material <= LIGHTWORK_MATERIAL_PLANT_STILL);
}

bool lightwork_material_is_ore(int material) {
    return material >= LIGHTWORK_MATERIAL_ORE_STONE && material <= LIGHTWORK_MATERIAL_ORE_NETHERRACK;
}

bool lightwork_material_is_emissive(int material) {
    return material == LIGHTWORK_MATERIAL_GLOWING || material == LIGHTWORK_MATERIAL_LAVA || material == LIGHTWORK_MATERIAL_FIRE;
}

#endif
