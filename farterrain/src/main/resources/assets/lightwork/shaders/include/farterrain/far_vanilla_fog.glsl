#ifndef LIGHTWORK_FARTERRAIN_FAR_VANILLA_FOG_GLSL
#define LIGHTWORK_FARTERRAIN_FAR_VANILLA_FOG_GLSL

// Vanilla's fog on far land where Lightwork's doesn't replace it (Fog look Vanilla, under water), as
// vanilla's own terrain has it since 26.4: with Improved Fog the render distance's fade, and the
// last tenth of the environmental fog, go to the sky picture behind the pixel instead of the flat
// fog colour. With Fade into the fog off there is no render distance's fade: the far land ends
// crisp. far_land.fsh lays it over the land; the far terrain pass (far_light.glsl) takes it back
// out of the pixel, so its far shadows and ambient occlusion darken only the land under it.

#include <minecraft:fog.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:skyfog/sky_picture.glsl>

// How much of a far land pixel at position vanilla's fog takes (0 to 1), and the colour it fades
// to in behind. The distances are those of half the position, twice, for the reason lightwork_fog_length has.
float lightwork_far_vanilla_fog_share(vec3 position, out vec3 behind) {
    float environmental = linear_fog_value(fog_spherical_distance(position * 0.5) * 2.0, FogEnvironmentalStart, FogEnvironmentalEnd);
    float renderDistance = lightwork_feature(LIGHTWORK_FEATURE_FAR_LAND_CRISP) ? 0.0
        : linear_fog_value(fog_cylindrical_distance(position * 0.5) * 2.0, FogRenderDistanceStart, FogRenderDistanceEnd);
    behind = FogColor.rgb;
    if (lightwork_sky_picture_drawn()) {
        behind = mix(FogColor.rgb, lightwork_sky_picture(), max(smoothstep(0.9, 1.0, environmental), renderDistance));
    }
    return max(environmental, renderDistance) * FogColor.a;
}

vec4 lightwork_far_vanilla_fog(vec4 color, vec3 position) {
    vec3 behind;
    float share = lightwork_far_vanilla_fog_share(position, behind);
    return vec4(mix(color.rgb, behind, share), color.a);
}

#endif
