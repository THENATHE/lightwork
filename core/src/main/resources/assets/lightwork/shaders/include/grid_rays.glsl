#ifndef LIGHTWORK_GRID_RAYS_GLSL
#define LIGHTWORK_GRID_RAYS_GLSL

#include <lightwork:frame.glsl>

// Grid rays: shadows from a ray that is stepped through a copy of the world's blocks in the graphics
// card's memory (render.gridrays.BlockGrid). No shadow map and no ray tracing hardware. The numbers
// in here are those of render.gridrays.GridFormat.
//
// The grid has two levels: a table with two words for each chunk section, and a record for each section
// that is neither all air nor all solid with four bits for each block. These say that the block is solid,
// that it is special, or how many blocks around it are empty, which is how far a ray jumps from there. A
// ray crosses an empty section in one step, and the open sky above a column in one. Blocks that aren't
// plain cubes name a kind, a list of flat faces with the holes of their texture, or of boxes. Mobs and
// whatever else moves are boxes in a short list of their own (render.gridrays.MoverBoxes).
//
// A ray answers whether it reaches its light or not. Soft edges are a blur over the screen afterwards
// (shadow_mask.glsl).
//
// The line below is kept by render.pipeline.ReloadDefines only on a device where shaders can follow
// an address into a buffer. Without it nothing here casts a shadow.
#define LIGHTWORK_GRID_RAYS

// How far a ray starts in front of its surface, in blocks, so that it starts in the block the surface looks into.
const float GRID_LIFT = 0.008;
// how many places there are along a block for a ray of a surface to start from
const float GRID_PLACES = 1024.0;
// how far past its box a mob can be drawn, in blocks
const float GRID_AROUND_MOVER = 0.75;
// How far past the boxes that stand for it a mob's own surface can be: an arm or a leg in mid swing, armour, the top
// of a head. Its boxes don't shade what is its own (lightwork_gridOnMover).
const float GRID_AROUND_OWN = 0.5;
// How near a light that is carried is to the boxes of whoever carries it: a torch in a hand, a lit helmet.
const float GRID_AROUND_CARRIER = 0.5;
// how far from a carried light its rays end
const float GRID_AROUND_CARRIED = 0.3;

// Set around a trace by whoever sends a hardware ray for the real shape of a mob: the trace leaves the boxes out, and
// lightwork_gridMetMover says afterwards whether one was in the way, which is where that ray is worth sending.
bool lightwork_gridSkipsMovers = false;
bool lightwork_gridMetMover = false;
// Set around a trace that only has the boxes of movers to look at, as nothing else is known to be in the way.
bool lightwork_gridSkipsBlocks = false;
// Set by whoever sends a ray from the surface of a mob or of anything else that is no block: the boxes that stand
// for a mob near the ray's start are that mob's own, and don't shade it. The boxes only follow a mob roughly, so parts
// of it are drawn outside of them or right on their sides, where a ray would start inside in one pixel and outside
// in the next.
bool lightwork_gridOnMover = false;
// Set around a trace by lightwork_grid_carried_light: where the light is, and whether the mob that carries it casts no
// shadow from it.
vec3 lightwork_gridCarried = vec3(0.0);
bool lightwork_gridHidesCarrier = false;
// Set before lightwork_grid_lamp by whoever has them for the lamp: which ways from the lamp a mob is, 64 bits for the
// directions around it, and how many blocks away the nearest one is (render.gridrays.MoverDirections). Every
// direction and no distance for a lamp nothing is known of.
uvec2 lightwork_gridLampMovers = uvec2(0xFFFFFFFFu);
float lightwork_gridLampMoversFrom = 0.0;

#ifdef LIGHTWORK_GRID_RAYS
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require

layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer GridWords {
    uint word[];
};

// The kinds and the shapes as GridFormat lays them out. A field of one of these is read from a fixed distance to where its
// shape starts, so all of them share the registers of one address, and the driver can read those side by side at once.
struct GridKind {
    uint first;
    uint count;
    uint low;
    uint high;
};
struct GridShape {
    float corner[3];
    // the opposite corner of a box, or the way a flat face looks
    float second[3];
    float toS[3];
    float toT[3];
    float texel[2];
    float texelS[2];
    float texelT[2];
    uint mask;
    uint flags;
};

layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer GridKinds {
    GridKind kind[];
};
layout(buffer_reference, std430, buffer_reference_align = 4) readonly buffer GridShapes {
    GridShape shape[];
};

// A ray gives up after this many steps and counts as reaching the light.
const int GRID_MOST_STEPS = 192;
// Nothing closer to a ray's start than this stops it, in blocks: the face it starts on.
const float GRID_NEAR = 0.002;

