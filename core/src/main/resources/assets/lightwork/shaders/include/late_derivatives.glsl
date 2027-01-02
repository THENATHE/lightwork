#ifndef LIGHTWORK_LATE_DERIVATIVES_GLSL
#define LIGHTWORK_LATE_DERIVATIVES_GLSL

// How a position or a texture coordinate changes from this pixel to the one beside it and the one below, for code far
// down a long shader. The compiler makes one call of two equal ones and keeps the answer in registers from the first to
// the last, which for the land was ten of them through nearly the whole shader, for a branch that few pixels take. What
// changes by a power of two more is the same number once it is divided again, bit for bit, but isn't the same call.
// Every place that asks passes a power of two of its own. Fragment shaders only, and from uniform control flow.
vec2 lightwork_late_dx(vec2 value, float own) {
    return dFdx(value * own) / own;
}

vec2 lightwork_late_dy(vec2 value, float own) {
    return dFdy(value * own) / own;
}

vec3 lightwork_late_dx(vec3 value, float own) {
    return dFdx(value * own) / own;
}

vec3 lightwork_late_dy(vec3 value, float own) {
    return dFdy(value * own) / own;
}

#endif
