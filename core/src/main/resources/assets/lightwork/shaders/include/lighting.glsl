#ifndef LIGHTWORK_LIGHTING_GLSL
#define LIGHTWORK_LIGHTING_GLSL

#include <lightwork:frame.glsl>
#include <lightwork:lightmap.glsl>

// The Lightwork light model. It always starts from vanilla's lightmap, so whatever the light
// engine produced (ScalableLux, LambDynamicLights' held light, night vision, the Nether's ambient)
// comes through unchanged; shadows only lower the sky-light part of the lightmap coordinate.
//
// lightCoord is vanilla's UV2 attribute as floats (0..240 for each of block and sky light).

// How much the surface faces the light that casts shadows, softened so faces almost edge-on to
// the sun don't flicker between lit and unlit.
float lightwork_light_facing(float cosine) {
    return smoothstep(-0.05, 0.3, cosine);
}

float lightwork_light_facing(vec3 normal) {
    return lightwork_light_facing(dot(normal, LightworkShadowLightDirection.xyz));
}

#if defined(LIGHTWORK_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
// How much of its cool tint the shade of the surface that is drawn gives up to the light that bounces into it, 0 to 1
// (hooks/ambient.glsl). Terrain sets it before it asks for its light.
float lightwork_shade_neutral = 0.0;

// How much of its blue the sky's light keeps then. With none of it the shade of sand is mustard and that of snow greenish, and
// with all of it that of stone is violet.
const float LIGHTWORK_SHADE_BLUE_KEPT = 0.7;
#endif

// The colour of the sky's light where the sun doesn't reach. Where much light bounces in it is as red as it is green, and as
// bright as it was: cool shade has little red, which made olive of the yellow that sand throws back.
vec3 lightwork_shade_tint() {
#if defined(LIGHTWORK_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
    const vec3 LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
    float grey = dot(LightworkAmbientColor.rgb, LUMINANCE);
    float blue = mix(grey, LightworkAmbientColor.b, LIGHTWORK_SHADE_BLUE_KEPT);
    float rest = (grey - LUMINANCE.b * blue) / (1.0 - LUMINANCE.b);
    return mix(LightworkAmbientColor.rgb, vec3(rest, rest, blue), lightwork_shade_neutral);
#else
    return LightworkAmbientColor.rgb;
#endif
}

// What a caster leaves of the light of a surface that faces the sun, by how much of the sun it takes
// away (0 none, 1 all of it): the same step from light to shadow in every lighting mode. In Relit
// (Enhanced) the shadow takes the sky's colour as well.
vec3 lightwork_shadow_share(float missing) {
    float strength = LightworkShadowParams.x * LightworkShadowFade.y;
    float left = 1.0 - LightworkShadowParams.y * strength * missing;
    if (!lightwork_feature(LIGHTWORK_FEATURE_ENHANCED_SHADOWS)) {
        return vec3(left);
    }
    vec3 sunlit = LightworkSunColor.rgb * (1.0 + 0.1 * strength);
    vec3 tint = mix(sunlit, lightwork_shade_tint(), missing);
    return left * mix(vec3(1.0), tint, strength) / mix(vec3(1.0), sunlit, strength);
}

// What Relit (Enhanced) makes of the sky's light on a surface that the sun reaches.
vec3 lightwork_sunlit_tint() {
    float strength = LightworkShadowParams.x * LightworkShadowFade.y;
    if (!lightwork_feature(LIGHTWORK_FEATURE_ENHANCED_SHADOWS)) {
        return vec3(1.0);
    }
    return mix(vec3(1.0), LightworkSunColor.rgb * (1.0 + 0.1 * strength), strength);
}

// What is left of the light with the colour that glass gave it: as shadows, colours are only as strong
// as Shadow darkness has it.
vec3 lightwork_sun_tint_share(vec3 tint) {
    return mix(vec3(1.0), tint, LightworkShadowParams.x);
}

// The light a Realtime sun adds to a surface, to be put on top of what the surface looks like
// already: result = light + shaded * (1 - light), so that pale blocks keep their texture.
//
// light is what it adds where the sun reaches, the surface's own colour included, albedo that colour
// alone and unshaded what lightwork_world_light made of the surface before its shadow. Both lose the same
// share in a shadow, which is what makes one there as dark as in the modes that add nothing.
//
// Only the brightness of light counts. What is added has the colour the surface has in the sun already,
// so that the picture has the same colours in every lighting mode. room is how much of it fits, see
// lightwork_sunlight_room.
vec3 lightwork_realtime_sunlight(vec3 light, vec3 albedo, vec3 unshaded, float missing, float room) {
    const vec3 LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
    // the game's light of the sky at night, against white by day
    const vec3 NIGHT_SKY = vec3(0.45, 0.5, 1.0);
    vec3 share = lightwork_shadow_share(missing);
    vec3 ground = min(unshaded, vec3(0.95));
    vec3 sunlit = albedo * lightwork_sunlit_tint() * mix(NIGHT_SKY, vec3(1.0), LightworkSunColor.a);
    vec3 added = sunlit * (room * dot(light, LUMINANCE) / max(dot(sunlit, LUMINANCE), 1.0e-4));
    return min(added * share / (1.0 - share * ground), vec3(1.0));
}

// By the channel that has the least room left, for all three alike: one that is nearly full already, like the blue of water,
// would go past the others otherwise and change the colour.
float lightwork_sunlight_room(vec3 unshaded) {
    return 1.0 - min(max(unshaded.r, max(unshaded.g, unshaded.b)), 0.95);
}

vec3 lightwork_realtime_sunlight(vec3 light, vec3 albedo, vec3 unshaded, float missing) {
    return lightwork_realtime_sunlight(light, albedo, unshaded, missing, lightwork_sunlight_room(unshaded));
}

