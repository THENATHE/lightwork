// All lamps, and which of them reach a place. LampGrid makes the lists, and LampsTogether what is known about each lamp.
uniform usamplerBuffer u_Lamps;
uniform usamplerBuffer u_LampCells;
uniform usamplerBuffer u_LampLists;

struct Lamp {
    vec3 position; // relative to the camera's block
    float radius; // 0 while it isn't drawn
    vec3 color; // black for one that only casts shadows
};

// What the game's own light has of a lamp
struct LampSource {
    float level; // at the lamp itself
    float fade; // below 1 for one that comes or goes
};

// Where the list of a place is, which starts with how many lamps there are in it. 0 if none reaches it.
int findLamps(vec3 position) {
    ivec3 cell = (u_LampGrid.xyz + ivec3(floor(position))) >> 3;
    uint key = uint(cell.x & 2047) | uint(cell.z & 2047) << 11 | uint(cell.y & 1023) << 22;
    uint last = 0xFFFFFFFFu >> uint(u_LampGrid.w);
    uint place = key * 0x9E3779B1u >> uint(u_LampGrid.w);
    uvec2 entry = texelFetch(u_LampCells, int(place)).rg;

    // at least half of the table is empty
    while (entry.g != 0u && entry.r != key) {
        place = place + 1u & last;
        entry = texelFetch(u_LampCells, int(place)).rg;
    }

    return int(entry.g);
}

int readLampList(int place) {
    return int(texelFetch(u_LampLists, place).r);
}

// Where a lamp is, relative to the camera's block, and in w how far it reaches: 0 while it isn't drawn.
vec4 readLampSphere(int index) {
    return uintBitsToFloat(texelFetch(u_Lamps, index * 4));
}

// The part of a lamp that every place in its reach needs, in one read (LampsTogether.putLight).
uvec4 readLampLight(int index) {
    return texelFetch(u_Lamps, index * 4 + 1);
}

// For whoever has a lamp's sphere and light and knows that it reaches the place
Lamp lampOf(vec4 sphere, uvec4 light) {
    return Lamp(sphere.xyz, sphere.w, vec3(unpackHalf2x16(light.r), unpackHalf2x16(light.g).x));
}

LampSource lampSourceOf(uvec4 light) {
    vec2 source = unpackHalf2x16(light.b);
    return LampSource(source.x, source.y);
}

// How much closer to the lamp than usual its shadows are in the game's own light, in blocks (LampsTogether.CLOSER_SHADE)
float lampCloserShade(uvec4 light) {
    return unpackHalf2x16(light.g).y;
}

// Which part of the answers of the lamps' rays is the lamp's (lamp_answers.glsl), below 0 for a lamp that has none
int lampSlotOf(uvec4 light) {
    return (int(light.a) & 255) - 1;
}

// The same for a lamp that may share its shadows with those beside it (LampPatches), which has the slot of a point in front
// of all of them. In a wall with both sides free there is one on each side, and way, from the lamp to the place, tells which
// it is. The uppermost bit of the light is set for such a lamp.
int lampSlotOf(uvec4 light, vec3 way) {
    uint axis = light.a >> 14u & 3u;
    bool isUpwards = axis != 0u && way[axis - 1u] > 0.0;
    return int(isUpwards ? light.a >> 24u & 127u : light.a & 255u) - 1;
}

// Whether the light of a lamp gets out of its block on the way to a place: past a lamp or another block right beside it
// there is none. Lamps with rays of their own know that from those.
bool leavesLamp(uvec4 light, vec3 way) {
    if (light.a >> 31u == 0u) {
        return true;
    }
    vec3 far = abs(way);
    uint axis = far.x >= max(far.y, far.z) ? 0u : far.y >= far.z ? 1u : 2u;
    uint side = axis * 2u + (way[axis] > 0.0 ? 1u : 0u);
    return (light.a >> (8u + side) & 1u) == 0u;
}

// How much of its shadows a lamp casts, from 0 to 1. Only so many lamps cast shadows ("Most torch shadows"), the
// nearest, and those past that number shine on everything in reach as if nothing were in the way: 0 for them, and
// in between for a lamp that is about to be one of them.
float lampShadowsOf(uvec4 light) {
    return float(light.a >> 16u & 255u) / 255.0;
}

// What a hardware ray to the lamp goes by: the flags of ray_query_term.glsl, and above those which TracedLight is the lamp's
const int TRACED_LIGHT_SHIFT = 8;

int readLampRays(int index) {
    return int(texelFetch(u_Lamps, index * 4 + 2).r);
}

// The room around the lamp without anything that casts a shadow (lightwork_grid_lamp_is_clear), 0 if none is known
int readLampClear(int index) {
    return int(texelFetch(u_Lamps, index * 4 + 3).r);
}

// Which ways from the lamp a mob is and how far (lightwork_gridLampMovers and lightwork_gridLampMoversFrom in
// lightwork:grid_rays.glsl)
void readLampMovers(int index, out uvec2 directions, out float nearest) {
    uvec4 last = texelFetch(u_Lamps, index * 4 + 3);
    directions = last.ba;
    nearest = float(last.g >> 9u & 127u) * 0.25;
}
