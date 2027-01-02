#version 460
#extension GL_ARB_separate_shader_objects : require
#ifdef RAY_QUERY
#define LAMP_TINTS
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <lightwork:frame.glsl>
#include <lightwork:depth_surface.glsl>
#include <lightwork:shadow_mask.glsl>

// The shadow rays of all lamps, in a pass of their own over the screen once the solid world is drawn: for every
// pixel, the ray of each lamp that reaches its surface. The lamps' shaders, which light the same surfaces right
// after, only read what was found (lamp_answers.glsl). A shader that draws the world's surfaces is a slow place
// for rays: it keeps what it knows of a surface through every one of them.
//
// With Shadow refresh only the squares of the screen whose turn it is send every ray. The others keep what the
// frame before found for the same place, unless there is none, a mob that has moved lately is on the ray's way and the lamp
// is more than faint there, a block has changed on the ray's way, or the lamp wasn't there in the frame before.
//
// With MOVING it is for the lamps that move, such as a torch in a hand (MovingLamps): the first of them cast shadows, and
// one that isn't where it was in the frame before counts as one that wasn't there.
//
// With RAY_QUERY the lamps that have hardware rays send those from here as well, for the same pixels and as rarely ("Faster torch
// rays" in Ray Traced). An answer is one bit, and such a ray can have come through stained glass. So a pixel has one colour besides
// the bits, by which the light of all of its lamps together is multiplied (LAMP_TINTS in lamps_together_surface.glsl).

uniform sampler2D DepthSampler;
uniform usampler2D BeforeSampler;

layout(push_constant) uniform LampRays {
    ivec4 u_LampGrid; // the camera's block, w: how far the hash of a cell is shifted
    // x which squares of the screen send every ray in this frame, y how many frames it takes until all have, and
    // z how many pixels wide a square is. With x below 0 there is no frame before and every pixel sends its rays.
    // Above its lowest 8 bits z has how far from a lamp a place has to be to share the ray of the lamp's group, in blocks.
    // w: a bit for each of the first 32 groups of mobs' boxes with one in it that has moved lately.
    ivec4 Turn;
    // Where a block has changed since every square last sent its rays: xyz the middle of those blocks, relative to
    // the corner of the camera's block, and w how far around it they lie. Below 0 where none has.
    vec4 Changed;
    // What the player's rows spare. x: what "Misc torch optimizations" does, 1 no ray for a lamp whose answer its
    // light's shader wouldn't read, 2 plants keep their answers between turns,
    // and in the upper half the groups of mobs' boxes past the first 32 that have moved lately. y: how many lamps send a ray at a
    // pixel, the strongest there, 0 for all ("Torch shadow culling"). z: the most a surface can make of a lamp's
    // light (the shine of its highlight), as the bits of a float. w: with MOVING, how many of the lamps cast shadows.
    ivec4 Spared;
#ifdef RAY_QUERY
    uvec4 u_TracedLamps;
#endif
};

const int SKIPS_UNREAD = 1;
const int PLANTS_KEEP = 2;
const int MOVED_SHIFT = 16;
// the most that Torch shadow culling can be told to keep, short of all of them
const int MOST_STRONGEST = 32;
// as in lamps_together_surface.glsl: less than this rounds to nothing on screen
const float LEAST_VISIBLE = 0.5 / 255.0;
// on a white surface: whose shadow nobody can follow while a mob walks
const float FAINT = 4.0 / 255.0;
#ifdef MOVING
const float FALLOFF = 15.0 / 7.75; // same as in Glow
#endif

#include <lightwork:lamp_grid.glsl>
#include <lightwork:lamp_answers.glsl>
#ifdef RAY_QUERY
#define SURFACE_FROM_DEPTH
#include <lightwork:grid_light.glsl>
#include <lightwork:traced_lamps.glsl>
#include <lightwork:ray_query_term.glsl>
#endif

