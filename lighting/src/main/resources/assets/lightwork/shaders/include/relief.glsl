#ifndef LIGHTING_RELIEF_GLSL
#define LIGHTING_RELIEF_GLSL

// The depth of terrain's textures (Surface relief: Deep), see SurfaceShading and SurfaceHeights. A face is a field of columns
// with flat tops, one for each texel of its texture. A line of sight, and then one to the light, is followed from column to
// column, so none is skipped and only those on the way are read. Lightwork's terrain shader has this too (its
// hooks/relief.glsl), so it uses nothing but the two uniforms below. For opaque terrain only.
//
// With RELIEF_EDGES grooves go on around the edge of a block. What is solid there is what lies below the relief of both faces, so
// a line of sight is followed in three dimensions, and where it leads out of the block again nothing is drawn (isOpen). Unless the
// edge touches that of a block that stands out in front of it: that is a corner, where nobody can look past the block.
//
// From straight ahead no column hides another, and a light straight ahead has no shadows. What is left of the relief then is
// its form (SurfaceForm): hollows and the feet of steps get less light than edges, and slopes more or less by where they face.
layout(std140) uniform u_Relief {
    vec4 u_ReliefShape; // depth in blocks, where it starts to fade and where it is gone, how dark its shadows are
#ifdef RELIEF_EDGES
    vec4 u_ReliefCamera; // its place among the blocks below, and how far from it they are known
    uvec4 u_ReliefBlocks[512]; // ReliefBlocks: 32 by 32 by 32 blocks around the camera, two bits each
#endif
};

// Laid out like the block atlas. The lower bytes are height, column and row in the sprite, and the powers of two of the sprite's
// width and height, 0 where a texture has only a form. The upper ones are the form, light and slopes along u and v, and whether
// there is anything at all.
uniform usampler2D u_ReliefTex;

const int RELIEF_MOST_STEPS = 40;
const float RELIEF_FULL_DEPTH = 1.0 / 16.0; // at an intensity of 100 %
const float RELIEF_FORM_LIGHT = 0.5; // SurfaceForm.MOST_LIGHT
const float RELIEF_FORM_SLOPE = 0.18;
// How much of it there is on a face that is seen from straight ahead, and from the side
const float RELIEF_FORM_AHEAD = 0.75;
const float RELIEF_FORM_STEEP = 1.8;
// Where most of the light comes from that has no direction of its own: above, and for floors from one side.
const vec3 RELIEF_SKY = vec3(0.0, 0.894, 0.447);

struct Relief {
    float strength; // 0 if there is none here, or too little to be seen
    vec2 texCoord; // of the texel that is seen
    vec3 shift; // along the face, from the pixel to the middle of that texel
    vec3 normal; // of the top or side that is seen
    bool isSide;
    float depth; // in blocks
    float formLight; // how much more light the texel that is seen gets, wherever it comes from
    vec3 formSlope; // and how much more of a light by its direction
    bool isOpen; // whether it is a groove that is looked through, past the edge of the block

    vec3 alongU; // texels for each block, along u and along v on the face. Known also where there is no relief.
    vec3 alongV;

    // for the way to a light
    vec2 place; // in texels from the sprite's corner
    ivec2 origin;
    ivec2 last; // texel of the sprite, which is one less than a power of two
    bool hasEdges; // whether it is known what is next to the block
    uint block; // which of u_ReliefBlocks this is, and above that which ways along u, along v and out of the face lead among them
};

// How far below the face the top of a column is, in 255ths of the deepest there is. The sprite goes on past its edges.
uint reliefDrop(Relief relief, ivec2 cell) {
    return 255u - (texelFetch(u_ReliefTex, relief.origin + (cell & relief.last), 0).r & 255u);
}

float reliefDeepest(Relief relief) {
    return u_ReliefShape.x * relief.strength;
}

float reliefDepthOf(Relief relief, uint drop) {
    return float(drop) / 255.0 * reliefDeepest(relief);
}

int reliefSteps(Relief relief) {
    return min((max(relief.last.x, 15) + 1) * 5 / 8, RELIEF_MOST_STEPS);
}

// How far a direction goes in texels along u and v, and below the face, for each block
vec3 reliefRate(Relief relief, vec3 direction, vec3 normal) {
    return vec3(dot(direction, relief.alongU), dot(direction, relief.alongV), -dot(direction, normal));
}