// a section in the table: the lowest two bits of its first word
const uint GRID_EMPTY = 0u;
const uint GRID_SOLID = 1u;
// in its second word, above an address's 16 bits: six sides, then the open sky
const uint GRID_FLAGS_SHIFT = 16u;
const uint GRID_OPEN_ABOVE = 64u;
// a block's four bits in its section's record
const uint GRID_BLOCK_SOLID = 0u;
const uint GRID_BLOCK_SPECIAL = 1u;
const uint GRID_BLOCK_LEAVES = 2u;
const uint GRID_BLOCK_PLANT = 3u;
const uint GRID_FIRST_CLEAR = 4u;
const uint GRID_SPECIAL_AT = 512u;
const uint GRID_RANKS_AT = 640u;
const uint GRID_ENTRIES_AT = 704u;
// a kind
const uint GRID_KIND_IS_CUBE = 0x10000u;
const uint GRID_KIND_HAS_HOLES = 0x20000u;
const uint GRID_KIND_SWAY_SHIFT = 18u;
const uint GRID_KIND_IS_UPPER_HALF = 0x100000u;
const uint GRID_SHAPE_IS_BOX = 1u;
// the header
const uint GRID_KINDS = 0u;
const uint GRID_SHAPES = 2u;
const uint GRID_MASKS = 4u;
const uint GRID_MOVERS = 6u;
// the boxes of movers, as MoverBoxes has them: two pictures of bits, then the groups
const int GRID_FOOTPRINT_SIZE = 128;
const uint GRID_LAMP_CELLS_AT = 512u;
const int GRID_LAMP_CELLS = 32;
const float GRID_LAMP_CELL = 16.0;
const int GRID_SUN_GROUPS_CELL = 4;
const uint GRID_SUN_GROUPS_AT = 1536u;
const int GRID_LAMP_GROUPS_CELLS = 16;
const float GRID_LAMP_GROUPS_CELL = 8.0;
const uint GRID_LAMP_GROUPS_AT = 3584u;
const uint GRID_MOVER_GROUPS_AT = 11776u;
const uint GRID_MOVER_GROUP_WORDS = 56u;
const uint GRID_MOVER_GROUP_SIZE = 8u;
const uint GRID_MOST_SHAPES = 128u;
const uint GRID_MOST_MOVER_GROUPS = 48u;
// Which lights the boxes of movers are in the way of (LightworkGridTable.w).
const uint GRID_MOVERS_SHADE_SUN = 1u;
const uint GRID_MOVERS_SHADE_LAMPS = 2u;

// The light the next trace is for, which says whether the boxes of movers count: the sun and moon unless a lamp says so.
uint lightwork_gridLight = GRID_MOVERS_SHADE_SUN;

bool lightwork_has_grid() {
    return LightworkTracedSun.zw != uvec2(0u);
}

uvec2 lightwork_grid_address(GridWords header, uint at) {
    return uvec2(header.word[at], header.word[at + 1u]);
}

GridWords lightwork_grid_at(GridWords header, uint at) {
    return GridWords(lightwork_grid_address(header, at));
}

vec3 lightwork_grid_vec3(GridWords words, uint at) {
    return vec3(uintBitsToFloat(words.word[at]), uintBitsToFloat(words.word[at + 1u]), uintBitsToFloat(words.word[at + 2u]));
}

// Whether the table has anything on a block, by its place relative to the camera's block. Nothing else keeps a read
// inside of the table: a section above or below the world would be another column's, or lie past the table's end,
// where the numbers of some other buffer would be taken for the address of a record.
bool lightwork_grid_has(ivec3 cell) {
    return all(greaterThanEqual(cell, LightworkGridLow.xyz)) && all(lessThan(cell, LightworkGridHigh.xyz));
}

// Where the table has the two words of a chunk section, for a block that lightwork_grid_has. No two sections that the grid
// reaches share a place, so a ray that remembers the place of the last section it read knows whether it is still in it.
int lightwork_grid_section_at(ivec3 section) {
    int bits = LightworkGridLow.w & 255;
    int mask = (1 << bits) - 1;
    return (((section.x & mask) | ((section.z & mask) << bits)) * (LightworkGridLow.w >> 8) + section.y - LightworkGridHigh.w) * 2;
}

// The two words the table has at a place.
uvec2 lightwork_grid_section(int place) {
    GridWords table = GridWords(LightworkGridTable.xy);
    return uvec2(table.word[place], table.word[place + 1]);
}

// An address has 48 bits in the table. Those above are copies of its highest, which is set in what some drivers hand out.
GridWords lightwork_grid_record(uvec2 section) {
    return GridWords(uvec2(section.x & ~3u, uint(int(section.y << 16) >> 16)));
}

// A block's four bits. inside is where it is in its section.
uint lightwork_grid_block(GridWords record, ivec3 inside) {
    uint block = uint(inside.x | (inside.z << 4) | (inside.y << 8));
    return record.word[block >> 3] >> ((block & 7u) * 4u) & 15u;
}

