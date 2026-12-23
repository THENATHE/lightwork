#ifndef LITELIGHTS_LIGHTING_GLSL
#define LITELIGHTS_LIGHTING_GLSL

#include <litelights:frame.glsl>
#include <litelights:lightmap.glsl>

// The LiteLights light model. It always starts from vanilla's lightmap, so whatever the light
// engine produced (ScalableLux, LambDynamicLights' held light, night vision, the Nether's ambient)
// comes through unchanged; shadows only lower the sky-light part of the lightmap coordinate.
//
// lightCoord is vanilla's UV2 attribute as floats (0..240 for each of block and sky light).

// How much the surface faces the light that casts shadows, softened so faces almost edge-on to
// the sun don't flicker between lit and unlit.
float lite_light_facing(vec3 normal) {
    return smoothstep(-0.05, 0.3, dot(normal, LiteShadowLightDirection.xyz));
}

// What a caster leaves of the light of a surface that faces the sun, by how much of the sun it takes
// away (0 none, 1 all of it): the same step from light to shadow in every lighting mode. In Relit
// (Enhanced) the shadow takes the sky's colour as well.
vec3 lite_shadow_share(float missing) {
    float strength = LiteShadowParams.x * LiteShadowFade.y;
    float left = 1.0 - LiteShadowParams.y * strength * missing;
    if (!lite_feature(LITE_FEATURE_ENHANCED_SHADOWS)) {
        return vec3(left);
    }
    vec3 sunlit = LiteSunColor.rgb * (1.0 + 0.1 * strength);
    vec3 tint = mix(sunlit, LiteAmbientColor.rgb, missing);
    return left * mix(vec3(1.0), tint, strength) / mix(vec3(1.0), sunlit, strength);
}

// The light a Realtime sun adds to a surface, to be put on top of what the surface looks like
// already: result = light + shaded * (1 - light), so that pale blocks keep their texture.
//
// light is what it adds where the sun reaches, the surface's own colour included, and unshaded what
// lite_world_light made of the surface before its shadow. Both lose the same share in a shadow, which
// is what makes one there as dark as in the modes that add nothing.
vec3 lite_realtime_sunlight(vec3 light, vec3 unshaded, float missing) {
    vec3 share = lite_shadow_share(missing);
    vec3 ground = min(unshaded, vec3(0.95));
    return light * share * (1.0 - ground) / (1.0 - share * ground);
}

// The same for surfaces that no pass of the Realtime sun draws again, such as far land: albedo is the
// surface without any light, color what lite_world_light made of it.
vec3 lite_add_realtime_sun(vec3 color, vec3 albedo, vec3 normal, float skyLight, float visibility, float facing) {
    if (LiteRealtimeSun.w <= 0.0 || !lite_world_pass()) {
        return color;
    }
    float missing = (1.0 - visibility) * facing;
    vec3 light = albedo * LiteRealtimeSun.rgb * (max(dot(normal, LiteShadowLightDirection.xyz), 0.0) * clamp(skyLight / 240.0, 0.0, 1.0));
    vec3 added = lite_realtime_sunlight(light, color / lite_shadow_share(missing), missing);
    return color + added * (1.0 - min(color, vec3(1.0)));
}

// What Enhanced adds to a sunlit surface, on top of the lightmap: the share of the sky's light by which left is above 1. It
// goes by the light that the sky gives where there is no lamp. Next to one the lightmap has little of it left, as the two
// don't add up there, and sunlit ground would get darker with every lamp put on it.
vec3 lite_sun_gain(sampler2D lightmap, vec2 lightCoord, vec3 skyShare, vec3 left) {
    vec3 gain = max(left - 1.0, vec3(0.0));
    if (lightCoord.x > 0.0 && max(gain.r, max(gain.g, gain.b)) > 0.0) {
        vec3 dark = lite_sample_lightmap(lightmap, vec2(0.0)).rgb;
        skyShare = max(lite_sample_lightmap(lightmap, vec2(0.0, lightCoord.y)).rgb - dark, vec3(0.0));
    }
    return skyShare * gain;
}