// The way in blocks that so many texels are along u and v
vec3 reliefWay(Relief relief, vec2 texels) {
    return relief.alongU * (texels.x / dot(relief.alongU, relief.alongU)) + relief.alongV * (texels.y / dot(relief.alongV, relief.alongV));
}

// The way in blocks to the next column along u and along v
void reliefGrid(vec2 place, vec2 rate, out vec2 next, out vec2 between) {
    vec2 speed = max(abs(rate), vec2(1e-5));
    vec2 inCell = fract(place);
    next = mix(inCell, 1.0 - inCell, step(0.0, rate)) / speed;
    between = 1.0 / speed;
}

#ifdef RELIEF_EDGES
const uint RELIEF_NOTHING = 0u;
const uint RELIEF_WHOLE_BLOCK = 2u;
const uint RELIEF_WHOLE_BELOW = 3u; // only its underside is that of a whole block
// In the upper byte of the last channel: the sprite covers a whole face, and goes on around the block's upright edges or all of them
const uint RELIEF_WHOLE_FACE = 2u;
const uint RELIEF_UPRIGHT_EDGES = 4u;
const uint RELIEF_ALL_EDGES = 8u;
const int RELIEF_EDGE_STEPS = 32;

uint reliefBlockAt(ivec3 cell) {
    cell &= 31;
    return uint(cell.y << 10 | cell.z << 5 | cell.x);
}

// The ways that the texture's u and v and the face's normal go, five bits each: where the axis is among the bits of a block, and
// whether it is backwards.
const uint RELIEF_WAY_U = 15u;
const uint RELIEF_WAY_V = 20u;
const uint RELIEF_WAY_OUT = 25u;

uint reliefWayOf(vec3 axis) {
    return uint(dot(abs(axis.yz), vec2(10.0, 5.0))) | (axis.x + axis.y + axis.z < 0.0 ? 16u : 0u);
}

uint reliefWays(vec3 u, vec3 v, vec3 normal) {
    return reliefWayOf(u) << RELIEF_WAY_U | reliefWayOf(v) << RELIEF_WAY_V | reliefWayOf(normal) << RELIEF_WAY_OUT;
}

uint reliefBlockBeside(uint block, uint axis, bool isForward) {
    uint way = block >> axis;
    uint at = way & 15u;
    uint next = block + (isForward == ((way & 16u) == 0u) ? 1u << at : 31u << at);
    return block & ~(31u << at) | next & 31u << at;
}

uint reliefContent(uint block) {
    return u_ReliefBlocks[block >> 6 & 511u][block >> 4 & 3u] >> (block & 15u) * 2u & 3u;
}

// Whether what is in front of the block beside this one lies on the edge between the two. The edge is a corner then and not an
// outline, and all that could be seen through a groove there is what the blocks hide. Only the underside of some blocks reaches it.
bool isReliefCorner(uint block, uint beside) {
    uint front = reliefBlockBeside(beside, RELIEF_WAY_OUT, true);
    uint content = reliefContent(front);
    return content == RELIEF_WHOLE_BLOCK || content == RELIEF_WHOLE_BELOW && ((front >> 10) - (block >> 10) & 31u) == 1u;
}

// alongU or alongV as an axis. Only for a sprite on the whole face of a block, where there are as many texels to a block as it has.
vec3 reliefAxis(Relief relief, vec3 along) {
    return round(along / float(relief.last.x + 1));
}

// After a step to another column: whether that is beyond the edge of the block and there is nothing. Otherwise the wall goes on.
bool stepsIntoTheOpen(inout Relief relief, ivec2 cell, bool isAcross, vec2 rate) {
    int inSprite = isAcross ? cell.x & relief.last.x : cell.y & relief.last.y;
    bool isForward = (isAcross ? rate.x : rate.y) > 0.0;

    if (inSprite != (isForward ? 0 : isAcross ? relief.last.x : relief.last.y)) {
        return false;
    }

    uint beside = reliefBlockBeside(relief.block, isAcross ? RELIEF_WAY_U : RELIEF_WAY_V, isForward);
    uint content = reliefContent(beside);
    bool isCorner = isReliefCorner(relief.block, beside);
    relief.block = beside;
    relief.hasEdges = content == RELIEF_WHOLE_BLOCK && !isCorner;
    return content == RELIEF_NOTHING && !isCorner;
}

