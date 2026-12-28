#ifndef LITELIGHTS_DEPTH_SURFACE_GLSL
#define LITELIGHTS_DEPTH_SURFACE_GLSL

#include <litelights:frame.glsl>
#include <litelights:grid_rays.glsl>
#include <litelights:post_common.glsl>
#include <litelights:wind.glsl>

// For a pass over the screen that sends the shadow rays of the surfaces in the level's depth (post/shadow_mask.fsh,
// and Vibrancy's for its lamps): which way a surface faces and where on it a ray starts, as the surface's own shader
// would have it.

// Camera-relative position of what the level's depth has at a pixel. The level is drawn a part of a pixel aside with
// TAA or FSR 3 (LiteJitter). Left out, a place would lie that far along the screen from its surface and so in front
// of it or behind it wherever the surface is seen at a slant, by more than a ray is lifted off it: in one frame the
// ray starts inside its own block and in the next it doesn't.
vec3 lite_drawn_position(vec2 uv, float depth) {
    return lite_position_from_depth(uv - LiteJitter.xy, depth);
}

// From a place to the one a pixel further along the screen, on the side where the depth changes less: across the edge
// of a leaf or of anything else, the next pixel is of another surface, and the two together would say nothing of how
// this one faces.
vec3 lite_along_surface(sampler2D depth, vec2 uv, vec3 position, vec2 pixel) {
    vec3 after = lite_drawn_position(uv + pixel, texture(depth, uv + pixel).r) - position;
    vec3 before = position - lite_drawn_position(uv - pixel, texture(depth, uv - pixel).r);
    return dot(after, after) < dot(before, before) ? after : before;
}

// Which way the surface at a pixel faces, towards the camera.
vec3 lite_surface_normal(sampler2D depth, vec2 uv, vec3 position) {
    vec3 normal = normalize(cross(lite_along_surface(depth, uv, position, vec2(LiteScreen.z, 0.0)),
        lite_along_surface(depth, uv, position, vec2(0.0, LiteScreen.w))));
    return dot(normal, position) > 0.0 ? -normal : normal;
}

// The middle of the texel a place is in, across the surface it is on.
vec3 lite_texel_centre(vec3 blockLocal, vec3 normal, float texels) {
    vec3 across = vec3(lessThan(abs(normal), vec3(0.9)));
    vec3 centre = (floor(blockLocal * texels) + 0.5) / texels;
    return mix(blockLocal, centre, across);
}

// What the grid has for the block at a place: one of GRID_BLOCK_*, or GRID_FIRST_CLEAR for none. The place can be
// anywhere: clouds and mobs are above the world, and the depth of far land lies well past the grid.
uint lite_block_at(vec3 blockLocal) {
#ifdef LITE_GRID_RAYS
    ivec3 cell = ivec3(floor(blockLocal));
    if (!lite_grid_has(cell)) {
        return GRID_FIRST_CLEAR;
    }
    ivec3 world = cell + LiteCameraBlock.xyz;
    uvec2 entry = lite_grid_section(lite_grid_section_at(world >> 4));
    uint filled = entry.x & 3u;
    if (filled == GRID_EMPTY || filled == GRID_SOLID) {
        return filled == GRID_SOLID ? GRID_BLOCK_SOLID : GRID_FIRST_CLEAR;
    }
    return min(lite_grid_block(lite_grid_record(entry), world & 15), GRID_FIRST_CLEAR);
#else
    return 0u;
#endif
}

// How far up the wind takes hold of the plant in the block at a place, in blocks: its height there above its foot, with
// the block below for the upper half of a tall one. 0 where there is no plant or it stands still. The same as
// lite_plant_height gives the vertices (hooks/vegetation.glsl), between which a face goes straight.
float lite_swaying_height(vec3 blockLocal) {
#ifdef LITE_GRID_RAYS
    ivec3 cell = ivec3(floor(blockLocal));
    if (!lite_grid_has(cell) || lite_block_at(blockLocal) != GRID_BLOCK_PLANT) {
        return 0.0;
    }
    ivec3 world = cell + LiteCameraBlock.xyz;
    uint special = lite_grid_special(lite_grid_record(lite_grid_section(lite_grid_section_at(world >> 4))), world & 15);
    GridKinds kinds = GridKinds(lite_grid_address(GridWords(LiteTracedSun.zw), GRID_KINDS));
    uint kind = special & 0x3FFFu;
    uint flags = kinds.kind[kind].count;
    if ((int(flags >> GRID_KIND_SWAY_SHIFT) & int(LiteFeatureValuesD.z) & (LITE_SWAY_GRASS | LITE_SWAY_PLANTS)) == 0) {
        return 0.0;
    }
    float height = fract(blockLocal.y);
    if ((flags & GRID_KIND_IS_UPPER_HALF) != 0u) {
        return 1.0 + height;
    }
    // The model's lowest and highest point. The bounds of a kind are a 256th wider than it is.
    float shift = lite_grid_shift(special).y;
    float foot = float(kinds.kind[kind].low >> 10u & 1023u) / 256.0 - 1.0 + 1.0 / 256.0 + shift;
    float top = float(kinds.kind[kind].high >> 10u & 1023u) / 256.0 - 1.0 - 1.0 / 256.0 + shift;
    return max((height - foot) / max(top - foot, 1.0e-3) * top, 0.0);
#else
    return 0.0;
#endif
}

