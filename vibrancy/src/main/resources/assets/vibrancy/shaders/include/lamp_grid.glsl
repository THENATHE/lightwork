// All lamps, and which of them reach a place. LampGrid makes the lists, and LampsTogether what is known about each lamp.
uniform usamplerBuffer u_Lamps;
uniform usamplerBuffer u_LampCells;
uniform usamplerBuffer u_LampLists;

struct Lamp {
    vec3 position; // relative to the camera's block
    float radius; // 0 while it isn't drawn
    vec3 color; // of the part that is drawn with its shadow map
    vec3 fullColor;
    int flags;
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

Lamp readLamp(int index) {
    vec4 sphere = uintBitsToFloat(texelFetch(u_Lamps, index * 3));

    if (sphere.w <= 0.0) {
        return Lamp(vec3(0.0), 0.0, vec3(0.0), vec3(0.0), 0);
    }

    uvec4 light = texelFetch(u_Lamps, index * 3 + 1);
    vec3 color = uintBitsToFloat(light.rgb);
    float share = uintBitsToFloat(texelFetch(u_Lamps, index * 3 + 2).a);
    return Lamp(sphere.xyz, sphere.w, color * share, color, int(light.a));
}

// The rest of what readLightMaps takes
int readLampPlaces(int index) {
    return int(texelFetch(u_Lamps, index * 3 + 2).r);
}

LampSource readLampSource(int index) {
    vec2 source = uintBitsToFloat(texelFetch(u_Lamps, index * 3 + 2).gb);
    return LampSource(source.x, source.y);
}