// The faces of the block that this one ends at along u and along v, one of each, as bits: three to tell how the texture lies
// there, and whether the face is at the end of u or v, and is one whose relief can be seen from here.
const int RELIEF_SIDE_TURNED = 1; // what goes along the edge goes along v there
const int RELIEF_SIDE_BACKWARDS = 2; // it goes the other way
const int RELIEF_SIDE_FROM_END = 4; // the edge is at the end of the texture there
const int RELIEF_SIDE_AT_END = 8;
const int RELIEF_SIDE_IS_THERE = 16;

// How the texture lies on the face with a normal, next to the edge it has with the one with the normal here. alongEdge is the
// direction of the edge. Plain cubes have their textures the way SpriteEdges knows them.
int reliefSideTurn(vec3 there, vec3 here, vec3 alongEdge) {
    vec3 u = there.y != 0.0 ? vec3(1.0, 0.0, 0.0) : vec3(there.z, 0.0, -there.x);
    vec3 v = there.y != 0.0 ? vec3(0.0, 0.0, there.y) : vec3(0.0, -1.0, 0.0);
    bool isTurned = abs(dot(v, alongEdge)) > 0.5;
    return (isTurned ? RELIEF_SIDE_TURNED : 0)
            | (dot(isTurned ? v : u, alongEdge) < 0.0 ? RELIEF_SIDE_BACKWARDS : 0)
            | (dot(isTurned ? u : v, here) > 0.0 ? RELIEF_SIDE_FROM_END : 0);
}

vec3 reliefSideNormal(Relief relief, vec3 along, int side) {
    return reliefAxis(relief, along) * ((side & RELIEF_SIDE_AT_END) != 0 ? 1.0 : -1.0);
}

bool isReliefSideOpen(uint block, uint axis, int side) {
    uint beside = reliefBlockBeside(block, axis, (side & RELIEF_SIDE_AT_END) != 0);
    return reliefContent(beside) == RELIEF_NOTHING && !isReliefCorner(block, beside);
}

// place and size are in texels, rate in texels for each block of the line of sight, and reach how many of those it gets
// before it is as deep as this face's relief. isStandard and isUpright are what SpriteEdges says of the sprite: only with one
// of them is it known what that face looks like.
int findSide(Relief relief, float place, float rate, vec3 along, vec3 alongEdge, vec3 normal, float reach, uint axis, bool isStandard, bool isUpright) {
    float size = float(relief.last.x + 1);
    bool isAtEnd = place > size * 0.5;
    int side = isAtEnd ? RELIEF_SIDE_AT_END : 0;
    float inwards = isAtEnd ? size - place : place;
    bool isOutwards = isAtEnd ? rate > 0.0 : rate < 0.0;

    if (!(isStandard || isUpright) || inwards >= reliefDeepest(relief) * size + (isOutwards ? reach : 0.0) || !isReliefSideOpen(relief.block, axis, side)) {
        return side;
    }

    // the sprite of an upright side goes on with its other end on the next one
    int turn = isStandard ? reliefSideTurn(reliefSideNormal(relief, along, side), normal, alongEdge)
            : RELIEF_SIDE_TURNED | (isAtEnd ? 0 : RELIEF_SIDE_FROM_END);
    return side | turn | RELIEF_SIDE_IS_THERE;
}

// The column of that face which a cube of the block is in, by how far along the edge and how far below this face it is
ivec2 reliefCellOn(Relief relief, int side, int alongEdge, int below) {
    alongEdge ^= (side & RELIEF_SIDE_BACKWARDS) != 0 ? relief.last.x : 0;
    below ^= (side & RELIEF_SIDE_FROM_END) != 0 ? relief.last.x : 0;
    return (side & RELIEF_SIDE_TURNED) != 0 ? ivec2(below, alongEdge) : ivec2(alongEdge, below);
}

