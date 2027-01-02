#version 330
#extension GL_ARB_separate_shader_objects : require

// The finished picture on its way out of half floats. Its values are display-encoded like the game's
// own, except that light may pass 1. For the screen it becomes HDR10's signal: BT.2020 primaries and the
// ST 2084 (PQ) curve, with 1 at the paper white and highlights levelling off towards the peak. For
// screenshots it stays as it is, with anything brighter than white brought down to it in its own hue.
// The arithmetic is HdrLevels'; change both together.

uniform sampler2D PictureSampler;

layout(push_constant) uniform HdrEncode {
    float PaperWhite;   // nits
    float Peak;         // nits
    float Knee;         // share of the way from white to the peak that keeps its brightness
    float Signal;       // 1 for the screen's HDR10 signal, 0 for an ordinary picture
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Linear Rec. 709 to linear BT.2020, column-major.
const mat3 TO_BT2020 = mat3(
    0.627404, 0.069097, 0.016391,
    0.329283, 0.919540, 0.088013,
    0.043313, 0.011362, 0.895595);

// Screens decode the game's colours with a plain 2.2 power, and so do compositors that show them
// beside HDR: with it, menus look the same with HDR on and off.
const float SCREEN_GAMMA = 2.2;

vec3 pq(vec3 nits) {
    const float M1 = 2610.0 / 16384.0;
    const float M2 = 2523.0 / 4096.0 * 128.0;
    const float C1 = 3424.0 / 4096.0;
    const float C2 = 2413.0 / 4096.0 * 32.0;
    const float C3 = 2392.0 / 4096.0 * 32.0;
    vec3 part = pow(max(nits, vec3(0.0)) / 10000.0, vec3(M1));
    return pow((C1 + C2 * part) / (1.0 + C3 * part), vec3(M2));
}

float rollOff(float nits) {
    float knee = PaperWhite + (Peak - PaperWhite) * Knee;
    if (nits <= knee) {
        return nits;
    }
    float room = max(Peak - knee, 1.0e-3);
    float over = (nits - knee) / room;
    return knee + room * over / (1.0 + over);
}

float dither(vec2 pixel) {
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715)))) - 0.5;
}

void main() {
    vec3 picture = texture(PictureSampler, texCoord).rgb;
    // Half floats can hold what 8 bits never could: a colour below black, or no number at all.
    picture = mix(clamp(picture, vec3(0.0), vec3(64.0)), vec3(0.0), isnan(picture));
    float brightest = max(picture.r, max(picture.g, picture.b));
    if (Signal < 0.5) {
        fragColor = vec4(picture / max(brightest, 1.0), 1.0);
        return;
    }
    vec3 nits = pow(picture, vec3(SCREEN_GAMMA)) * PaperWhite;
    float brightestNits = max(nits.r, max(nits.g, nits.b));
    if (brightestNits > PaperWhite) {
        nits *= rollOff(brightestNits) / brightestNits;
    }
    vec3 signal = pq(TO_BT2020 * nits);
    fragColor = vec4(signal + dither(gl_FragCoord.xy) / 1023.0, 1.0);
}