layout(location = 0) in vec2 texCoord;
// xy the answers, z how far in front of the camera the surface is, as the bits of a float, and w which way it faces
// in eighths (lightwork_mask_facing): 0 where no lamp reaches. With RAY_QUERY w has the colour of the light above that.
layout(location = 0) out uvec4 fragColor;

// Whether what the frame before found is of the surface that is that far away and faces that way.
bool isKeptFor(uvec4 found, float inFront, float facing) {
    return found.w != 0u && lightwork_mask_same_surface(inFront, facing, uintBitsToFloat(found.z), float(lampFacingOf(found)) / 8.0);
}

// Whether it can go on without asking. The colour of a place in coloured light is that of all lamps there together, and says
// nothing about them once one of them is asked anew. So such a place asks all of them in every frame.
bool canGoOn(uvec4 found) {
#ifdef RAY_QUERY
    return lampTintOf(found) == LAMP_NO_TINT;
#else
    return true;
#endif
}

// What the frame before found for a place, by where the place was on screen then. False where that was off screen
// or a surface other than this one was seen there, and in coloured light.
bool answersBefore(vec3 cameraRelative, float facing, out uvec2 kept) {
    kept = uvec2(0xFFFFFFFFu);
    vec4 before = LightworkViewProjectionPrev * vec4(cameraRelative, 1.0);
    if (before.w <= 0.05) {
        return false;
    }
    // the picture has a place where that frame's level was drawn (LightworkJitter)
    vec2 onScreen = before.xy / before.w * 0.5 + 0.5 + LightworkJitter.zw;
    if (any(lessThan(onScreen, vec2(0.0))) || any(greaterThanEqual(onScreen, vec2(1.0)))) {
        return false;
    }
    ivec2 last = textureSize(BeforeSampler, 0) - 1;
    ivec2 place = ivec2(onScreen * vec2(last + 1));
    uvec4 found = texelFetch(BeforeSampler, place, 0);
    if (isKeptFor(found, before.w, facing)) {
        // its neighbours aren't asked then, or the places without a colour would spread into those with one
        kept = found.xy;
        return canGoOn(found);
    }
    // At the edge of a torch, a fence or a mob, which of two surfaces a pixel shows changes from one frame to the next while
    // nothing moves, as TAA and FSR 3 draw the level a part of a pixel aside in every frame. The surface is a pixel aside in
    // the picture then (lightwork_mask_before does the same for the sun). A few such pixels cost as much as many: the graphics
    // card works on 64 at a time, and all of them wait for the rays of one.
    for (int i = 0; i < 4; i++) {
        ivec2 aside = (i < 2 ? ivec2(1, 0) : ivec2(0, 1)) * ((i & 1) * 2 - 1);
        found = texelFetch(BeforeSampler, clamp(place + aside, ivec2(0), last), 0);
        if (isKeptFor(found, before.w, facing)) {
            kept = found.xy;
            return canGoOn(found);
        }
    }
    return false;
}

// Whether the way from a place to a lamp passes the blocks that have changed.
bool passesAChange(vec3 from, vec3 lamp) {
    if (Changed.w < 0.0) {
        return false;
    }
    vec3 way = lamp - from;
    float along = clamp(dot(Changed.xyz - from, way) / max(dot(way, way), 1.0e-6), 0.0, 1.0);
    vec3 beside = Changed.xyz - (from + way * along);
    return dot(beside, beside) < Changed.w * Changed.w;
}