// followSight for what is close to an edge. The block is cut into cubes as large as a texel, and in each of them it is solid from
// where the line of sight is below the relief of all faces that meet here. Everything is counted in texels along u, along v and
// below the face, and little is kept from cube to cube: whatever is, every pixel of the land has registers for.
ivec2 followEdge(inout Relief relief, vec3 rate, vec3 normal, ivec2 sides) {
    vec2 start = relief.place;
    float size = float(relief.last.x + 1);
    vec3 speed = vec3(rate.xy, rate.z * size);
    // the way for each texel, and to the far end of the first one along each axis
    vec3 between = mix(vec3(-1.0), vec3(1.0), greaterThanEqual(speed, vec3(0.0))) / max(abs(speed), vec3(1e-5));
    ivec3 cube = ivec3(floor(start), 0);
    vec3 next = (step(vec3(0.0), between) - vec3(start - floor(start), 0.0)) * between;
    ivec2 seen = cube.xy;
    float way = 0.0;
    uint before = 0u; // how deep the three faces' columns were in the last cube, a byte each, and along which axis it was left, from 1 on

    for (int i = 0; i < RELIEF_EDGE_STEPS; i++) {
        uint drops = reliefDrop(relief, cube.xy);
        float end = min(next.x, min(next.y, next.z));
        float from = max(way, reliefDepthOf(relief, drops) / rate.z);
        float until = end;
        int hit = 0;
        seen = cube.xy;

        for (int n = 0; n < 2; n++) {
            int side = sides[n];

            if ((side & RELIEF_SIDE_IS_THERE) == 0) {
                continue;
            }

            ivec2 there = reliefCellOn(relief, side, cube[1 - n], cube.z);
            uint drop = reliefDrop(relief, there);
            drops |= drop << (8 + 8 * n);
            // when the line of sight is as far behind that face as the column's top is
            float top = reliefDepthOf(relief, drop) * size;
            float arrives = (((side & RELIEF_SIDE_AT_END) != 0 ? size - top : top) - start[n]) * between[n];
            bool isOutwards = (side & RELIEF_SIDE_AT_END) != 0 ? between[n] > 0.0 : between[n] < 0.0;

            if (isOutwards) {
                until = min(until, arrives);
            } else if (arrives > from) {
                from = arrives;
                hit = n + 1;
                seen = there;
            }
        }

        if (from <= until) {
            if (hit != 0) {
                relief.isSide = true;
                relief.normal = reliefSideNormal(relief, hit == 1 ? relief.alongU : relief.alongV, sides[hit - 1]);
            } else if (from <= way && i > 0) {
                ivec3 higher = ivec3(uvec3(before, before >> 8, before >> 16) & 255u) - ivec3(uvec3(drops, drops >> 8, drops >> 16) & 255u);
                float edge = float(max(higher.x, max(higher.y, higher.z))) / 255.0;
                int crossed = int(before >> 24);
                vec3 wall = crossed == 3 ? normal : reliefAxis(relief, crossed == 1 ? relief.alongU : relief.alongV) * -sign(between[crossed - 1]);
                relief.isSide = true;
                relief.normal = normalize(mix(normal, wall, smoothstep(0.1, 0.5, edge)));
            }

            way = from;
            break;
        }

        way = end;
        int crossed = end == next.x ? 1 : end == next.y ? 2 : 3;
        before = drops | uint(crossed) << 24;
        int ahead = between[crossed - 1] > 0.0 ? 1 : -1;
        cube[crossed - 1] += ahead;
        next[crossed - 1] += abs(between[crossed - 1]);

        // into the next block, whose texture is taken to go on like this one's
        if (crossed != 3 && (cube[crossed - 1] & relief.last.x) == (ahead > 0 ? 0 : relief.last.x)) {
            uint beside = reliefBlockBeside(relief.block, crossed == 1 ? RELIEF_WAY_U : RELIEF_WAY_V, ahead > 0);
            uint content = reliefContent(beside);
            bool isCorner = isReliefCorner(relief.block, beside);
            relief.block = beside;

            if (content != RELIEF_WHOLE_BLOCK && !(content == RELIEF_NOTHING && isCorner)) {
                relief.isOpen = content == RELIEF_NOTHING && relief.hasEdges;
                break;
            }

            // beyond a corner nothing opens any more
            relief.hasEdges = relief.hasEdges && !isCorner;

            sides.x &= isReliefSideOpen(relief.block, RELIEF_WAY_U, sides.x) ? ~0 : ~RELIEF_SIDE_IS_THERE;
            sides.y &= isReliefSideOpen(relief.block, RELIEF_WAY_V, sides.y) ? ~0 : ~RELIEF_SIDE_IS_THERE;
        }
    }

    relief.depth = rate.z * way;
    relief.place = clamp(start + rate.xy * way, vec2(cube.xy) + 1e-3, vec2(cube.xy) + 0.999);
    relief.shift = reliefWay(relief, vec2(cube.xy) + 0.5 - start);
    return seen;
}
#endif