// The word of a special block: its kind and how far its model is moved.
uint lightwork_grid_special(GridWords record, ivec3 inside) {
    uint block = uint(inside.x | (inside.z << 4) | (inside.y << 8));
    uint bit = 1u << (block & 31u);
    uint specials = record.word[GRID_SPECIAL_AT + (block >> 5)];
    uint ranks = record.word[GRID_RANKS_AT + (block >> 6)];
    uint before = (((block >> 5) & 1u) == 0u ? ranks & 0xFFFFu : ranks >> 16) + uint(bitCount(specials & (bit - 1u)));
    return record.word[GRID_ENTRIES_AT + before];
}

// How far a special block's model is moved, in blocks: x, z and y in 60ths, six bits each with a sign.
vec3 lightwork_grid_shift(uint special) {
    return vec3((ivec3(int(special)) << ivec3(12, 0, 6)) >> 26) / 60.0;
}

// Whether a texture has a hole at a texel.
bool lightwork_grid_hole(GridWords masks, uint mask, vec2 texel) {
    uint size = masks.word[mask];
    ivec2 extent = ivec2(size & 0xFFFFu, size >> 16);
    ivec2 place = clamp(ivec2(floor(texel)), ivec2(0), extent - 1);
    uint bit = uint(place.x + place.y * extent.x);
    return (masks.word[mask + 1u + (bit >> 5)] >> (bit & 31u) & 1u) == 0u;
}

// Whether a ray is stopped by a block of a kind between nearest and limit. origin is relative to the block's corner.
bool lightwork_grid_hits_kind(GridWords header, uint special, vec3 origin, vec3 ray, vec3 inverse, float nearest, float limit) {
    uint kind = special & 0x3FFFu;
    origin -= lightwork_grid_shift(special);

    GridKinds kinds = GridKinds(lightwork_grid_address(header, GRID_KINDS));
    uint count = kinds.kind[kind].count;
    vec3 low = vec3((uvec3(kinds.kind[kind].low) >> uvec3(0u, 10u, 20u)) & 1023u) / 256.0 - 1.0;
    vec3 high = vec3((uvec3(kinds.kind[kind].high) >> uvec3(0u, 10u, 20u)) & 1023u) / 256.0 - 1.0;
    vec3 toLow = (low - origin) * inverse;
    vec3 toHigh = (high - origin) * inverse;
    vec3 enter = min(toLow, toHigh);
    vec3 leave = max(toLow, toHigh);
    float entered = max(enter.x, max(enter.y, enter.z));
    float left = min(leave.x, min(leave.y, leave.z));
    if (max(entered, nearest) > min(left, limit)) {
        return false;
    }
    // every shape is within these bounds, so nothing is met before or after them
    nearest = max(nearest, entered - 1.0e-4);
    limit = min(limit, left + 1.0e-4);

    // From one shape to the next. Six faces that close the sides of the block come in the order of the sides, and the ray
    // can only meet the one it comes in by and the one it leaves by.
    uint at = kinds.kind[kind].first;
    uint apart = 1u;
    if ((count & GRID_KIND_IS_CUBE) != 0u) {
        uint inBy = enter.x >= enter.y && enter.x >= enter.z ? 0u : (enter.y >= enter.z ? 1u : 2u);
        uint outBy = leave.x <= leave.y && leave.x <= leave.z ? 0u : (leave.y <= leave.z ? 1u : 2u);
        inBy = inBy * 2u + (ray[inBy] > 0.0 ? 0u : 1u);
        outBy = outBy * 2u + (ray[outBy] > 0.0 ? 1u : 0u);
        at += inBy;
        apart = outBy - inBy;
        count = 2u;
    }
    count &= 0xFFFFu;

    GridShapes shapes = GridShapes(lightwork_grid_address(header, GRID_SHAPES));
    for (uint i = 0u; i < GRID_MOST_SHAPES; i++, at += apart) {
        if (i >= count) {
            break;
        }
        // from where the ray starts, which spares keeping the corner itself
        vec3 toCorner = vec3(shapes.shape[at].corner[0], shapes.shape[at].corner[1], shapes.shape[at].corner[2]) - origin;
        vec3 second = vec3(shapes.shape[at].second[0], shapes.shape[at].second[1], shapes.shape[at].second[2]);
        if ((shapes.shape[at].flags & GRID_SHAPE_IS_BOX) != 0u) {
            vec3 one = toCorner * inverse;
            vec3 other = (second - origin) * inverse;
            vec3 into = min(one, other);
            vec3 outOf = max(one, other);
            float boxEntered = max(into.x, max(into.y, into.z));
            float boxLeft = min(outOf.x, min(outOf.y, outOf.z));
            if (max(boxEntered, nearest) <= min(boxLeft, limit)) {
                return true;
            }
            continue;
        }
        // a flat face: second is its normal
        float facing = dot(second, ray);
        if (abs(facing) < 1.0e-7) {
            continue;
        }
        float reached = dot(second, toCorner) / facing;
        if (reached <= nearest || reached >= limit) {
            continue;
        }
        vec3 across = ray * reached - toCorner;
        vec2 place;
        place.x = dot(across, vec3(shapes.shape[at].toS[0], shapes.shape[at].toS[1], shapes.shape[at].toS[2]));
        place.y = dot(across, vec3(shapes.shape[at].toT[0], shapes.shape[at].toT[1], shapes.shape[at].toT[2]));
        if (any(lessThan(place, vec2(0.0))) || any(greaterThan(place, vec2(1.0)))) {
            continue;
        }
        uint mask = shapes.shape[at].mask;
        if (mask != 0u) {
            vec2 texel = vec2(shapes.shape[at].texel[0], shapes.shape[at].texel[1]);
            texel += place.x * vec2(shapes.shape[at].texelS[0], shapes.shape[at].texelS[1]);
            texel += place.y * vec2(shapes.shape[at].texelT[0], shapes.shape[at].texelT[1]);
            if (lightwork_grid_hole(lightwork_grid_at(header, GRID_MASKS), mask, texel)) {
                continue;
            }
        }
        return true;
    }
    return false;
}

