#ifndef LIGHTWORK_HOOK_VEGETATION_GLSL
#define LIGHTWORK_HOOK_VEGETATION_GLSL

// Owned by the vegetation stream: grass, plants and leaves swaying in a world-space wind.
//
// Called from the terrain vertex shaders (vanilla and Sodium) in world passes. The offset is a
// function of the vertex's own unmoved world position and the time, so a vertex shared by two
// leaf blocks moves the same way in both, and the wind runs on unbroken across chunk borders.
// docs/ARCHITECTURE.md (Vegetation) explains the inputs; WindField in the unit tests
// (src/test/.../render/feature/vegetation) is the same wind in Java, where its continuity is checked. Keep the two
// in step.

#include <lightwork:frame.glsl>
#include <lightwork:material.glsl>
#include <lightwork:wind.glsl>

// Which corner of its sprite a vertex is at: -1 (left or top edge) or +1 (right or bottom edge) on
// each axis. Sodium stores it with the vertex (_vert_tex_diffuse_coord_bias). Vanilla's terrain
// shader reads every corner of a quad from its texel buffer (26.4), so terrain.vsh hands over the
// vertex's own atlas coordinate and the diagonally opposite corner's: on each axis the larger is
// the right or bottom edge. Faces that map their texture mirrored (half of a crop's) come out right
// with no mark of their own.
vec2 lightwork_vegetation_corner(vec2 atlasUv, vec2 oppositeUv) {
    return vec2(atlasUv.x > oppositeUv.x ? 1.0 : -1.0, atlasUv.y > oppositeUv.y ? 1.0 : -1.0);
}

// The material of the sprite a vertex belongs to. The vertex's own atlas coordinate lies on its
// sprite's edge, so the material is read half a material texel in from the corner, where it is
// sure to be this sprite's.
int lightwork_vegetation_material(vec2 atlasUv, vec2 corner) {
    vec2 halfTexel = 0.5 / vec2(textureSize(LightworkMaterials, 0));
    return lightwork_material(atlasUv - corner * halfTexel);
}

// How far up its plant a vertex is, in blocks: 0 at the ground, about 1 at the top of a one-block
// plant, about 2 at the top of a two-block one. topOfSprite says which end of the texture the vertex
// is at, which settles the block it belongs to when it sits exactly on a block boundary. Random
// model offsets (up to 0.2 below the block) and crops sunk 1/16 into farmland stay inside the
// 0.25 margins.
float lightwork_plant_height(float blockLocalY, bool topOfSprite, bool upperHalf) {
    float plantBase = topOfSprite ? ceil(blockLocalY - 0.25) - 1.0 : floor(blockLocalY + 0.25);
    float height = blockLocalY - plantBase;
    if (upperHalf) {
        // The lower half's top moves by its full height; the upper half carries on from there.
        return 1.0 + height;
    }
    if (!topOfSprite && height < 0.3) {
        // A plant's foot (or a potted plant's, a quarter block up) stays where it is. Bottom edges
        // higher than that belong to parts that sit up on the stem, and move with it.
        return 0.0;
    }
    return max(height, 0.0);
}

// position: camera-relative, unmoved. atlasUv: the vertex's block-atlas coordinate. corner: see
// lightwork_vegetation_corner. Returns the camera-relative offset to add.
vec3 lightwork_vegetation_offset(vec3 position, vec2 atlasUv, vec2 corner) {
    int switches = int(LightworkFeatureValuesD.z);
    if (switches == 0) {
        return vec3(0.0);
    }
    float fade = 1.0 - smoothstep(LIGHTWORK_SWAY_FADE_START, LIGHTWORK_SWAY_FADE_END, length(position));
    if (fade <= 0.0) {
        return vec3(0.0);
    }

    int material = lightwork_vegetation_material(atlasUv, corner);

    bool leaves = material == LIGHTWORK_MATERIAL_LEAVES;
    bool grass = material == LIGHTWORK_MATERIAL_GRASS || material == LIGHTWORK_MATERIAL_GRASS_UPPER;
    bool plant = material == LIGHTWORK_MATERIAL_PLANT || material == LIGHTWORK_MATERIAL_PLANT_UPPER;
    int needed = leaves ? LIGHTWORK_SWAY_LEAVES : grass ? LIGHTWORK_SWAY_GRASS : plant ? LIGHTWORK_SWAY_PLANTS : 0;
    if ((switches & needed) == 0) {
        return vec3(0.0);
    }

    vec3 blockLocal = lightwork_block_local(position);
    vec3 world = vec3(LightworkCameraBlock.xyz & ivec3(255)) + blockLocal;
    float seconds = LightworkTime.y;
    // A little stronger in rain, more again in thunder.
    float weather = 1.0 + 0.35 * LightworkWeather.x + 0.35 * LightworkWeather.y;
    float strength = fade * weather * LightworkFeatureValuesD.w;

    if (leaves) {
        return lightwork_wind_leaves(world, seconds) * (LIGHTWORK_SWAY_LEAF_AMPLITUDE * strength);
    }
    bool upperHalf = material == LIGHTWORK_MATERIAL_GRASS_UPPER || material == LIGHTWORK_MATERIAL_PLANT_UPPER;
    float height = lightwork_plant_height(blockLocal.y, corner.y < 0.0, upperHalf);
    return lightwork_wind_plant(world, seconds) * (height * LIGHTWORK_SWAY_PLANT_AMPLITUDE * strength);
}

// Hanging lanterns, chains and hanging signs swinging in the same wind (lanterns099).
#include <lightwork:vegetation/hanging.glsl>

// Leaves under trees: called by the terrain fragment shaders (vanilla's and Sodium's) on the block
// texture's colour, after the cut-out test and before lighting, outside Improved Transparency's
// alpha-only stages. Only the terrain shaders (they name their atlas sampler in LIGHTWORK_HOST_BLOCK_ATLAS)
// have the real version; it reads the water stream's LightworkFluidData, so it adds no texture unit.
#if defined(LIGHTWORK_SHADOW_GLSL) && defined(LIGHTWORK_MATERIAL_GLSL) && defined(LIGHTWORK_HOST_BLOCK_ATLAS)
#include <lightwork:vegetation/ground_leaves.glsl>
#else
void lightwork_ground_leaves(inout vec4 color, vec4 vertexColor, vec3 position, vec3 normal, vec2 lightCoord) {
}
#endif

#endif