// Goes along the line of sight to the column it ends at, and returns that. drop is that of the column it starts in.
ivec2 followSight(inout Relief relief, uint drop, vec3 rate, vec3 normal) {
    vec2 next;
    vec2 between;
    reliefGrid(relief.place, rate.xy, next, between);

    vec2 start = relief.place;
    ivec2 cell = ivec2(floor(start));
    float way = 0.0;
    bool isAcross = false; // whether the last step was along u
    int steps = reliefSteps(relief);
    uint before = 0u;

    for (int i = 0; i < RELIEF_MOST_STEPS; i++) {
        float top = reliefDepthOf(relief, drop);

        if (top < rate.z * way - 1e-6) {
            relief.isSide = true;
            break;
        }

        float toTop = top / rate.z;

        if (toTop <= min(next.x, next.y) || i >= steps) {
            way = min(toTop, min(next.x, next.y));
            break;
        }

        before = drop;
        isAcross = next.x < next.y;

        if (isAcross) {
            way = next.x;
            next.x += between.x;
            cell.x += rate.x < 0.0 ? -1 : 1;
        } else {
            way = next.y;
            next.y += between.y;
            cell.y += rate.y < 0.0 ? -1 : 1;
        }

#ifdef RELIEF_EDGES
        if (relief.hasEdges && stepsIntoTheOpen(relief, cell, isAcross, rate.xy)) {
            relief.isOpen = true;
            break;
        }
#endif

        drop = reliefDrop(relief, cell);
    }

    relief.depth = rate.z * way;
    // stays in the column, on whichever side of its edge rounding would put it
    relief.place = clamp(start + rate.xy * way, vec2(cell) + 1e-3, vec2(cell) + 0.999);

    if (relief.isSide) {
        vec3 side = isAcross ? -normalize(relief.alongU) * sign(rate.x) : -normalize(relief.alongV) * sign(rate.y);
        // how high the side is, in parts of the depth: small steps are how round shapes are made, and as hard edges they would
        // be thin dark lines all over them
        float edge = float(int(before) - int(drop)) / 255.0;
        relief.normal = normalize(mix(normal, side, smoothstep(0.1, 0.5, edge)));
    }

    relief.shift = reliefWay(relief, vec2(cell) + 0.5 - start);
    return cell;
}

#ifdef RELIEF_EDGES
bool knowsEdges(Relief relief, uint sprite, vec3 view) {
    return (sprite & RELIEF_WHOLE_FACE) != 0u && relief.last.x == relief.last.y
            && dot(view, view) < u_ReliefCamera.w * u_ReliefCamera.w && reliefContent(relief.block) == RELIEF_WHOLE_BLOCK;
}

ivec2 followSightAndEdges(inout Relief relief, uint drop, uint sprite, vec3 view, vec3 rate, vec3 normal) {
    vec2 size = vec2(relief.last + 1);
    vec3 centre = u_ReliefCamera.xyz + view + reliefWay(relief, size * 0.5 - relief.place) - normal * 0.5;
    relief.block = reliefBlockAt(ivec3(floor(centre))) | reliefWays(reliefAxis(relief, relief.alongU), reliefAxis(relief, relief.alongV), round(normal));

    // most of a face is too far from its edges for them to matter, except to the light
    float deepest = reliefDeepest(relief);
    vec2 reach = abs(rate.xy) / rate.z * deepest;
    vec2 margin = size * deepest + reach;
    bool isInside = all(greaterThan(relief.place, margin)) && all(lessThan(relief.place, size - margin));
    relief.hasEdges = !isInside && knowsEdges(relief, sprite, view);

    if (relief.hasEdges) {
        bool isStandard = (sprite & RELIEF_ALL_EDGES) != 0u;
        bool isUpright = (sprite & RELIEF_UPRIGHT_EDGES) != 0u && abs(normal.y) < 0.5 && abs(relief.alongV.y) > size.y * 0.5;
        ivec2 sides = ivec2(
            findSide(relief, relief.place.x, rate.x, relief.alongU, relief.alongV, normal, reach.x, RELIEF_WAY_U, isStandard, isUpright),
            findSide(relief, relief.place.y, rate.y, relief.alongV, relief.alongU, normal, reach.y, RELIEF_WAY_V, isStandard, false)
        );

        if (((sides.x | sides.y) & RELIEF_SIDE_IS_THERE) != 0) {
            return followEdge(relief, rate, normal, sides);
        }
    }

    ivec2 seen = followSight(relief, drop, rate, normal);

    if (isInside) {
        relief.hasEdges = relief.depth > 1e-5 && u_ReliefShape.w > 0.0 && knowsEdges(relief, sprite, view);
    }

    return seen;
}
#endif