// Where a ray crosses a box: x is where it enters and y where it leaves. A ray that starts inside enters before 0,
// and one that misses leaves before it enters.
vec2 lightwork_grid_through(vec3 low, vec3 high, vec3 origin, vec3 inverse) {
    vec3 toLow = (low - origin) * inverse;
    vec3 toHigh = (high - origin) * inverse;
    vec3 enter = min(toLow, toHigh);
    vec3 leave = max(toLow, toHigh);
    return vec2(max(enter.x, max(enter.y, enter.z)), min(leave.x, min(leave.y, leave.z)));
}

// Which groups of movers a ray to the sun or moon from a place could meet, a bit for each and none for most places.
// One read of the picture of where the boxes are as that light sees them spares most rays the list of boxes, and a
// second, of the coarser picture beside it, leaves the others only the groups that are near their way.
uvec2 lightwork_grid_sun_movers(vec3 origin) {
    if (LightworkGridTable.z == 0u) {
        return uvec2(0u);
    }
    ivec2 place = ivec2(floor(vec2(dot(origin, LightworkGridFootprint[0].xyz) + LightworkGridFootprint[0].w, dot(origin, LightworkGridFootprint[1].xyz) + LightworkGridFootprint[1].w)));
    if (any(lessThan(place, ivec2(0))) || any(greaterThanEqual(place, ivec2(GRID_FOOTPRINT_SIZE)))) {
        return uvec2(0u);
    }
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    if ((movers.word[place.y * (GRID_FOOTPRINT_SIZE / 32) + (place.x >> 5)] >> uint(place.x & 31) & 1u) == 0u) {
        return uvec2(0u);
    }
    ivec2 square = place / GRID_SUN_GROUPS_CELL;
    uint at = GRID_SUN_GROUPS_AT + uint(square.y * (GRID_FOOTPRINT_SIZE / GRID_SUN_GROUPS_CELL) + square.x) * 2u;
    return uvec2(movers.word[at], movers.word[at + 1u]);
}

bool lightwork_grid_sun_meets_movers(vec3 origin) {
    return any(notEqual(lightwork_grid_sun_movers(origin), uvec2(0u)));
}

// Whether a mob may be between a place and its lamp, by lightwork_gridLampMovers and lightwork_gridLampMoversFrom. Where none
// is, the ray from the place to the lamp can't pass one. No read from memory: the way around the lamp as seen from
// above is one of 32 parts, for what is level with the lamp or below it and again for what is higher.
bool lightwork_grid_lamp_faces_movers(vec3 fromLamp) {
    float away = length(fromLamp);
    if (away < lightwork_gridLampMoversFrom) {
        return false;
    }
    float across = fromLamp.x / max(abs(fromLamp.x) + abs(fromLamp.z), 1.0e-6);
    float turn = fromLamp.z >= 0.0 ? 1.0 - across : 3.0 + across;
    int bit = min(int(turn * 8.0), 31) + (fromLamp.y > 0.17 * away ? 32 : 0);
    return (lightwork_gridLampMovers[bit >> 5] >> uint(bit & 31) & 1u) != 0u;
}

// Which groups of movers have a box within a lamp's reach. Without one, none of the lamp's rays can meet any.
uvec2 lightwork_grid_lamp_movers(vec3 lamp) {
    if (LightworkGridTable.z == 0u) {
        return uvec2(0u);
    }
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    ivec3 near = ivec3(floor(lamp / GRID_LAMP_GROUPS_CELL)) + GRID_LAMP_GROUPS_CELLS / 2;
    if (all(greaterThanEqual(near, ivec3(0))) && all(lessThan(near, ivec3(GRID_LAMP_GROUPS_CELLS)))) {
        uint at = GRID_LAMP_GROUPS_AT + uint(near.x + (near.z + near.y * GRID_LAMP_GROUPS_CELLS) * GRID_LAMP_GROUPS_CELLS) * 2u;
        return uvec2(movers.word[at], movers.word[at + 1u]);
    }
    // further from the camera only whether there is any is known
    ivec3 place = clamp(ivec3(floor(lamp / GRID_LAMP_CELL)) + GRID_LAMP_CELLS / 2, ivec3(0), ivec3(GRID_LAMP_CELLS - 1));
    int cell = place.x + (place.z + place.y * GRID_LAMP_CELLS) * GRID_LAMP_CELLS;
    bool hasAny = (movers.word[GRID_LAMP_CELLS_AT + uint(cell >> 5)] >> uint(cell & 31) & 1u) != 0u;
    return uvec2(hasAny ? 0xFFFFFFFFu : 0u);
}