// Whether the way from a place to a lamp comes near a mob that has moved lately, as lightwork_grid_passes_movers has it for
// all mobs. Where only others are near, what was found a few frames ago still holds.
bool passesMovedMobs(vec3 point, vec3 lamp) {
    uvec2 moved = uvec2(Turn.w, uint(Spared.x) >> MOVED_SHIFT);
    if (LightworkGridTable.z == 0u || moved == uvec2(0u) || !lightwork_grid_lamp_faces_movers(point - lamp)) {
        return false;
    }
    uvec2 near = lightwork_grid_lamp_movers(lamp) & moved;
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    vec3 way = lamp - point;
    vec3 inverse = 1.0 / mix(way, vec3(1.0e-6), lessThan(abs(way), vec3(1.0e-6)));
    while (near != uvec2(0u)) {
        uint group = near.x != 0u ? uint(findLSB(near.x)) : 32u + uint(findLSB(near.y));
        near[group >> 5] &= near[group >> 5] - 1u;
        uint at = GRID_MOVER_GROUPS_AT + group * GRID_MOVER_GROUP_WORDS;
        vec2 through = lightwork_grid_through(lightwork_grid_vec3(movers, at) - GRID_AROUND_MOVER, lightwork_grid_vec3(movers, at + 3u) + GRID_AROUND_MOVER, point, inverse);
        if (max(through.x, 0.0) <= min(through.y, 1.0)) {
            return true;
        }
    }
    return false;
}

// Whether a place is in the box of a mob or right beside it, where the mob may still be drawn.
bool isAtMob(vec3 place) {
    uvec2 near = lightwork_grid_lamp_movers(place);
    GridWords movers = lightwork_grid_at(GridWords(LightworkTracedSun.zw), GRID_MOVERS);
    while (near != uvec2(0u)) {
        uint group = near.x != 0u ? uint(findLSB(near.x)) : 32u + uint(findLSB(near.y));
        near[group >> 5] &= near[group >> 5] - 1u;
        uint at = GRID_MOVER_GROUPS_AT + group * GRID_MOVER_GROUP_WORDS;
        if (group < LightworkGridTable.z && all(greaterThan(place, lightwork_grid_vec3(movers, at) - GRID_AROUND_MOVER))
                && all(lessThan(place, lightwork_grid_vec3(movers, at + 3u) + GRID_AROUND_MOVER))) {
            return true;
        }
    }
    return false;
}

// Whether the shader that draws the lamps' light on flat sides would leave a lamp's answer unread
// (lamps_together_surface.glsl, without shine and relief): its light there rounds to nothing whatever the texture, and
// the game's own light has nothing of the lamp there that a shadow could take away. The level is levelOf in
// lamp_shade.glsl, and both have room to spare for what the two shaders know differently of a place.
bool isUnread(int index, vec4 sphere, vec3 toLamp, vec3 normal, vec3 from) {
    uvec4 light = readLampLight(index);
    float level = lampSourceOf(light).level;
    vec3 way = -toLamp + normal * 0.5;
#ifdef MOVING
    // straight through the air and not along the axes (moving_lamps.glsl)
    if (level - length(way) * FALLOFF > -1.0) {
        return false;
    }
#else
    way = sqrt(way * way + 0.25 * (1.0 - abs(normal)));
    if (level - way.x - way.y - way.z > -0.5) {
        return false;
    }
#endif
    vec3 color = lampOf(sphere, light).color;
    float falloff = 1.0 - distance(from, sphere.xyz) / sphere.w;
    float diffuse = dot(normal, normalize(toLamp));
    float most = falloff * diffuse * intBitsToFloat(Spared.z) * max(color.r, max(color.g, color.b));
    return most < LEAST_VISIBLE * 0.5;
}

// How much a lamp does for a place, for telling the strongest lamps there from the rest.
float strengthOf(vec4 sphere, vec3 toLamp, vec3 normal) {
    float far = length(toLamp);
    return max(1.0 - far / sphere.w, 0.0) * (0.2 + abs(dot(normal, toLamp)) / max(far, 1.0e-3));
}

