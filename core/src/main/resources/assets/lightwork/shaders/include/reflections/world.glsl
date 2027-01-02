#ifndef LIGHTWORK_REFLECTIONS_WORLD_GLSL
#define LIGHTWORK_REFLECTIONS_WORLD_GLSL

// What a mirror shows with the kinds of reflections other than Current (docs/ARCHITECTURE.md, "Reflections").
// Only in the pipelines ReflectionVariants makes, which define LIGHTWORK_REFLECTIONS.

#include <lightwork:reflections/screen_trace.glsl>
#include <lightwork:reflections/sky.glsl>
#ifdef LIGHTWORK_REFLECTIONS_TRACED
#include <lightwork:lighting.glsl>
#include <lightwork:traced_reflections.glsl>
#endif

const float LIGHTWORK_FARTHEST_REFLECTION = 2048.0;

// What ice and puddles want to have mirrored in them. They only say so, and lightwork_mirrors (hooks/mirrors.glsl) does it for them and
// everything else that is smooth: looking for a reflection is a lot of code, and the driver compiles all of it again for each
// place it is called from.
struct LightworkMirror {
    vec3 direction;
    float reflectance;
    vec4 crest; // of a ring where a drop fell into a puddle: rgb what it adds, a how much of it there is
};
LightworkMirror lightwork_asked_mirror = LightworkMirror(vec3(0.0, 1.0, 0.0), 0.0, vec4(0.0));

// How much of a mirror's light comes back from the surface instead of going in, by how flat the view meets it.
float lightwork_fresnel(float facing, float straightOn) {
    return straightOn + (1.0 - straightOn) * pow(1.0 - clamp(facing, 0.0, 1.0), 5.0);
}

// The world in a mirror at a camera-relative position. skyShade is what lightwork_mirror_shade says of the sky (rgb)
// and the sun (a), skyVisibility how open the surface is to the sky, traced how much of what is found to show.
//
// One answer for each stretch of the way, never two. Where there are rays, a ray answers for as far as it went,
// with the colour it worked out: the screen is neither asked what is on that stretch nor for another colour of
// what the ray met. The two differ (the screen has the fog, the lamps and the mobs, the ray a plainer light), and
// with both in one mirror the picture of the screen sat in the ray's in patches that ended wherever something
// left the view. The screen is asked from where the ray stopped, and for all of the way where there is no ray:
// with Screen-space, outside the box the rays' scene has, and on surfaces that send none.
vec3 lightwork_reflected_world(vec3 position, vec3 normal, vec3 direction, vec4 skyShade, float skyVisibility, float traced, int steps) {
    // Off the surface, or it would find itself.
    vec3 origin = position + normal * (0.01 + 0.001 * length(position));
    vec4 found = vec4(0.0);
    vec4 onScreen = vec4(0.0);
    vec4 behind = vec4(0.0);
    // The stretch of the way that is the screen's to answer for.
    float screenFrom = 0.0;
    float screenTo = LIGHTWORK_FARTHEST_REFLECTION;
#ifdef LIGHTWORK_REFLECTIONS_TRACED
    if (traced > 0.0 && hasReflectionRays()) {
        float travelled = 0.0;
        behind = reflectionFromRay(origin, direction, travelled);
        if (behind.a >= 1.0) {
            screenTo = 0.0;
        } else if (behind.a > 0.0) {
            // Near the end of its reach a ray's answer fades out, and the screen's of the same place takes over.
            screenFrom = max(travelled - 0.5, 0.0);
        } else {
            screenFrom = travelled;
        }
        behind.a *= traced;
    }
    found = behind;
#endif
    if (traced > 0.0 && screenTo > screenFrom && lightwork_can_mirror_screen()) {
        vec4 seen = lightwork_screen_trace(origin + direction * screenFrom, direction, screenTo - screenFrom, steps);
        seen.a *= traced;
        float share = seen.a + behind.a * (1.0 - seen.a);
        found = vec4((seen.rgb * seen.a + behind.rgb * behind.a * (1.0 - seen.a)) / max(share, 1.0e-4), share);
    }
    if (found.a >= 1.0) {
        return found.rgb;
    }
    if (traced > 0.0 && skyVisibility > 0.0 && lightwork_can_mirror_screen()) {
        onScreen = lightwork_screen_sky(direction);
    }
    vec3 sky = lightwork_reflected_sky(position, direction) * skyShade.rgb + lightwork_reflected_sun(direction) * skyShade.a;
    // The sun is in the picture of the sky already, so shade on the surface can only dim the whole of it.
    sky = mix(sky, onScreen.rgb * skyShade.rgb, onScreen.a);
    return mix(sky * skyVisibility, found.rgb, found.a);
}

int lightwork_mirror_steps() {
    return LightworkReflectionFlags.y;
}

#endif
