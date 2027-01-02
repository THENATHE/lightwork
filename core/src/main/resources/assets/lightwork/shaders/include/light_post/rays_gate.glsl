#ifndef LIGHTWORK_LIGHT_POST_RAYS_GATE_GLSL
#define LIGHTWORK_LIGHT_POST_RAYS_GATE_GLSL

// Sunbeams only show where a good part of the line of sight is in shade: from none of them at the first share to all of
// them at the second. Air that is lit all the way would only add a flat haze.
const vec2 LIGHTWORK_RAYS_GATE = vec2(0.15, 0.55);

// The same in front of the sky and the clouds. A line past the edge of a hill into the sky goes from no shade at all to a lot of
// it within a few degrees, and the beams began there as if cut off. Opening it slower still takes the beams themselves away.
const vec2 LIGHTWORK_RAYS_SKY_GATE = vec2(0.0, 0.9);

// The shaded length to keep for a line of sight of this length that ends in the sky, so that the gate for land, which the
// passes that read it go by, opens for it as the sky's does. In proportion to both lengths, so it can be averaged as they are.
float lightwork_rays_shaded_before_sky(float shaded, float looked) {
    float slope = (LIGHTWORK_RAYS_GATE.y - LIGHTWORK_RAYS_GATE.x) / (LIGHTWORK_RAYS_SKY_GATE.y - LIGHTWORK_RAYS_SKY_GATE.x);
    return LIGHTWORK_RAYS_GATE.x * looked + slope * (shaded - LIGHTWORK_RAYS_SKY_GATE.x * looked);
}

#endif
