// How shiny terrain is under what lies on it, from surface_shading.glsl and what surface_colour.glsl has worked out
const float COVER_ROUGHNESS = 0.85; // of snow, as in rtx/surface/snow.json, and leaves are no smoother

// Light is reflected by what lies on top
Surface coverSurface(Surface surface, bool isBuried) {
    surface.roughness = mix(surface.roughness, LITE_SHINE_WATER, lite_puddled);
    surface.tilt *= 1.0 - lite_puddled;
    return isBuried ? Surface(vec3(0.0), max(surface.roughness, COVER_ROUGHNESS), 0.0) : surface;
}
