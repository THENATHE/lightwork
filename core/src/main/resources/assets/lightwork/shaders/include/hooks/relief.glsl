#ifndef LIGHTWORK_HOOK_RELIEF_GLSL
#define LIGHTWORK_HOOK_RELIEF_GLSL

// The lighting module's depth of textures (Surface relief: Deep) on near terrain. Like the ambient hook, only
// variants that the lighting module makes of Sodium's pipelines have it (LIGHTWORK_RELIEF_HOOK, its AmbientTerrain),
// and in every other pipeline these functions do nothing and declare nothing.
//
// It changes which texel of the block's texture a pixel shows and how much light gets into the
// hollows. Everything else (materials, snow, puddles, water, fog) stays at the face of the block.
#if defined(LIGHTWORK_RELIEF_HOOK) && !defined(OIT_ALPHA_ONLY) && !defined(OIT_ACCUMULATE)
#include <lightwork:relief.glsl>

Relief lightwork_relief;
#define LIGHTWORK_RELIEF
#endif

// What the relief does to the sun's or moon's light, both halves of one number, as it is kept until after the sun's ray: how much
// of it gets through, and how much more of its direction the side that is seen has than the face, 0 for the face itself.
const uint LIGHTWORK_RELIEF_NONE = 0x00003C00u; // packHalf2x16(vec2(1.0, 0.0))
uint lightwork_reliefToLight = LIGHTWORK_RELIEF_NONE;

float lightwork_relief_shadow() {
    return unpackHalf2x16(lightwork_reliefToLight).x;
}

float lightwork_relief_lean() {
    return unpackHalf2x16(lightwork_reliefToLight).y;
}

// Right after the texture is read: shows the texel that is seen instead. Call from uniform control
// flow. tint is what the texture's colour was multiplied by.
void lightwork_relief_surface(inout vec4 color, sampler2D atlas, vec2 uv, vec4 tint, vec3 cameraRelative, vec3 normal) {
#ifdef LIGHTWORK_RELIEF
    vec2 alongX = dFdx(uv);
    vec2 alongY = dFdy(uv);
    lightwork_relief = findRelief(uv, alongX, alongY, cameraRelative, dFdx(cameraRelative), dFdy(cameraRelative), normal);
    showRelief(color, lightwork_relief, atlas, uv, alongX, alongY, tint, normal);
#endif
}

// Works out what the two above return. Right after the hook above and not where they are needed: the walk to the light takes all
// that is known of the relief, and kept until after the sun's ray that would be some twenty registers more for every pixel.
void lightwork_relief_to_light(vec3 normal, vec3 toLight) {
#ifdef LIGHTWORK_RELIEF
    float lean = lightwork_relief.isSide ? dot(lightwork_relief.normal - normal, toLight) : 0.0;
    lightwork_reliefToLight = packHalf2x16(vec2(reliefShadow(lightwork_relief, normal, toLight), lean));
#endif
}

// After leaves and snow were laid on the block, which fill its hollows: before is the colour without them.
void lightwork_relief_covered(vec3 before, vec3 after) {
#ifdef LIGHTWORK_RELIEF
    if (lightwork_is_covered(before, after)) {
        flatten(lightwork_relief);
        lightwork_reliefToLight = LIGHTWORK_RELIEF_NONE;
    }
#endif
}

// Leaves out what is looked through: a groove that goes around the edge of its block. After leaves and snow, which fill those.
void lightwork_relief_leave_open() {
#if defined(LIGHTWORK_RELIEF) && defined(RELIEF_EDGES)
    if (lightwork_relief.isOpen) {
        discard;
    }
#endif
}

#endif
