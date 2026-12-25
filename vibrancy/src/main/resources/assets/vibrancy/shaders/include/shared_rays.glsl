// Lets the four pixels of every 2x2 square share their rays: each sends its own to another part of the lamp and takes the
// average of all four. So one ray for each pixel gives the edges of shadows four steps. No pass or texture is needed for it,
// as a shader can read what its neighbours in the square have worked out, and nothing is kept from one frame to the next.

// The number of a pixel in its square
int numberInSquare() {
    ivec2 pixel = ivec2(gl_FragCoord.xy) & 1;
    return pixel.x + pixel.y * 2;
}

// Set by startSharing and terrainShadow for sharedWithSquare
vec3 ontoFace = vec3(0.0);
bool hasAnswer = false;

const float HALF_TEXEL = 0.5 / 16.0;

// Where a face ends, some pixels of a square lie past its edge and are only there for the others. Their place can be inside of
// the wall next to it, so their rays start at the edge instead. Has to be called by all four, so before any return. place is
// where the pixel is, in blocks, half a block behind the surface.
void startSharing(vec3 place, vec3 normal) {
    vec2 other = vec2(1 - (ivec2(gl_FragCoord.xy) & 1) * 2);
    float isOnFace = gl_HelperInvocation ? 0.0 : 1.0;
    bool isBesideOnFace = isOnFace + dFdxFine(isOnFace) * other.x > 0.5;
    bool isAboveOnFace = isOnFace + dFdyFine(isOnFace) * other.y > 0.5;
    vec3 beside = place + dFdxFine(place) * other.x;
    vec3 above = place + dFdyFine(place) * other.y;
    vec3 across = beside + dFdyFine(beside) * other.y;

    if (isOnFace < 0.5) {
        vec3 block = floor(isBesideOnFace ? beside : isAboveOnFace ? above : across);
        vec3 shift = clamp(place, block + HALF_TEXEL, block + 1.0 - HALF_TEXEL) - place;
        ontoFace = shift - normal * dot(shift, normal);
    }
}

// Has to be called by all four as well. Those that didn't ask how much light gets there don't count.
vec3 averageOfSquare(vec3 value) {
    vec2 other = vec2(1 - (ivec2(gl_FragCoord.xy) & 1) * 2);
    vec4 own = hasAnswer ? vec4(value, 1.0) : vec4(0.0);
    vec4 both = 2.0 * own + dFdxFine(own) * other.x;
    vec4 sum = 2.0 * both + dFdyFine(both) * other.y;
    return hasAnswer ? clamp(sum.rgb / sum.a, 0.0, 1.0) : value;
}