// The lightmap colour for a world surface. visibility is the shadow lookup (1 lit, 0 shadowed);
// facing is lite_light_facing (or 1 for thin foliage, which lets light through).
//
// The lightmap colour is split into what block light alone gives and what the sky adds on top.
// Shadows only take away part of the sky's share, so torches, lava and held lights keep their full
// strength inside shadows.
//
// Normal mode only adds shadows: a surface that faces the light loses part of its sky light where a
// caster blocks it, and surfaces turned away keep vanilla's own face shading untouched.
// Enhanced mode relights: surfaces turned away from the light also lose some sky light, lit
// surfaces gain a little and take the sun's colour, unlit ones the cooler sky colour.
//
// blockGain multiplies the block light's share before any of that (hooks/ambient.glsl: Smooth
// vanilla light is stronger near lamps than the lightmap has it); 1 leaves it.
vec4 lite_world_light(sampler2D lightmap, vec2 lightCoord, float visibility, float facing, float blockGain) {
    vec4 full = lite_sample_lightmap(lightmap, lightCoord, blockGain);
    if (lite_feature(LITE_FEATURE_DEBUG_SHADOWS)) {
        // Red: shadow lookup (1 lit), green: light facing, blue: sky light level.
        return vec4(visibility, facing, lightCoord.y / 240.0, 1.0) * 4.0;
    }
    float strength = LiteShadowParams.x * LiteShadowFade.y;
    if (!lite_world_pass() || !lite_feature(LITE_FEATURE_SHADOWS) || strength <= 0.0) {
        return full;
    }
    vec3 blockOnly = lite_sample_lightmap(lightmap, vec2(lightCoord.x, 0.0), blockGain).rgb;
    vec3 skyShare = max(full.rgb - blockOnly, vec3(0.0));
    // How much of the sky's light a full shadow takes away, worked out from the extra darkness
    // slider on the CPU (ShadowDepth): 0.46 at 0 %, up to 0.96 (nearly black in full sun) at 100 %.
    float shadowDepth = LiteShadowParams.y * strength;

    if (LiteRealtimeSun.w > 0.0) {
        // The sun's own light is added on top, which already tells lit faces from the others.
        return vec4(blockOnly + skyShare * lite_shadow_share((1.0 - visibility) * facing), full.a);
    }

    if (!lite_feature(LITE_FEATURE_ENHANCED_SHADOWS)) {
        float missing = (1.0 - visibility) * facing;
        return vec4(blockOnly + skyShare * (1.0 - shadowDepth * missing), full.a);
    }

    // Faces turned away from the light are already darkened by vanilla's face shading, so they lose
    // only about half as much as a lit face that a caster blocks.
    float missing = clamp((1.0 - visibility) * facing + (1.0 - facing) * 0.55, 0.0, 1.0);
    float direct = 1.0 - missing;
    // The colour follows the light more strictly than the brightness does: as the sun gets low,
    // faces turned away from it are lit by the sky alone, so they take the sky's cool colour
    // instead of half the sun's orange (orange on a dim face reads as brown). With the sun high
    // this is the same mix as before.
    float lowSun = 1.0 - smoothstep(0.12, 0.45, LiteShadowLightDirection.y);
    float sunColourShare = clamp(1.0 - (1.0 - visibility) * facing - (1.0 - facing) * mix(0.55, 1.0, lowSun), 0.0, 1.0);
    vec3 tint = mix(LiteAmbientColor.rgb, LiteSunColor.rgb * (1.0 + 0.1 * strength), sunColourShare);
    vec3 left = (1.0 - shadowDepth * missing) * mix(vec3(1.0), tint, strength);
    return vec4(blockOnly + skyShare * min(left, vec3(1.0)) + lite_sun_gain(lightmap, lightCoord, skyShare, left), full.a);
}

vec4 lite_world_light(sampler2D lightmap, vec2 lightCoord, float visibility, float facing) {
    return lite_world_light(lightmap, lightCoord, visibility, facing, 1.0);
}

#endif
