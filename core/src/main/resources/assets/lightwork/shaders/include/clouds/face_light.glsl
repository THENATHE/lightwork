#ifndef LIGHTWORK_CLOUDS_FACE_LIGHT_GLSL
#define LIGHTWORK_CLOUDS_FACE_LIGHT_GLSL

// The light on a face of the Layered clouds, for the faces themselves (clouds/layered.vsh) and for the inside of a cloud
// close over its underside, which has to look like it (near_clouds.glsl).

#include <lightwork:frame.glsl>

const int DOWN = 0;
const int UP = 1;

const vec3 NORMALS[6] = vec3[](
    vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, -1.0),
    vec3(0.0, 0.0, 1.0), vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0)
);

// Fancy's fixed shade by side (bottoms darkest, north and south a little darker than west and
// east), which is what makes the boxes read as boxes.
const float SIDE_SHADE[6] = float[](0.72, 1.0, 0.84, 0.84, 0.92, 0.92);

// The light on one face, flat over the whole face. Tops take the sun's colour and the sides
// toward the sun a little more of it; undersides the cool shade of the sky. A low sun warms what
// faces it, the undersides included once it has sunk under them, which is the warm rim a sunset
// gives each cloud. Under a tall or stormy cloud the lower faces sink into its shade.
vec3 faceLight(int side, float stepsOver, float storm) {
    vec3 normal = NORMALS[side];
    float daylight = LightworkSunColor.a;
    float sunFacing = max(dot(normal, LightworkSunDirection.xyz), 0.0);
    vec3 sunlit = mix(vec3(1.0), LightworkSunColor.rgb, 0.55);
    vec3 skyShade = mix(vec3(0.74, 0.78, 0.86), LightworkHazeColor.rgb * 1.1, 0.35);
    float lit = side == UP ? 1.0 : (side == DOWN ? 0.3 : 0.72);
    vec3 light = mix(skyShade, sunlit, lit) * SIDE_SHADE[side];
    light *= mix(0.94, 1.06, sunFacing);
    // The sunset's warmth: strongest as the sun nears the horizon, on whatever faces it.
    float lowSun = 1.0 - smoothstep(0.05, 0.45, abs(LightworkSunDirection.w));
    light += LightworkSunGlow.rgb * (0.35 + 0.65 * lowSun) * sunFacing * (1.0 - daylight * 0.55) * 1.8;
    float under = side == UP ? 0.2 : (side == DOWN ? 1.0 : 0.45);
    float mass = smoothstep(0.0, 22.0, stepsOver) * under * 0.36;
    // A storm's tops stay sunlit from above; its sides and base darken.
    float stormy = storm * (side == UP ? 0.06 : mix(0.18, 0.6, under));
    vec3 stormTint = mix(vec3(1.0), vec3(0.85, 0.89, 0.97), storm);
    return light * stormTint * (1.0 - min(mass + stormy, 0.8));
}

#endif