// What is seen at a pixel. The derivatives are the caller's, so that this can be used after an early return.
Relief findRelief(vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec3 view, vec3 viewDx, vec3 viewDy, vec3 normal) {
    vec2 atlas = vec2(textureSize(u_ReliefTex, 0));
    vec2 inAtlas = texCoord * atlas;
    Relief relief;
    relief.strength = 0.0;
    relief.texCoord = texCoord;
    relief.shift = vec3(0.0);
    relief.normal = normal;
    relief.isSide = false;
    relief.depth = 0.0;
    relief.formLight = 0.0;
    relief.formSlope = vec3(0.0);
    relief.isOpen = false;
    relief.hasEdges = false;
    relief.block = 0u;
    relief.place = vec2(0.0);
    relief.origin = ivec2(0);
    relief.last = ivec2(0);

    // across and along the texture, and then as long as there are texels to a block
    float det = texCoordDx.x * texCoordDy.y - texCoordDx.y * texCoordDy.x;
    bool isEdgeOn = abs(det) < 1e-16;
    relief.alongU = isEdgeOn ? vec3(0.0) : (viewDx * texCoordDy.y - viewDy * texCoordDx.y) / (det * atlas.x);
    relief.alongV = isEdgeOn ? vec3(0.0) : (viewDy * texCoordDx.x - viewDx * texCoordDy.x) / (det * atlas.y);
    relief.alongU /= max(dot(relief.alongU, relief.alongU), 1e-12);
    relief.alongV /= max(dot(relief.alongV, relief.alongV), 1e-12);

    uvec4 texel = texelFetch(u_ReliefTex, ivec2(inAtlas), 0);
    float distanceToCamera = length(view);

    if (texel.a == 0u || u_ReliefShape.x <= 0.0 || distanceToCamera >= u_ReliefShape.z) {
        return relief;
    }

    // texels that get smaller than a pixel would only shimmer
    vec2 perPixel = vec2(length(vec2(texCoordDx.x, texCoordDy.x)), length(vec2(texCoordDx.y, texCoordDy.y))) * atlas;
    float cosine = -dot(view, normal) / distanceToCamera;
    float shown = (1.0 - smoothstep(u_ReliefShape.y, u_ReliefShape.z, distanceToCamera))
            * (1.0 - smoothstep(0.5, 1.0, max(perPixel.x, perPixel.y)));

    if (shown < 0.02 || isEdgeOn) {
        return relief;
    }

    uint size = texel.a & 255u;
    // at a shallow angle a wall would show nothing but sides
    float strength = shown * smoothstep(0.04, 0.3, cosine);

    if (size != 0u && strength >= 0.02) {
        ivec2 start = ivec2(texel.gb & 255u);
        relief.strength = strength;
        relief.origin = ivec2(floor(inAtlas)) - start;
        relief.last = ivec2(1 << (size >> 4), 1 << (size & 15u)) - 1;
        relief.place = inAtlas - vec2(relief.origin);
        vec3 rate = reliefRate(relief, view / distanceToCamera, normal);
        uint drop = 255u - (texel.r & 255u);
#ifdef RELIEF_EDGES
        ivec2 seen = followSightAndEdges(relief, drop, texel.a >> 8, view, rate, normal);
#else
        ivec2 seen = followSight(relief, drop, rate, normal);
#endif

        if (seen != start) {
            seen = relief.origin + (seen & relief.last);
            texel = texelFetch(u_ReliefTex, seen, 0);
            // the middle of the texel, so that nothing next to it is mixed in
            relief.texCoord = (vec2(seen) + 0.5) / atlas;
        }
    }

    // a side of a column has a shade of its own
    if (!relief.isSide) {
        vec3 form = (vec3(texel.rgb >> 8) - 128.0) / 127.0 * shown * u_ReliefShape.x / RELIEF_FULL_DEPTH * mix(RELIEF_FORM_STEEP, RELIEF_FORM_AHEAD, cosine);
        relief.formLight = form.x * RELIEF_FORM_LIGHT;
        // away from where it rises
        relief.formSlope = -(normalize(relief.alongU) * form.y + normalize(relief.alongV) * form.z) * RELIEF_FORM_SLOPE;
    }

    return relief;
}

