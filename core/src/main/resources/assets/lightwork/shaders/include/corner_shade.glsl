#ifndef LIGHTWORK_CORNER_SHADE_GLSL
#define LIGHTWORK_CORNER_SHADE_GLSL

// Smooth Lighting darkens the corners of blocks, and the game draws the shade in a straight line from
// one corner of a face to the next. Where two blocks meet that line has a bend, and a bend in
// brightness looks like a bright or dark streak along the seam. Here the shade eases out toward the
// edges of a face instead, so it has no slope left where the next face begins. Corners, and the middle
// between two of them, are as dark as before.
//
// Everything that multiplies by the colour of terrain's vertices has to do this, or the light it adds
// brings the bend back.
layout(location = 11) in vec4 lightwork_cornerShare; // of each corner in this place, 0 for the one that isn't in the triangle
layout(location = 12) in vec4 lightwork_cornerShade; // the brightness of each times its share

// Reads the shade at smoothstep of the place on the face, along both sides, which stays in the same
// triangle. Each factor is the share a corner has there divided by its share here, worked out so that
// nothing is divided by 0.
vec4 lightwork_ease_corner_shade(vec4 color, vec4 cornerShare, vec4 cornerShade) {
    float straight = dot(cornerShade, vec4(1.0));
    if (straight <= 0.0) {
        return color;
    }
    vec4 share = clamp(cornerShare, 0.0, 1.0);
    // The corners at the ends of the diagonal, and the one between them, which has none opposite it.
    vec4 atEnds = share * (3.0 - 2.0 * share);
    vec4 along = share.yzwx;
    vec4 across = 1.0 - share.wxyz;
    vec4 between = 3.0 * (along + across) - 2.0 * (along * along + along * across + across * across);
    vec4 factors = mix(atEnds, between, vec4(lessThanEqual(share.zwxy, vec4(0.0))));
    return vec4(color.rgb * (dot(cornerShade, factors) / straight), color.a);
}

vec4 lightwork_ease_corner_shade(vec4 color) {
    return lightwork_ease_corner_shade(color, lightwork_cornerShare, lightwork_cornerShade);
}

#endif
