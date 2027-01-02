#ifndef LIGHTWORK_HOOK_TURNED_SHADOW_GLSL
#define LIGHTWORK_HOOK_TURNED_SHADOW_GLSL

// Whether any hook reads the shadow of a terrain or block model surface on its side away from the light too, where
// nothing else does and lightwork_solid_shadow_visibility leaves the lookup out:
//   - the sparkle of ores and crystals (light_post/ore_glint.glsl) is caught by tilted grains on every side of the block;
//   - the rippling light under water (lightwork_apply_caustics) falls on walls whichever way they face;
//   - glint (light_post/glint.glsl) goes by the side of the block that a slanted face is nearest to.
// A new reader of surface.shadow that doesn't go by surface.facing belongs here.
bool lightwork_reads_shadow_behind(LightworkSurface surface) {
    if (surface.material == LIGHTWORK_MATERIAL_CRYSTAL || lightwork_material_is_ore(surface.material)) {
        return true;
    }
    vec3 along = abs(surface.normal);
    return max(along.x, max(along.y, along.z)) < 0.99 || lightwork_may_have_caustics(surface);
}

#endif