// How much of the light that comes from a direction gets to what is seen, from 1 down to what u_ReliefShape leaves of it
float reliefShadow(Relief relief, vec3 normal, vec3 toLight) {
    float cosine = dot(toLight, normal);

    if (relief.strength <= 0.0 || relief.depth <= 1e-5 || u_ReliefShape.w <= 0.0 || cosine <= 0.0) {
        return 1.0;
    }

    vec3 rate = reliefRate(relief, toLight, normal);
    vec2 next;
    vec2 between;
    reliefGrid(relief.place, rate.xy, next, between);

    ivec2 cell = ivec2(floor(relief.place));
    float depth = relief.depth - 1e-4;
    // a light that only just grazes the face leaves every joint in the dark, which is right but makes for black lines
    float darkness = u_ReliefShape.w * mix(0.6, 1.0, smoothstep(0.0, 0.4, cosine));
    int steps = reliefSteps(relief);

    for (int i = 0; i < RELIEF_MOST_STEPS && i < steps; i++) {
        float way;
        bool isAcross = next.x < next.y;

        if (isAcross) {
            way = next.x;
            next.x += between.x;
            cell.x += rate.x < 0.0 ? -1 : 1;
        } else {
            way = next.y;
            next.y += between.y;
            cell.y += rate.y < 0.0 ? -1 : 1;
        }

        float above = depth + rate.z * way;

        if (above <= 0.0) {
            return 1.0;
        }

#ifdef RELIEF_EDGES
        // the light comes in from the side of the block
        if (relief.hasEdges && stepsIntoTheOpen(relief, cell, isAcross, rate.xy)) {
            return 1.0;
        }
#endif

        if (above > reliefDepthOf(relief, reliefDrop(relief, cell)) + 1e-5) {
            // shallow parts, and those that are fading, have paler shadows
            float shallow = smoothstep(0.0, 0.6, relief.depth / u_ReliefShape.x);
            return 1.0 - darkness * mix(0.3, 1.0, shallow) * min(relief.strength * 2.0, 1.0);
        }
    }

    return 1.0;
}

// How much of the light that comes from everywhere gets to what is seen. The game shades the six directions of a block, and
// the sides of columns get the same. Hollows see less of the sky.
float reliefShade(Relief relief, vec3 normal) {
    if (relief.strength <= 0.0) {
        return 1.0;
    }

    float shade = 1.0 - 0.18 * min(relief.depth / max(u_ReliefShape.x, 1e-4), 1.0);

    if (relief.isSide) {
        vec3 own = relief.normal * relief.normal;
        vec3 face = normal * normal;
        float ownShade = own.x * 0.6 + own.y * (relief.normal.y > 0.0 ? 1.0 : 0.5) + own.z * 0.8;
        float faceShade = face.x * 0.6 + face.y * (normal.y > 0.0 ? 1.0 : 0.5) + face.z * 0.8;
        shade *= mix(1.0, clamp(ownShade / faceShade, 0.65, 1.15), min(relief.strength * 2.0, 1.0));
    }

    return shade;
}

// What the form of what is seen makes of a light. Goes with the colour of the texture, so that it is the same in all light that
// comes from the same side, however that is drawn.
float reliefForm(Relief relief, vec3 toLight) {
    return max(1.0 + relief.formLight + dot(relief.formSlope, toLight), 0.0);
}

// For what lies under something that fills the hollows
void flatten(inout Relief relief) {
    relief.strength = 0.0;
    relief.isSide = false;
    relief.isOpen = false;
    relief.formLight = 0.0;
    relief.formSlope = vec3(0.0);
}

// Takes the place of what was read from the block's texture, in a pass that draws terrain. tint is what that was multiplied by.
void showRelief(inout vec4 color, Relief relief, sampler2D blockTexture, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec4 tint, vec3 normal) {
    // where nothing moved the edges of texels stay as smooth as the pass made them
    if (relief.texCoord != texCoord) {
        color = textureGrad(blockTexture, relief.texCoord, texCoordDx, texCoordDy) * tint;
    }

    color.rgb *= reliefShade(relief, normal) * reliefForm(relief, RELIEF_SKY);
}

#endif
