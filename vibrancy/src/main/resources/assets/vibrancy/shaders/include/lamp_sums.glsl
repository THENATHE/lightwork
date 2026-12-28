// What is known of all lamps together once they are added up, see lamps_together_surface.glsl.

// How much of a lamp is seen from somewhere. Hardware rays find stained glass on the way as well, which colours what is seen.
#ifdef RAY_QUERY
#define SEEN vec3
#else
#define SEEN float
#endif

float brightest(vec3 color) {
    return max(color.r, max(color.g, color.b));
}

float brightest(float seen) {
    return seen;
}

// The one lamp whose shine is drawn: its number, and what its shadow leaves of it. The two share a register where they can.
struct Shining {
    uint lamp;
#ifdef RAY_QUERY
    uint seen;
#endif
};

#ifdef RAY_QUERY
Shining shiningOf(int index, vec3 seen) {
    return Shining(uint(index), packUnorm4x8(vec4(seen, 0.0)));
}

int numberOf(Shining shining) {
    return int(shining.lamp);
}

vec3 seenOf(Shining shining) {
    return unpackUnorm4x8(shining.seen).rgb;
}
#else
Shining shiningOf(int index, float seen) {
    return Shining(uint(index) | uint(seen * 255.0 + 0.5) << 24);
}

int numberOf(Shining shining) {
    return int(shining.lamp & 0xFFFFFFu);
}

float seenOf(Shining shining) {
    return float(shining.lamp >> 24) / 255.0;
}
#endif

// What is kept from one lamp to the next: two numbers, or a vector and one more. A shader that sends rays has little room for that and
// so has the one for mobs, which runs for twice as many pixels at once if it keeps less. There two numbers share a register. Land that
// reads the answers of the rays needs the most when the lamps are done, and water has room to spare, so for those it would only be more
// to do for each lamp.
#ifdef KEEPS_PLAIN
#define KEPT_PAIR vec2
#define KEPT_VECTOR vec4

vec2 keepPair(vec2 pair) {
    return pair;
}

vec2 pairOf(vec2 kept) {
    return kept;
}

vec4 keepVector(vec3 vector, float more) {
    return vec4(vector, more);
}

vec3 vectorOf(vec4 kept) {
    return kept.xyz;
}

float moreOf(vec4 kept) {
    return kept.w;
}
#else
#define KEPT_PAIR uint
#define KEPT_VECTOR uvec2

uint keepPair(vec2 pair) {
    return packHalf2x16(pair);
}

vec2 pairOf(uint kept) {
    return unpackHalf2x16(kept);
}

uvec2 keepVector(vec3 vector, float more) {
    return uvec2(packHalf2x16(vector.xy), packHalf2x16(vec2(vector.z, more)));
}

vec3 vectorOf(uvec2 kept) {
    return vec3(unpackHalf2x16(kept.x), unpackHalf2x16(kept.y).x);
}

float moreOf(uvec2 kept) {
    return unpackHalf2x16(kept.y).y;
}
#endif

// A direction in one register: on the eight sides of an octahedron, unfolded into a square
uint packDirection(vec3 way) {
    way /= abs(way.x) + abs(way.y) + abs(way.z);
    vec2 folded = (1.0 - abs(way.zx)) * mix(vec2(-1.0), vec2(1.0), greaterThanEqual(way.xz, vec2(0.0)));
    return packSnorm2x16(way.y >= 0.0 ? way.xz : folded);
}

vec3 unpackDirection(uint kept) {
    vec2 place = unpackSnorm2x16(kept);
    vec3 way = vec3(place.x, 1.0 - abs(place.x) - abs(place.y), place.y);
    float under = max(-way.y, 0.0);
    way.xz -= under * mix(vec2(-1.0), vec2(1.0), greaterThanEqual(place, vec2(0.0)));
    return normalize(way);
}