bool lightwork_grid_lamp_meets_movers(vec3 lamp) {
    return any(notEqual(lightwork_grid_lamp_movers(lamp), uvec2(0u)));
}

// Whether the way from a point to a lamp comes near a mob, by the boxes around the groups and that far around
// them. An answer kept from an earlier frame is as good as a new one where it doesn't: a mob that was in the way then
// is still within that far of it, as long as it moves no faster than the kept answers are replaced.
bool lightwork_grid_passes_movers(vec3 point, vec3 lamp) {
    if (!lightwork_grid_lamp_faces_movers(point - lamp)) {
        return false;
    }
    uvec2 near = lightwork_grid_lamp_movers(lamp);
    if (near == uvec2(0u)) {
        return false;
    }
    uint groups = LightworkGridTable.z;
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    vec3 toLamp = lamp - point;
    float limit = length(toLamp);
    vec3 ray = toLamp / max(limit, 1.0e-6);
    vec3 inverse = 1.0 / mix(ray, vec3(1.0e-6), lessThan(abs(ray), vec3(1.0e-6)));
    for (uint group = 0u; group < GRID_MOST_MOVER_GROUPS; group++) {
        if (group >= groups) {
            break;
        }
        if ((near[group >> 5] >> (group & 31u) & 1u) == 0u) {
            continue;
        }
        uint at = GRID_MOVER_GROUPS_AT + group * GRID_MOVER_GROUP_WORDS;
        vec2 all = lightwork_grid_through(lightwork_grid_vec3(movers, at) - GRID_AROUND_MOVER, lightwork_grid_vec3(movers, at + 3u) + GRID_AROUND_MOVER, point, inverse);
        if (max(all.x, 0.0) <= min(all.y, limit)) {
            return true;
        }
    }
    return false;
}

// The same for the way from a place to the sun or moon. Most places that lightwork_grid_sun_movers has groups for are only in
// line with one, as the ground above a mob in a cave is, and nothing that moves ever comes between them and the light.
bool lightwork_grid_sun_passes_movers(vec3 origin, vec3 direction) {
    uvec2 near = lightwork_grid_sun_movers(origin);
    if (near == uvec2(0u)) {
        return false;
    }
    uint groups = LightworkGridTable.z;
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    vec3 inverse = 1.0 / mix(direction, vec3(1.0e-6), lessThan(abs(direction), vec3(1.0e-6)));
    for (uint group = 0u; group < GRID_MOST_MOVER_GROUPS; group++) {
        if (group >= groups) {
            break;
        }
        if ((near[group >> 5] >> (group & 31u) & 1u) == 0u) {
            continue;
        }
        uint at = GRID_MOVER_GROUPS_AT + group * GRID_MOVER_GROUP_WORDS;
        vec2 all = lightwork_grid_through(lightwork_grid_vec3(movers, at) - GRID_AROUND_MOVER, lightwork_grid_vec3(movers, at + 3u) + GRID_AROUND_MOVER, origin, inverse);
        if (max(all.x, 0.0) <= all.y) {
            return true;
        }
    }
    return false;
}

// Whether a place is in a box, or no further than around from its sides or its top. Not from what is under it: that
// is the ground a mob stands on, which its shadow falls on.
bool lightwork_grid_is_near(vec3 place, vec3 low, vec3 high, float around) {
    return all(greaterThan(place, low - vec3(around, 0.0, around))) && all(lessThan(place, high + around));
}

// Whether a box is of the mob the ray starts on, or of the one that carries the light the ray goes to and casts no
// shadow from it.
bool lightwork_grid_is_own_box(vec3 origin, vec3 low, vec3 high) {
    return lightwork_gridOnMover && lightwork_grid_is_near(origin, low, high, GRID_AROUND_OWN)
            || lightwork_gridHidesCarrier && lightwork_grid_is_near(lightwork_gridCarried, low, high, GRID_AROUND_CARRIER);
}