// How far the wind has moved the plant that is seen at a place, 0 where none is. A blade that leans over the edge of its
// block is seen in the one beside it, which has nothing of its own there.
vec3 lite_plant_sway(vec3 blockLocal, vec3 cameraRelative) {
    if ((int(LiteFeatureValuesD.z) & (LITE_SWAY_GRASS | LITE_SWAY_PLANTS)) == 0) {
        return vec3(0.0);
    }
    uint block = lite_block_at(blockLocal);
    if (block != GRID_BLOCK_PLANT && block < GRID_FIRST_CLEAR) {
        return vec3(0.0);
    }
    vec3 lean = lite_plant_lean(cameraRelative);
    float height = lite_swaying_height(blockLocal);
    for (int below = 0; below < 2 && height == 0.0; below++) {
        height = lite_swaying_height(blockLocal - lean * (fract(blockLocal.y) + float(below)));
    }
    // the wind where it stands is a little another one than where it is seen
    return height == 0.0 ? vec3(0.0) : lite_plant_lean(cameraRelative - lean * height) * height;
}

// The side of a whole block that a place lies on, seen from the camera, if it lies on exactly one and the block
// behind it is of the kind asked for. The depth around the edge of a leaf or of a far block is of other surfaces,
// and says nothing of how this one faces; where it stands in the world does.
bool lite_whole_block_side(vec3 blockLocal, vec3 cameraRelative, uint kind, out vec3 normal) {
    // what is left of a place after it went through the depth, which is less exact far away
    float slack = 0.002 + 0.0004 * length(cameraRelative);
    bvec3 isOn = lessThan(abs(blockLocal - round(blockLocal)), vec3(slack));
    normal = vec3(isOn) * -sign(cameraRelative);
    return int(isOn.x) + int(isOn.y) + int(isOn.z) == 1 && lite_block_at(blockLocal - normal * 0.02) == kind;
}

// The surface at a pixel of the level's depth, as its own shader has it.
struct LiteDepthSurface {
    vec3 place; // where a ray starts from, relative to the corner of the camera's block: where it stands without wind
    vec3 normal; // towards the camera; along an axis exactly where isFlat
    bool isFlat; // a side that faces along x, y or z
};

LiteDepthSurface lite_surface_at(sampler2D depth, vec2 uv, vec3 cameraRelative) {
    vec3 place = lite_block_local(cameraRelative);
    vec3 normal;
    // A leaf is seen where the wind has it, and casts and takes its shadow where it stands without wind. The wind
    // there is nearly the wind here, so taking that away gives the place.
    vec3 sway = lite_leaf_sway(cameraRelative);
    if (lite_whole_block_side(place - sway, cameraRelative, GRID_BLOCK_LEAVES, normal)) {
        return LiteDepthSurface(place - sway, normal, true);
    }
    if (lite_whole_block_side(place, cameraRelative, GRID_BLOCK_SOLID, normal)) {
        return LiteDepthSurface(place, normal, true);
    }
    normal = lite_surface_normal(depth, uv, cameraRelative);
    // so does a plant, and a blade is so thin that its ray would start now in front of it and now behind it
    place -= lite_plant_sway(place, cameraRelative);
    vec3 size = abs(normal);
    if (max(size.x, max(size.y, size.z)) < 0.9) {
        return LiteDepthSurface(place, normal, false);
    }
    normal = sign(normal) * vec3(greaterThanEqual(size, vec3(0.9)));
    if (lite_block_at(place - normal * 0.02) == GRID_BLOCK_LEAVES) {
        place -= sway;
    }
    return LiteDepthSurface(place, normal, true);
}

#endif