struct LampSums {
    vec3 light; // of all lamps, with the cosine of each
    // how bright they are without that, and how well the reflection of the shining one is seen. 
    KEPT_PAIR reachAndMirrored;
#ifdef LAMP_RELIEF
    KEPT_VECTOR wayAndStrongest; // towards the lamps, longer for those that are brighter, and the reach of the brightest one
    // The way once more for what comes from each of the four sides. A joint between torches has a dark side for each of them, but
    // none for the middle of them all. All of these are many numbers for a loop that has little room, so they are packed as well.
    uvec3 acrossFrom; // left and right
    uvec3 alongFrom; // below and above
#endif
    Shining shining;
};

#ifdef LAMP_RELIEF
float reachOf(LampSums lamps) {
    return pairOf(lamps.reachAndMirrored).x;
}

float strongestOf(LampSums lamps) {
    return moreOf(lamps.wayAndStrongest);
}
#endif

LampSums noLampSums() {
    LampSums lamps;
    lamps.light = vec3(0.0);
    lamps.reachAndMirrored = keepPair(vec2(0.0));
#ifdef LAMP_RELIEF
    lamps.wayAndStrongest = keepVector(vec3(0.0), 0.0);
    lamps.acrossFrom = uvec3(0u);
    lamps.alongFrom = uvec3(0u);
#endif
    lamps.shining = shiningOf(0, SEEN(0.0));
    return lamps;
}

// how much wider than a point a reflection is taken to be, as 1 less the cosine of the angle
const float MIRROR_WIDTH = 0.04;

#ifdef LAMP_RELIEF
// A direction along a face as seen from in front of it, whichever way is up there
vec2 alongFace(vec3 normal, vec3 way) {
    vec3 facing = abs(normal);
    return facing.y > 0.5 ? way.xz : facing.x > 0.5 ? way.zy : way.xy;
}

// The sums of two sides across from each other, of which it is added to one
uvec3 addToSide(uvec3 sums, vec3 way, bool isSecond) {
    vec2 toSides = isSecond ? vec2(0.0, 1.0) : vec2(1.0, 0.0);
    return uvec3(packHalf2x16(unpackHalf2x16(sums.x) + way.x * toSides),
            packHalf2x16(unpackHalf2x16(sums.y) + way.y * toSides),
            packHalf2x16(unpackHalf2x16(sums.z) + way.z * toSides));
}

vec3 wayFromSide(uvec3 sums, bool isSecond) {
    vec2 x = unpackHalf2x16(sums.x);
    vec2 y = unpackHalf2x16(sums.y);
    vec2 z = unpackHalf2x16(sums.z);
    return isSecond ? vec3(x.y, y.y, z.y) : vec3(x.x, y.x, z.x);
}
#endif

// arriving is what gets to the surface of a lamp's colour, and mirror the way in which the surface shows a reflection
void addLamp(inout LampSums lamps, int index, SEEN seen, vec3 arriving, vec3 toLight, float diffuse, vec3 normal, vec3 mirror) {
    float reach = brightest(arriving);
    lamps.light += arriving * diffuse;

#ifdef LAMP_RELIEF
    lamps.wayAndStrongest = keepVector(vectorOf(lamps.wayAndStrongest) + toLight * reach, max(strongestOf(lamps), reach));
    // A lamp counts for two sides beside each other, and for neither where it is right above, so nothing jumps between them.
    vec2 along = alongFace(normal, toLight);
    vec2 share = along * along * reach;
    lamps.acrossFrom = addToSide(lamps.acrossFrom, toLight * share.x, along.x > 0.0);
    lamps.alongFrom = addToSide(lamps.alongFrom, toLight * share.y, along.y > 0.0);
#endif

    // Where one lamp takes over from another both are seen as well as each other, so the shine doesn't jump there.
    float aside = 1.0 - dot(toLight, mirror) + MIRROR_WIDTH;
    float mirrored = reach * diffuse / (aside * aside);

    vec2 before = pairOf(lamps.reachAndMirrored);

    if (mirrored > before.y) {
        lamps.shining = shiningOf(index, seen);
    }

    lamps.reachAndMirrored = keepPair(vec2(before.x + reach, max(before.y, mirrored)));
}