// Whether the box of a mob or of something else that moves is in the way. One that the ray starts in is the thing
// itself, and one it ends in is whoever holds the light: neither counts. near has a bit for each group to look at.
bool lightwork_grid_hits_mover(GridWords header, uvec2 near, vec3 origin, vec3 inverse, float limit, out float reached) {
    reached = 0.0;
    uint groups = LightworkGridTable.z;
    GridWords movers = lightwork_grid_at(header, GRID_MOVERS);
    // A mob is drawn past its box: the head of a cow, the legs of a spider. Whoever goes on with a ray to the mob as
    // it is drawn has to hear of the box from that far around it.
    vec3 around = vec3(lightwork_gridSkipsMovers ? GRID_AROUND_MOVER : 0.0);
    for (uint group = 0u; group < GRID_MOST_MOVER_GROUPS; group++) {
        if (group >= groups) {
            break;
        }
        if ((near[group >> 5] >> (group & 31u) & 1u) == 0u) {
            continue;
        }
        uint at = GRID_MOVER_GROUPS_AT + group * GRID_MOVER_GROUP_WORDS;
        vec2 all = lightwork_grid_through(lightwork_grid_vec3(movers, at) - around, lightwork_grid_vec3(movers, at + 3u) + around, origin, inverse);
        if (max(all.x, 0.0) > min(all.y, limit)) {
            continue;
        }
        // A group with a mark is one mob in several boxes. A ray that starts inside the box around them is on the mob
        // itself, which none of its own boxes shade, and so is one from a mob's surface that starts near that box.
        bool asksWhose = !lightwork_gridSkipsMovers && (lightwork_gridOnMover || lightwork_gridHidesCarrier);
        if (!lightwork_gridSkipsMovers && movers.word[at + 6u] != 0u) {
            if (all.x < 0.0 || asksWhose && lightwork_grid_is_own_box(origin, lightwork_grid_vec3(movers, at), lightwork_grid_vec3(movers, at + 3u))) {
                continue;
            }
            // each of the other groups' boxes is a mob by itself
            asksWhose = false;
        }
        for (uint member = 0u; member < GRID_MOVER_GROUP_SIZE; member++) {
            uint box = at + 8u + member * 6u;
            vec3 low = lightwork_grid_vec3(movers, box) - around;
            vec3 high = lightwork_grid_vec3(movers, box + 3u) + around;
            if (asksWhose && lightwork_gridHidesCarrier && lightwork_grid_is_near(lightwork_gridCarried, low, high, GRID_AROUND_CARRIER)) {
                continue;
            }
            vec2 one = lightwork_grid_through(low, high, origin, inverse);
            // a ray that starts in the box is on the mob itself, which its own box doesn't shade
            bool isMet = lightwork_gridSkipsMovers
                    ? one.y > 0.0 && one.x <= one.y && one.x < limit
                    : one.x > 0.0 && one.x <= one.y && one.y < limit;
            if (isMet) {
                reached = max(one.x, 0.0);
                return true;
            }
        }
    }
    return false;
}

