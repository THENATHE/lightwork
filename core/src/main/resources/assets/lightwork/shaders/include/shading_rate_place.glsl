#ifndef LIGHTWORK_SHADING_RATE_PLACE_GLSL
#define LIGHTWORK_SHADING_RATE_PLACE_GLSL

// The fragment side of shading_rate.glsl. The middle of two by two pixels can lie a little past the edge of the face, where
// the atlas has another texture and the shade of the corners is anything. This moves everything back onto the edge.

// How far to go for that, in squares of two by two pixels. Past an edge the corner on the other side has a share below 0, and how
// it changes from pixel to pixel says how far the edge is.
vec2 lightwork_way_onto_face(vec4 share) {
    vec4 alongX = dFdx(share);
    vec4 alongY = dFdy(share);
    vec4 steps = max(-share, 0.0) / max(alongX * alongX + alongY * alongY, 1.0e-9);
    return clamp(vec2(dot(steps, alongX), dot(steps, alongY)), -1.0, 1.0);
}

void lightwork_stay_on_face(inout vec2 uv, inout vec4 color, inout vec4 share, inout vec4 shade) {
#ifdef LIGHTWORK_COARSE_FACES
    if (gl_ShadingRateEXT != 0) {
        vec2 back = lightwork_way_onto_face(share);
        uv += dFdx(uv) * back.x + dFdy(uv) * back.y;
        color += dFdx(color) * back.x + dFdy(color) * back.y;
        shade += dFdx(shade) * back.x + dFdy(shade) * back.y;
        share += dFdx(share) * back.x + dFdy(share) * back.y;
    }
#endif
}

#endif
