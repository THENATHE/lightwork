// How bounced light goes on top of the light that a surface has already. Fills in what is dark, and leaves what is already bright.

// The most of the darkness that it fills, however much light there is. Without an end to it a shadow next to a sunlit wall got
// brighter than the ground in the sun. AmbientSampler has the same number for particles.
const float MOST_FILLED = 0.75;

// How much of its light the game leaves a face of a block, by where it looks. It is in the colour of the vertices.
float faceShade(vec3 normal) {
    vec3 share = normal * normal;
    return share.x * 0.6 + share.z * 0.8 + share.y * (normal.y > 0.0 ? 1.0 : 0.5);
}

// How fast shade loses the cool tint of the sky as light bounces into it: a quarter of it is gone with light a tenth as bright as
// white, and next to all with what open ground throws back at noon.
const float SHADE_WARMS = 3.0;

// How much of that tint is gone, from 0 to 1. Warm light on top of a cool grey looks olive.
float neutralShade(vec3 bounced) {
    return 1.0 - exp(-SHADE_WARMS * max(bounced.r, max(bounced.g, bounced.b)));
}

// The shade is what else darkens the surface, from faceShade or 1. A wall that looks away from the sun is dark because of it
// and not because of its light, and would get next to nothing of what bounces off the ground in front of it.
vec3 bounceFill(vec3 bounced, vec3 light, float shade) {
    float brightest = max(bounced.r, max(bounced.g, bounced.b));

    if (brightest <= 0.0) {
        return vec3(0.0);
    }

    // the same for all channels, or warm light would turn green. By how bright the light looks, as the blue of shade is not much
    // darker than the blue of sunlight and would leave no room for anything.
    float darkness = max(1.0 - dot(light, vec3(0.299, 0.587, 0.114)) * shade, 0.0);
    // no part of a wall that looks away from the sun is in the sun, so it has nothing beside it to outshine
    float most = mix(1.0, MOST_FILLED, shade);
    float filled = most * (1.0 - exp(-brightest / most));
    return bounced * (filled / brightest * darkness);
}