// How much of a light a point gets through the blocks: 1 if nothing is in the way for limit blocks along direction, 0
// if something is. origin is relative to the corner of the camera's block (lightwork_block_local). A ray that leaves the
// part of the world the grid has reaches its light. reached is how far the ray got before it was stopped, to the block
// it was stopped in, and 0 for a ray that wasn't. nearMovers has a bit for each group of movers the ray may meet, and
// none for a ray that is known to be nowhere near the box of a mob.
float lightwork_grid_trace(vec3 origin, vec3 direction, float limit, uvec2 nearMovers, out float reached) {
    GridWords header = GridWords(LightworkTracedSun.zw);
    vec3 ray = mix(direction, vec3(1.0e-6), lessThan(abs(direction), vec3(1.0e-6)));
    vec3 inverse = 1.0 / ray;

    lightwork_gridMetMover = false;
    reached = 0.0;
    if ((LightworkFlags.y & LIGHTWORK_TEST_NO_RAYS) != 0) {
        return 1.0;
    }
    if (nearMovers != uvec2(0u) && lightwork_grid_hits_mover(header, nearMovers, origin, inverse, limit, reached)) {
        if (!lightwork_gridSkipsMovers && (LightworkGridTable.w & lightwork_gridLight) != 0u) {
            return 0.0;
        }
        lightwork_gridMetMover = true;
        reached = 0.0;
    }
    float travelled = 0.0;
    if (lightwork_gridSkipsBlocks) {
        return 1.0;
    }

    // What a ray carries from block to block is kept small: every value of it takes a register of the graphics
    // card for each pixel, and a shader with fewer of them runs for more pixels at once.
    ivec3 base = LightworkCameraBlock.xyz;
    ivec3 cell = ivec3(floor(origin));
    // the place in the table of the section whose two words are at hand
    int sectionAt = -1;
    uvec2 entry = uvec2(0u);

    for (int i = 0; i < GRID_MOST_STEPS; i++) {
        if (!lightwork_grid_has(cell)) {
            break;
        }
        ivec3 world = cell + base;
        int worldAt = lightwork_grid_section_at(world >> 4);
        if (worldAt != sectionAt) {
            sectionAt = worldAt;
            entry = lightwork_grid_section(worldAt);
        }
        // a block's four bits, or more for one in a section that is all air
        uint filled = entry.x & 3u;
        uint block = filled == GRID_EMPTY ? GRID_FIRST_CLEAR + 15u : GRID_BLOCK_SOLID;
        if (filled > GRID_SOLID) {
            block = lightwork_grid_block(lightwork_grid_record(entry), world & 15);
        }

        // The stretch of blocks the ray may cross at once: as far around its block as all is empty, or its block alone
        // where that lets the ray through although it isn't empty.
        ivec3 lowest = cell;
        ivec3 highest = cell;
        if (block >= GRID_FIRST_CLEAR) {
            int clear = int(block - GRID_FIRST_CLEAR);
            ivec3 corner = cell - (world & 15);
            lowest = max(corner, cell - clear);
            highest = min(corner + 15, cell + clear);
            if (filled == GRID_EMPTY && (entry.y >> GRID_FLAGS_SHIFT & GRID_OPEN_ABOVE) != 0u && ray.y > 0.0) {
                highest.y = LightworkGridHigh.y - 1;
            }
        } else if (block == GRID_BLOCK_SOLID || (LightworkFlags.y & LIGHTWORK_TEST_CUBES) != 0) {
            // the block a ray starts in doesn't stop it
            if (i > 0) {
                reached = travelled;
                return 0.0;
            }
        } else if (lightwork_grid_hits_kind(header, lightwork_grid_special(lightwork_grid_record(entry), world & 15), origin - vec3(cell), ray, inverse, GRID_NEAR, limit)) {
            reached = max(travelled, GRID_NEAR);
            return 0.0;
        }

        // on to where the ray leaves that stretch
        vec3 next = (vec3(mix(lowest, highest + 1, greaterThan(ray, vec3(0.0)))) - origin) * inverse;
        int axis = next.x <= next.y && next.x <= next.z ? 0 : (next.y <= next.z ? 1 : 2);
        float leaves = next[axis];

        if (leaves >= limit) {
            break;
        }
        travelled = leaves;
        if (lowest != highest) {
            cell = clamp(ivec3(floor(origin + ray * leaves)), lowest, highest);
        }
        cell[axis] = ray[axis] > 0.0 ? highest[axis] + 1 : lowest[axis] - 1;
    }
    return 1.0;
}

// Whether anything is in the way, also of mobs' boxes wherever they are.
float lightwork_grid_light(vec3 origin, vec3 direction, float limit) {
    float reached;
    return lightwork_grid_trace(origin, direction, limit, uvec2(LightworkGridTable.z != 0u ? 0xFFFFFFFFu : 0u), reached);
}

// How much of the sun or moon a place sees, from where its ray starts. reached is how far the ray got before it was
// stopped, and 0 for one that wasn't.
float lightwork_grid_sun_reaching(vec3 origin, out float reached) {
    return lightwork_grid_trace(origin, LightworkShadowLightDirection.xyz, 1.0e5, lightwork_grid_sun_movers(origin), reached);
}

float lightwork_grid_sun_from(vec3 origin) {
    float reached;
    return lightwork_grid_sun_reaching(origin, reached);
}

// How much of the sun or moon a point of a surface sees, by its place relative to the camera.
//
// The place is often the middle of a texel, which every pixel of that texel works out from its own derivatives and gets
// a hair's breadth aside. Where the ray from there passes right along the edge of something, some of them found it in
// the way and others didn't: specks in the shadow of a cobweb. So it starts from the nearest GRID_PLACES-th of a block,
// on which lie the middles of the texels of any texture up to 512 pixels wide.
float lightwork_grid_sun(vec3 cameraRelative, vec3 normal) {
    vec3 place = round(lightwork_block_local(cameraRelative) * GRID_PLACES) / GRID_PLACES;
    return lightwork_grid_sun_from(place + normal * GRID_LIFT);
}

// The same from where a ray starts, for what asks about many places: sunbeams for the air they cross and for the
// spots around where they land.
float lightwork_grid_sun_hard(vec3 origin) {
    return lightwork_grid_sun_from(origin);
}

// Whether a point is within the room around a lamp that is known to have nothing in it that casts a shadow
// (render.gridrays.LampClearance): no block can be in the way of the lamp there. clear has four bits for how many
// blocks that room goes on past the lamp's own towards less and more x, then y, then z; all 0 where nothing is known.
// Below 0 it is the box of a lamp that shares its block with others, see lightwork_grid_lamp.
bool lightwork_grid_lamp_is_clear(vec3 lamp, vec3 point, int clear) {
    if (clear <= 0) {
        return false;
    }
    vec3 block = floor(lamp);
    vec3 low = block - vec3((ivec3(clear) >> ivec3(0, 8, 16)) & 15);
    vec3 high = block + 1.0 + vec3((ivec3(clear) >> ivec3(4, 12, 20)) & 15);
    return all(greaterThanEqual(point, low)) && all(lessThanEqual(point, high));
}