vec3 lightwork_sunlight_to_add(vec3 color, vec3 albedo, float diffuse, float skyLight, float visibility, float facing) {
    float missing = (1.0 - visibility) * facing;
    float skyLevel = clamp(skyLight / 240.0, 0.0, 1.0);
    vec3 light = albedo * LightworkAddedSun.rgb * (diffuse * skyLevel);
    vec3 unshaded = color / lightwork_shadow_share(missing);
    // Water is drawn darker than its colour in the light, and would take more light than land.
    vec3 inFullLight = max(unshaded, albedo * lightwork_sunlit_tint() * (skyLevel * LightworkSunColor.a));
    return lightwork_realtime_sunlight(light, albedo, unshaded, missing, lightwork_sunlight_room(inFullLight));
}

vec3 lightwork_add_sunlight(vec3 color, vec3 albedo, float diffuse, float skyLight, float visibility, float facing) {
    return color + lightwork_sunlight_to_add(color, albedo, diffuse, skyLight, visibility, facing) * (1.0 - min(color, vec3(1.0)));
}

// The light of the sun in Realtime and Ray Traced, which is added as the world is drawn. albedo is the
// surface without any light, color what lightwork_world_light made of it. Light shines through glass and
// water, whichever side it is seen from, and what is left of it there loses the shade of the clouds,
// which is laid on the land before.
const int LIGHTWORK_SUN_ON_LAND = 0;
const int LIGHTWORK_SUN_ON_MOBS = 1;
const int LIGHTWORK_SUN_ON_GLASS = 2;

vec3 lightwork_add_sun_in_first_draw(vec3 color, vec3 albedo, vec3 normal, float skyLight, float visibility, float facing, int surfaceKind, float cloudShade) {
    int leftOut = int(LightworkAddedSun.w) - 1;
    if (LightworkAddedSun.w <= 0.0 || skyLight <= 0.0 || !lightwork_world_pass() || (leftOut & surfaceKind) != 0) {
        return color;
    }
    float diffuse = dot(normal, LightworkShadowLightDirection.xyz);
    if (surfaceKind == LIGHTWORK_SUN_ON_GLASS) {
        return lightwork_add_sunlight(color, albedo, abs(diffuse) * cloudShade, skyLight, visibility, 1.0);
    }
    return diffuse > 0.0 ? lightwork_add_sunlight(color, albedo, diffuse, skyLight, visibility, facing) : color;
}

// What Enhanced adds to a sunlit surface, on top of the lightmap: the share of the sky's light by which left is above 1. It
// goes by the light that the sky gives where there is no lamp. Next to one the lightmap has little of it left, as the two
// don't add up there, and sunlit ground would get darker with every lamp put on it.
vec3 lightwork_sun_gain(sampler2D lightmap, vec2 lightCoord, vec3 skyShare, vec3 left) {
    vec3 gain = max(left - 1.0, vec3(0.0));
    if (lightCoord.x > 0.0 && max(gain.r, max(gain.g, gain.b)) > 0.0) {
        vec3 dark = lightwork_sample_lightmap(lightmap, vec2(0.0)).rgb;
        skyShare = max(lightwork_sample_lightmap(lightmap, vec2(0.0, lightCoord.y)).rgb - dark, vec3(0.0));
    }
    return skyShare * gain;
}

// The lightmap colour for a world surface. visibility is the shadow lookup (1 lit, 0 shadowed);
// facing is lightwork_light_facing (or 1 for thin foliage, which lets light through).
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
vec4 lightwork_world_light(sampler2D lightmap, vec2 lightCoord, float visibility, float facing, float blockGain) {
    vec4 full = lightwork_sample_lightmap(lightmap, lightCoord, blockGain);
    if (lightwork_feature(LIGHTWORK_FEATURE_DEBUG_SHADOWS)) {
        // Red: shadow lookup (1 lit), green: light facing, blue: sky light level.
        return vec4(visibility, facing, lightCoord.y / 240.0, 1.0) * 4.0;
    }
    float strength = LightworkShadowParams.x * LightworkShadowFade.y;
    if (!lightwork_world_pass() || !lightwork_feature(LIGHTWORK_FEATURE_SHADOWS) || strength <= 0.0) {
        return full;
    }
    vec3 blockOnly = lightwork_sample_lightmap(lightmap, vec2(lightCoord.x, 0.0), blockGain).rgb;
    vec3 skyShare = max(full.rgb - blockOnly, vec3(0.0));
    // How much of the sky's light a full shadow takes away, worked out from the extra darkness
    // slider on the CPU (ShadowDepth): 0.46 at 0 %, up to 0.96 (nearly black in full sun) at 100 %.
    float shadowDepth = LightworkShadowParams.y * strength;

    if (!lightwork_feature(LIGHTWORK_FEATURE_ENHANCED_SHADOWS)) {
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
    float lowSun = 1.0 - smoothstep(0.12, 0.45, LightworkShadowLightDirection.y);
    float sunColourShare = clamp(1.0 - (1.0 - visibility) * facing - (1.0 - facing) * mix(0.55, 1.0, lowSun), 0.0, 1.0);
    vec3 tint = mix(lightwork_shade_tint(), LightworkSunColor.rgb * (1.0 + 0.1 * strength), sunColourShare);
    vec3 left = (1.0 - shadowDepth * missing) * mix(vec3(1.0), tint, strength);
    return vec4(blockOnly + skyShare * min(left, vec3(1.0)) + lightwork_sun_gain(lightmap, lightCoord, skyShare, left), full.a);
}

vec4 lightwork_world_light(sampler2D lightmap, vec2 lightCoord, float visibility, float facing) {
    return lightwork_world_light(lightmap, lightCoord, visibility, facing, 1.0);
}

#endif
