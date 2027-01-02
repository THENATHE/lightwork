// What a lamp that moves has besides what lamp_grid.glsl reads of every lamp, and the game's part of its light, which
// the world's own light has nothing of. MovingLamps writes it.
#include <lightwork:shadow_darkness.glsl>

uniform sampler2D u_LightTex;

const float FALLOFF = 15.0 / 7.75; // same as in Glow

// This many of them can cast shadows and be out of sight for what glows, the first of all
const int HIDDEN_LAMPS = 16;
// where u_Origin.w has a bit for each of those, above how often the size of the pass was halved
const int HIDDEN_LAMPS_SHIFT = 2;

struct MovingLamp {
    float count; // how many lamps in a heap it stands for
    float around; // how much of its light goes around things, from 0 to 1
    int walls; // where in u_Lamps the walls around it are, 0 if nobody has looked for them
    float wallsShown; // from 0 to 1
};

// light is what readLampLight has of it.
MovingLamp readMovingLamp(int index, uvec4 light) {
    ivec2 more = ivec2(texelFetch(u_Lamps, index * 4 + 2).gb);
    int places = more.x;
    return MovingLamp(float(more.y >> 2), lampSourceOf(light).fade,
            places & 0xFFFFFF, float(places >> 24 & 255) / 255.0);
}

// 1 for a light that something carries, 2 where whoever carries it casts no shadow from it, as g_LightCarried has it
int readLampCarried(int index) {
    return int(texelFetch(u_Lamps, index * 4 + 2).b) & 3;
}

// How far behind the wall that was found something has to be, in blocks, to lie behind it. The walls are only known for 64
// directions, and a floor that the light grazes is as far away as the end of its direction that is furthest.
const float WALL_SLACK = 0.5;
const float WALL_BLUR = 0.5;

// Whether a wall keeps the lamp from a place, for a lamp that sends no ray: from 0 to 1, without anything finer than a
// block. way is from the lamp to the place.
float pastWalls(MovingLamp lamp, vec3 way, float distance) {
    // the 64 directions are the squares of an octahedron that is unfolded, as in LampWalls
    vec3 direction = way / dot(abs(way), vec3(1.0));
    vec2 unfolded = direction.y >= 0.0 ? direction.xz : (1.0 - abs(direction.zx)) * mix(vec2(-1.0), vec2(1.0), greaterThanEqual(direction.xz, vec2(0.0)));
    ivec2 square = clamp(ivec2((unfolded * 0.5 + 0.5) * 8.0), 0, 7);
    int place = square.y * 8 + square.x;
    uint word = texelFetch(u_Lamps, lamp.walls + (place >> 4))[place >> 2 & 3];
    float wall = float(word >> uint((place & 3) * 8) & 255u) / 15.0;
    return 1.0 - smoothstep(wall + WALL_SLACK, wall + WALL_SLACK + WALL_BLUR, distance) * lamp.wallsShown;
}

// How much of a lamp's light a surface has. It goes around things as that of the game does around those near a lamp, but
// not through walls. past is how much of the lamp gets there, and diffuse how the surface is turned to it.
SEEN movingLampShare(float around, SEEN past, float diffuse) {
    float left = mix(1.0 - LightworkShadowParams.x, leftInShadow(), around);
    return mix(SEEN(left), SEEN(1.0), mix(SEEN(TURNED_AWAY * around), past, smoothstep(0.0, 0.1, diffuse)));
}

// The game's part of all lamps at a place. As in the game only the brightest counts, and all that shine there have a share
// in it: two torches are as bright as one, and where one of them is in the way of something the other is still there.
struct GameLight {
    float brightest;
    float total;
    float reaching;
};

GameLight noGameLight() {
    return GameLight(0.0, 0.0, 0.0);
}

void countGameLight(inout GameLight light, float level, float count, float share) {
    light.brightest = max(light.brightest, level);
    light.total += level * level * count;
    light.reaching += level * level * count * share;
}

vec3 lightmapOf(float level, float skyLevel) {
    return textureLod(u_LightTex, (vec2(level * 16.0, skyLevel) + 8.0) / 256.0, 0.0).rgb;
}

// known is the level of the game's own light there.
vec3 gameLightOf(GameLight light, float known, vec2 lightCoord) {
    if (light.brightest <= known) {
        return vec3(0.0);
    }

    return max(lightmapOf(light.brightest, lightCoord.y) - lightmapOf(known, lightCoord.y), 0.0) * light.reaching / max(light.total, 1e-6);
}
