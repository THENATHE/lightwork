// What the shadows of lamps take from the game's own light. That goes around corners, so where a lamp is blocked nearly all of
// it is still there, and a shadow that only lacked the light added on top could hardly be seen. The game shows the brightest
// lamp at every place. So where that one is blocked the next one counts, and a place that no lamp gets to keeps as much of
// all its light as a shadow of the sun.
#include <lightwork:shadow_darkness.glsl>

uniform sampler2D u_LightTex;

const vec3 LUMINANCE = vec3(0.2126, 0.7152, 0.0722);

// in levels, behind this much the game's own light is as dark as a shadow
const float LONGEST_DETOUR = 3.0;

struct LampShade {
    float known; // the level of light the game has there
    float brightest; // what the lamps that were counted would give without anything in the way
    KEPT_PAIR openAndReached; // how bright the brightest of them would make the place, and the same with their shadows
    float added; // the light on top of that, without shadows
    float reaching; // what the shadows leave of it
};

LampShade noLamps(float known) {
    return LampShade(known, 0.0, keepPair(vec2(0.0)), 0.0, 0.0);
}

// The game's own curve from levels to brightness, for comparing lamps. No lamp gives more than the game has there.
float brightnessOfLevel(LampShade shade, float level) {
    float share = clamp(min(level, shade.known) / 15.0, 0.0, 1.0);
    return share / (4.0 - 3.0 * share);
}

// The level a lamp gives a place where nothing is in its way. The game counts blocks along the axes, up to the block in front
// of a face, and smooth lighting takes the average with the blocks beside that.
float levelOf(float emission, vec3 lightToFrag, vec3 normal) {
    vec3 way = lightToFrag + normal * 0.5;
    way = sqrt(way * way + 0.25 * (1.0 - abs(normal)));
    return emission - way.x - way.y - way.z;
}

// Whether it makes a difference if a lamp gets there, or a brighter one does already. Lamps are often as bright as each other here, as
// none gives more than the game has, and packing rounds the one that is there by up to this much.
const float ROUNDING = 0.0005;

bool canCount(LampShade shade, float level) {
    return brightnessOfLevel(shade, level) > pairOf(shade.openAndReached).y + ROUNDING;
}

// light is what the lamp adds without its shadow, share how much of its shadows to draw
void countLamp(inout LampShade shade, float level, float light, float reached, float shadow, float share) {
    float brightness = brightnessOfLevel(shade, level);
    shade.brightest = max(shade.brightest, level);
    shade.openAndReached = keepPair(max(pairOf(shade.openAndReached), vec2(brightness, brightness * mix(1.0, reached, share))));
    shade.added += light;
    shade.reaching += light * shadow;
}

float lightmapBrightness(vec2 lightCoord) {
    return dot(textureLod(u_LightTex, (clamp(lightCoord, 0.0, 240.0) + 8.0) / 256.0, 0.0).rgb, LUMINANCE);
}

// The part that is left of the colour on screen
float leftByLamps(LampShade shade, vec2 lightCoord) {
    float all = lightmapBrightness(lightCoord);
    float ofSky = min(lightmapBrightness(vec2(0.0, lightCoord.y)), all);
    float ofBlocks = all - ofSky;
    // light from something that isn't one of the lamps, such as a block that glows itself
    vec2 openAndReached = pairOf(shade.openAndReached);
    float seen = max(openAndReached.y / max(openAndReached.x, 1e-4), smoothstep(1.5, 3.5, shade.known - shade.brightest));

    // The way around something is longer, so the game's light is a bit darker behind it. That counts as a part of the shadow.
    float openLevel = clamp(shade.brightest, shade.known, shade.known + LONGEST_DETOUR);
    float open = max(lightmapBrightness(vec2(openLevel * 16.0, lightCoord.y)) - ofSky, ofBlocks) + shade.added;
    float reached = ofBlocks * seen + shade.reaching;
    float wanted = ofSky + mix(reached, open, leftInShadow());
    float onTop = mix(shade.added, shade.reaching, LightworkShadowParams.x);
    return clamp((wanted - onTop) / max(all, 1e-4), 0.0, 1.0);
}