// The strength of the weakest of the strongest lamps at a place: a lamp below it sends no ray. 0 where there are no
// more lamps than may send one.
float weakestOfStrongest(int list, int count, vec3 lampsInGrid, vec3 start, vec3 normal, bool isAlongAxis) {
    int most = min(Spared.y, MOST_STRONGEST);
    float strongest[MOST_STRONGEST];
    // Nobody reads one that hasn't been set. But the compiler can't tell, and would keep all of them from one lamp to the
    // next, with a ray to each in between.
    for (int i = 0; i < MOST_STRONGEST; i++) {
        strongest[i] = 0.0;
    }
    int kept = 0;
    int weakest = 0;
    for (int place = list + 1; place <= list + count; place++) {
        int index = readLampList(place);
#ifdef MOVING
        // every list has those with shadows first
        if (index >= Spared.w) {
            break;
        }
#endif
        vec4 sphere = uintBitsToFloat(texelFetch(u_Lamps, index * 4));
        sphere.xyz += lampsInGrid;
        vec3 toLamp = sphere.xyz - start;
        if (sphere.w <= 0.0 || dot(toLamp, toLamp) > (sphere.w + 0.1) * (sphere.w + 0.1) || isAlongAxis && dot(normal, toLamp) <= 0.0) {
            continue;
        }
        float strength = strengthOf(sphere, toLamp, normal);
        // one without a slot has its shadows from another (LampPatches) and sends no ray anyway
        if (kept == most && strength <= strongest[weakest] || (texelFetch(u_Lamps, index * 4 + 3).g & 255u) == 0u) {
            continue;
        }
        if (kept < most) {
            strongest[kept] = strength;
            weakest = strength < strongest[weakest] ? kept : weakest;
            kept++;
            continue;
        }
        // it takes the place of the weakest, and another one is the weakest now
        strongest[weakest] = strength;
        weakest = 0;
        for (int i = 1; i < most; i++) {
            weakest = strongest[i] < strongest[weakest] ? i : weakest;
        }
    }
    return kept < most ? 0.0 : strongest[weakest];
}

#ifdef RAY_QUERY
// What is seen of a lamp by a ray from a place, which starts there already lifted off the surface: a hardware ray where the lamp has
// those, as the lamps' own shader sends it (tracedShadow), and a grid ray otherwise.
vec3 seenOfLamp(int index, vec3 lamp, int clear, vec3 from, vec3 lit) {
    g_LightInGrid = lamp;
#ifdef MOVING
    g_LightCarried = float(clear & 3);
#else
    g_LightClear = clear;
#endif
    int flags = readLampRays(index);
    u_ShadowData = rayDataOf(flags >> TRACED_LIGHT_SHIFT);
    return tracedShadow(from - lit * GRID_LIFT - lamp, lit, 1.0, flags);
}

// The light that a place gets from the lamps with these slots, before relief and shine. With ofOthers also from those that no ray
// was sent for as they have no slot.
vec3 arrivingFrom(uvec2 slots, bool ofOthers, int list, int count, vec3 lampsInGrid, vec3 from, vec3 normal, bool isAlongAxis) {
    vec3 arriving = vec3(0.0);
    for (int place = list + 1; place <= list + count; place++) {
        int index = readLampList(place);
        vec4 sphere = readLampSphere(index);
        vec3 toLamp = sphere.xyz + lampsInGrid - from;
        float far = length(toLamp);
        if (far >= sphere.w) {
            continue;
        }
        uvec4 light = readLampLight(index);
        int slot = lampSlotOf(light, -toLamp);
        if (slot < 0 ? !ofOthers : readLampAnswer(slots, slot) == 0.0 || !leavesLamp(light, -toLamp)) {
            continue;
        }
        float diffuse = dot(normal, toLamp) / far;
#ifdef MOVING
        diffuse = isAlongAxis ? diffuse : abs(diffuse);
#endif
        arriving += lampOf(sphere, light).color * ((1.0 - far / sphere.w) * max(diffuse, 0.0));
    }
    return arriving;
}
#endif