// How much of a lamp a point sees. Both are relative to the corner of the camera's block. The ray ends where it gets
// to the lamp's own block, which is in the grid like any other and would hide all of its light. clear is the room
// around it without anything in the way (lightwork_grid_lamp_is_clear).
//
// A lamp that shares its block with others (render.compat.SharedSpaces) is only a part of what is there, and its ray goes on to
// the lamp itself: below 0, clear has how far that reaches from its light in sixteenths of a block, five bits each towards
// less and more x, then y, then z (the lighting module's LampBox).
float lightwork_grid_lamp(vec3 lamp, vec3 point, int clear) {
    vec3 toLamp = lamp - point;
    float distance = length(toLamp);
    vec3 ray = toLamp / max(distance, 1.0e-6);
    vec3 safe = mix(ray, vec3(1.0e-6), lessThan(abs(ray), vec3(1.0e-6)));
    vec3 low = floor(lamp);
    vec3 high = low + 1.0;
    if (clear < 0) {
        low = lamp - vec3((ivec3(clear) >> ivec3(0, 10, 20)) & 31) / 16.0;
        high = lamp + vec3((ivec3(clear) >> ivec3(5, 15, 25)) & 31) / 16.0;
    }
    float reached = lightwork_grid_through(low, high, point, 1.0 / safe).x;
    float limit = min(distance, reached) - GRID_NEAR;
    if (limit <= 0.0) {
        lightwork_gridMetMover = false;
        return 1.0;
    }
    uvec2 nearMovers = lightwork_grid_lamp_faces_movers(point - lamp) ? lightwork_grid_lamp_movers(lamp) : uvec2(0u);
    bool meetsMovers = nearMovers != uvec2(0u);
    bool isClear = lightwork_grid_lamp_is_clear(lamp, point, clear);
    if (isClear && !meetsMovers) {
        lightwork_gridMetMover = false;
        return 1.0;
    }
    lightwork_gridLight = GRID_MOVERS_SHADE_LAMPS;
    // in a clear room only a mob can be in the way, and the ray needn't go through the blocks
    lightwork_gridSkipsBlocks = isClear;
    float seen = lightwork_grid_trace(point, ray, limit, nearMovers, reached);
    lightwork_gridSkipsBlocks = false;
    lightwork_gridLight = GRID_MOVERS_SHADE_SUN;
    return seen;
}

// How much of a light that something carries a point sees: a torch in a hand, a mob that glows, an item on the
// ground. Both are relative to the corner of the camera's block. Unlike a lamp it has no block of its own that would
// end its rays, so a ray goes nearly all the way to it: one that ended at the side of the block the light is in would
// lose the shadows of everything else in that block, and get them back when the light moves on to the next. It ends
// GRID_AROUND_CARRIED before the light, which may be a little way inside the wall its carrier stands at.
// hidesCarrier is for a light whose carrier casts no shadow from it. The boxes of a mob are right beside what it
// holds, so its shadow would otherwise cover half of what the light reaches.
float lightwork_grid_carried_light(vec3 light, vec3 point, bool hidesCarrier) {
    vec3 toLight = light - point;
    float distance = length(toLight);
    float limit = distance - GRID_AROUND_CARRIED;
    if (limit <= 0.0) {
        lightwork_gridMetMover = false;
        return 1.0;
    }
    lightwork_gridLight = GRID_MOVERS_SHADE_LAMPS;
    lightwork_gridCarried = light;
    lightwork_gridHidesCarrier = hidesCarrier;
    float reached;
    float seen = lightwork_grid_trace(point, toLight / distance, limit, lightwork_grid_lamp_movers(light), reached);
    lightwork_gridHidesCarrier = false;
    lightwork_gridLight = GRID_MOVERS_SHADE_SUN;
    return seen;
}

#else

bool lightwork_has_grid() {
    return false;
}

float lightwork_grid_carried_light(vec3 light, vec3 point, bool hidesCarrier) {
    return 1.0;
}

float lightwork_grid_light(vec3 origin, vec3 direction, float limit) {
    return 1.0;
}

float lightwork_grid_lamp(vec3 lamp, vec3 point, int clear) {
    return 1.0;
}

float lightwork_grid_sun(vec3 cameraRelative, vec3 normal) {
    return 1.0;
}

float lightwork_grid_sun_hard(vec3 origin) {
    return 1.0;
}

bool lightwork_grid_sun_meets_movers(vec3 origin) {
    return false;
}

bool lightwork_grid_sun_passes_movers(vec3 origin, vec3 direction) {
    return false;
}

bool lightwork_grid_lamp_meets_movers(vec3 lamp) {
    return false;
}

bool lightwork_grid_passes_movers(vec3 point, vec3 lamp) {
    return false;
}

float lightwork_grid_sun_reaching(vec3 origin, out float reached) {
    reached = 0.0;
    return 1.0;
}

#endif

#endif
