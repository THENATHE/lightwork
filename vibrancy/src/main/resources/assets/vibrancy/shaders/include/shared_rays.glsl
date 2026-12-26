#ifndef VIBRANCY_SHARED_RAYS_GLSL
#define VIBRANCY_SHARED_RAYS_GLSL

// Lets the four pixels of every 2x2 square share their rays: each sends its own from another place and takes the average of
// all four, which gives the edges of shadows steps in between for one ray a pixel. No pass or texture is needed for it, as a
// shader can read what its neighbours in the square have worked out, and nothing is kept from one frame to the next. It is how
// Soften shadow edges and Softer with distance are done where rays find the shadows.

// Set by startSharing for whoever asks about a shadow, and for averageOfSquare. ontoFace is the way from where the pixel asks
// to where its rays start, and partOfSquare how much its answer counts.
vec3 ontoFace = vec3(0.0);
float partOfSquare = 1.0;
bool hasAnswer = false;

const float HALF_TEXEL = 0.5 / 16.0;
// no texel is wider than this, in blocks: the derivatives that say how wide one is lose their meaning on faces seen edge on
const float WIDEST_TEXEL = 0.125;
// Where the four go around a place, at most 1 away from it. Evenly spread both ways, so that an edge along either gets all
// four steps.
const vec2 AROUND_PLACE[4] = vec2[](vec2(0.75, 0.25), vec2(-0.25, 0.75), vec2(-0.75, -0.25), vec2(0.25, -0.75));
// how far that is in texels: a blur of three quarters of a texel to each side, about what Soften shadow edges is on a map
const float BLUR_REACH = 1.0;

// The number of a pixel in its square
int numberInSquare() {
    ivec2 pixel = ivec2(gl_FragCoord.xy) & 1;
    return pixel.x + pixel.y * 2;
}

// Has to be called by all four, so before any return. place is where the pixel asks about its shadow, in blocks, half a block
// behind the surface. texel is where the pixel is in its texture, counted in texels, and alongU and alongV how far one of
// those is on the surface each way.
//
// With isBlurred the rays of the four start apart. Around the place that is asked about, which blurs by most of a texel what
// would be there: the shadow of a whole texel where those are locked, in steps then. Or with overTexels at the centres of the
// four texels around the pixel, each counting by how close it is, which is a smooth blur over shadows that are locked to texels.
//
// Where a face ends, some pixels of a square lie past its edge and are only there for the others, and a start beside the
// pixel can be past it as well. Either can be inside of the wall next to the face, so rays start no further than its edge.
void startSharing(vec3 place, vec3 normal, vec2 texel, vec3 alongU, vec3 alongV, bool isBlurred, bool overTexels) {
    ivec2 lane = ivec2(gl_FragCoord.xy) & 1;
    vec2 other = vec2(1 - lane * 2);
    float isOnFace = gl_HelperInvocation ? 0.0 : 1.0;
    bool isBesideOnFace = isOnFace + dFdxFine(isOnFace) * other.x > 0.5;
    bool isAboveOnFace = isOnFace + dFdyFine(isOnFace) * other.y > 0.5;
    vec3 beside = place + dFdxFine(place) * other.x;
    vec3 above = place + dFdyFine(place) * other.y;
    vec3 across = beside + dFdyFine(beside) * other.y;

    vec2 steps = vec2(0.0);
    partOfSquare = 1.0;

    if (isBlurred && overTexels) {
        // Of the two texels to each side, the pixels of a column go to the one with an even number and those of the next
        // to the odd one. So both are asked about wherever the square is, and it is never left with the far ones alone.
        vec2 lower = floor(texel - 0.5);
        vec2 between = texel - 0.5 - lower;
        vec2 isUpper = abs(mod(lower, 2.0) - vec2(lane));
        vec2 parts = mix(1.0 - between, between, isUpper);
        steps = isUpper - between;
        partOfSquare = parts.x * parts.y;
    } else if (isBlurred) {
        steps = AROUND_PLACE[lane.x + lane.y * 2] * BLUR_REACH;
    }

    if (isOnFace < 0.5 || isBlurred) {
        vec3 block = floor(isOnFace > 0.5 ? place : isBesideOnFace ? beside : isAboveOnFace ? above : across);
        vec3 move = alongU * steps.x + alongV * steps.y;
        move /= max(1.0, length(move) / (WIDEST_TEXEL * 1.5));
        vec3 shift = clamp(place + move, block + HALF_TEXEL, block + 1.0 - HALF_TEXEL) - place;
        ontoFace = shift - normal * dot(shift, normal);
    }
}

// Has to be called by all four as well. Those that didn't ask how much light gets there don't count.
vec3 averageOfSquare(vec3 value) {
    vec2 other = vec2(1 - (ivec2(gl_FragCoord.xy) & 1) * 2);
    vec4 own = hasAnswer ? vec4(value, 1.0) * partOfSquare : vec4(0.0);
    vec4 both = 2.0 * own + dFdxFine(own) * other.x;
    vec4 sum = 2.0 * both + dFdyFine(both) * other.y;
    // with nothing but answers that hardly count, the pixel's own is the best there is
    return hasAnswer && sum.a > 1e-3 ? clamp(sum.rgb / sum.a, 0.0, 1.0) : value;
}

#endif