void main() {
    fragColor = uvec4(0u);
    // The middle of a pixel of the screen, as in post/shadow_mask.fsh. With Torch shadow resolution on Half and Quarter the
    // middle of a pixel here is a corner between four, and the place found there lies off the surface: far away by enough
    // for a ray to start inside the block.
    vec2 onScreen = (floor(texCoord * LightworkScreen.xy - 0.25) + 0.5) * LightworkScreen.zw;
    float depth = texture(DepthSampler, onScreen).r;
    // reversed depth: nothing was drawn here but the sky
    if (depth <= 0.0) {
        return;
    }
    vec3 position = lightwork_drawn_position(onScreen, depth);
    // The lamps are relative to the block Sodium has the camera in, which is not the same one where a coordinate
    // is below 0: there it rounds towards 0.
    vec3 lampsInGrid = vec3(u_LampGrid.xyz - LightworkCameraBlock.xyz);
    int list = findLamps(lightwork_block_local(position) - lampsInGrid);
    if (list == 0) {
        return;
    }

    LightworkDepthSurface surface = lightwork_surface_at(DepthSampler, onScreen, position);
    vec3 start = surface.place;
    vec3 normal = surface.normal;
    float facing = lightwork_mask_facing(normal);
    bool isAlongAxis = surface.isFlat;
    // The depth doesn't say what was drawn. A surface with no block behind it is a mob or something else that moves, which
    // the boxes of its own figure don't shade and which has no part in the texels of blocks (post/shadow_mask.fsh).
    lightwork_gridOnMover = lightwork_block_at(start - normal * 0.02) >= GRID_FIRST_CLEAR && isAtMob(start);
    if (lightwork_gridOnMover) {
        isAlongAxis = false;
        facing = LAMP_FACING_OF_MOBS;
    }
    // the lamps' shaders ask for the middle of the texel under the pixel
    vec3 point = lightwork_locked(LIGHTWORK_LOCK_SHADOWS) && isAlongAxis ? lightwork_texel_centre(start, normal, 16.0) : start;

    ivec2 square = ivec2(gl_FragCoord.xy) / (Turn.z & 255);
    // A plant always asks anew, as for the sun (post/shadow_mask.fsh), unless "Misc torch optimizations" has it wait
    // its turn like everything else.
    bool isDue = Turn.x < 0 || (square.x + square.y * 2) % Turn.y == Turn.x
            || !isAlongAxis && !lightwork_gridOnMover && (Spared.x & PLANTS_KEEP) == 0;
    uvec2 answers = uvec2(0xFFFFFFFFu);
    bool isKept = !isDue && answersBefore(position, facing, answers);
    // all that is still needed of the place on screen
    float inFront = (LightworkViewProjection * vec4(position, 1.0)).w;

    int count = readLampList(list);
    // Found at the first lamp that is about to send a ray, and not at all where the cell has no more lamps than
    // may send one.
    bool hasCut = Spared.y <= 0 || count <= Spared.y;
    float cut = 0.0;
    // The group of lamps whose ray was last asked for, and the slot that has its answer.
    int sharing = 0;
    int sharedSlot = 0;
    float ownWithin = float(Turn.z >> 8);
#ifdef RAY_QUERY
    // what glass on the way takes from the light of all lamps, and the colour of the ray that a group shares
    vec3 missing = vec3(0.0);
    uint sharedTint = LAMP_NO_TINT;
#endif
    for (int place = list + 1; place <= list + count; place++) {
        int index = readLampList(place);
#ifdef MOVING
        // every list has those with shadows first
        if (index >= Spared.w) {
            break;
        }
#endif
        vec4 sphere = uintBitsToFloat(texelFetch(u_Lamps, index * 4));
        if (sphere.w <= 0.0) {
            continue;
        }
        sphere.xyz += lampsInGrid;
        uvec4 last = texelFetch(u_Lamps, index * 4 + 3);
        ivec2 more = ivec2(last.rg);
        lightwork_gridLampMovers = last.ba;
        lightwork_gridLampMoversFrom = float(last.g >> 9u & 127u) * 0.25;
        int slot = (more.y & 255) - 1;
        vec3 toLamp = sphere.xyz - start;
        if (slot < 0 || dot(toLamp, toLamp) > (sphere.w + 0.1) * (sphere.w + 0.1)) {
            continue;
        }
        if ((more.y >> LAMP_SHADOWS_SHIFT & 255) == 0) {
            // past "Most torch shadows": it shines on the place without being asked
            answers = writeLampAnswer(answers, slot, 1.0);
            continue;
        }
        // a flat side that is turned away gets no light, and whatever else there is, such as a plant, is lit through
        float towards = dot(normal, toLamp);
        if (isAlongAxis && towards <= 0.0) {
            continue;
        }
        int group = more.y >> LAMP_GROUP_SHIFT & 255;
        bool isShared = group != 0 && dot(toLamp, toLamp) > ownWithin * ownWithin;
        if (isShared && group == sharing) {
            answers = writeLampAnswer(answers, slot, readLampAnswer(answers, sharedSlot));
#ifdef RAY_QUERY
            if (sharedTint != LAMP_NO_TINT) {
                missing += (1.0 - unpackLampTint(sharedTint))
                        * arrivingFrom(writeLampAnswer(uvec2(0u), slot, 1.0), false, list, count, lampsInGrid, point, normal, isAlongAxis);
            }
#endif
            continue;
        }
        vec3 lit = towards < 0.0 ? -normal : normal;
        vec3 from = point + lit * (GRID_LIFT + 1.0e-3);
        if ((Spared.x & SKIPS_UNREAD) != 0 && isAlongAxis && isUnread(index, sphere, toLamp, normal, from)) {
            // nobody reads it now; lit, should the lamp grow brighter before the pixel's next turn
            answers = isKept ? answers : writeLampAnswer(answers, slot, 1.0);
            continue;
        }
        // A mob that walks past is only followed in every frame where its shadow can be made out. The shadow of a lamp that
        // hardly lights the place comes with the pixel's turn, and most of the pairs of a crowded place are such.
        float most = max(1.0 - length(toLamp) / sphere.w, 0.0) * abs(towards) / max(length(toLamp), 1.0e-3) * 0.5;
        bool isNew = !isKept || (more.y & LAMP_SLOT_IS_NEW) != 0 || passesAChange(from, sphere.xyz)
                || most >= FAINT && passesMovedMobs(from, sphere.xyz);
#ifdef RAY_QUERY
        uint tint = LAMP_NO_TINT;
#endif
        if (isNew) {
            if (!hasCut) {
                cut = weakestOfStrongest(list, count, lampsInGrid, start, normal, isAlongAxis);
                hasCut = true;
                // this lamp from the start, so that nothing of it is kept while the others are looked at
                place--;
                continue;
            }
            if (strengthOf(sphere, toLamp, normal) < cut) {
                // a lamp that is not among the strongest here shines on the place without being asked
                answers = isKept ? answers : writeLampAnswer(answers, slot, 1.0);
                continue;
            }
#ifdef RAY_QUERY
            vec3 seen = seenOfLamp(index, sphere.xyz, more.x, from, lit);
            answers = writeLampAnswer(answers, slot, seen == vec3(0.0) ? 0.0 : 1.0);
            if (seen != vec3(0.0) && seen != vec3(1.0)) {
                tint = packLampTint(seen);
                missing += (1.0 - seen) * arrivingFrom(writeLampAnswer(uvec2(0u), slot, 1.0), false, list, count, lampsInGrid, point, normal, isAlongAxis);
            }
#elif defined(MOVING)
            answers = writeLampAnswer(answers, slot, lightwork_grid_carried_light(sphere.xyz, from, (more.x & 3) == 2));
#else
            answers = writeLampAnswer(answers, slot, lightwork_grid_lamp(sphere.xyz, from, more.x));
#endif
        }
        if (isShared) {
            sharing = group;
            sharedSlot = slot;
#ifdef RAY_QUERY
            sharedTint = tint;
#endif
        }
    }
    fragColor = uvec4(answers, floatBitsToUint(inFront), uint(facing * 8.0 + 0.5));
#ifdef RAY_QUERY
    uint tintOfAll = LAMP_NO_TINT;
    if (missing != vec3(0.0)) {
        vec3 all = arrivingFrom(answers, true, list, count, lampsInGrid, point, normal, isAlongAxis);
        tintOfAll = packLampTint(1.0 - missing / max(all, vec3(1.0e-4)));
    }
    fragColor.w |= tintOfAll << LAMP_TINT_SHIFT;
#endif
}
