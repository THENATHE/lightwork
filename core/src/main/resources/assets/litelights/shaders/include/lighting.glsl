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
float lite_light_facing(float cosine) {
    return smoothstep(-0.05, 0.3, cosine);
}

float lite_light_facing(vec3 normal) {
    return lite_light_facing(dot(normal, LiteShadowLightDirection.xyz));
}

#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
// How much of its cool tint the shade of the surface that is drawn gives up to the light that bounces into it, 0 to 1
// (hooks/ambient.glsl). Terrain sets it before it asks for its light.
float lite_shade_neutral = 0.0;

// How much of its blue the sky's light keeps then. With none of it the shade of sand is mustard and that of snow greenish, and
// with all of it that of stone is violet.
const float LITE_SHADE_BLUE_KEPT = 0.7;
#endif

// The colour of the sky's light where the sun doesn't reach. Where much light bounces in it is as red as it is green, and as
// bright as it was: cool shade has little red, which made olive of the yellow that sand throws back.
vec3 lite_shade_tint() {
#if defined(LITE_AMBIENT_HOOK) && defined(BOUNCED_LIGHT)
    const vec3 LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
    float grey = dot(LiteAmbientColor.rgb, LUMINANCE);
    float blue = mix(grey, LiteAmbientColor.b, LITE_SHADE_BLUE_KEPT);
    float rest = (grey - LUMINANCE.b * blue) / (1.0 - LUMINANCE.b);
    return mix(LiteAmbientColor.rgb, vec3(rest, rest, blue), lite_shade_neutral);
#else
    return LiteAmbientColor.rgb;
#endif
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
    vec3 tint = mix(sunlit, lite_shade_tint(), missing);
    return left * mix(vec3(1.0), tint, strength) / mix(vec3(1.0), sunlit, strength);
}

// What Relit (Enhanced) makes of the sky's light on a surface that the sun reaches.
vec3 lite_sunlit_tint() {
    float strength = LiteShadowParams.x * LiteShadowFade.y;
    if (!lite_feature(LITE_FEATURE_ENHANCED_SHADOWS)) {
        return vec3(1.0);
    }
    return mix(vec3(1.0), LiteSunColor.rgb * (1.0 + 0.1 * strength), strength);
}

// What is left of the light with the colour that glass gave it: as shadows, colours are only as strong
// as Shadow darkness has it.
vec3 lite_sun_tint_share(vec3 tint) {
    return mix(vec3(1.0), tint, LiteShadowParams.x);
}

// The light a Realtime sun adds to a surface, to be put on top of what the surface looks like
// already: result = light + shaded * (1 - light), so that pale blocks keep their texture.
//
// light is what it adds where the sun reaches, the surface's own colour included, albedo that colour
// alone and unshaded what lite_world_light made of the surface before its shadow. Both lose the same
// share in a shadow, which is what makes one there as dark as in the modes that add nothing.
//
// Only the brightness of light counts. What is added has the colour the surface has in the sun already,
// so that the picture has the same colours in every lighting mode. room is how much of it fits, see
// lite_sunlight_room.
vec3 lite_realtime_sunlight(vec3 light, vec3 albedo, vec3 unshaded, float missing, float room) {
    const vec3 LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
    // the game's light of the sky at night, against white by day
    const vec3 NIGHT_SKY = vec3(0.45, 0.5, 1.0);
    vec3 share = lite_shadow_share(missing);
    vec3 ground = min(unshaded, vec3(0.95));
    vec3 sunlit = albedo * lite_sunlit_tint() * mix(NIGHT_SKY, vec3(1.0), LiteSunColor.a);
    vec3 added = sunlit * (room * dot(light, LUMINANCE) / max(dot(sunlit, LUMINANCE), 1.0e-4));
    return min(added * share / (1.0 - share * ground), vec3(1.0));
}

// By the channel that has the least room left, for all three alike: one that is nearly full already, like the blue of water,
// would go past the others otherwise and change the colour.
float lite_sunlight_room(vec3 unshaded) {
    return 1.0 - min(max(unshaded.r, max(unshaded.g, unshaded.b)), 0.95);
}

vec3 lite_realtime_sunlight(vec3 light, vec3 albedo, vec3 unshaded, float missing) {
    return lite_realtime_sunlight(light, albedo, unshaded, missing, lite_sunlight_room(unshaded));
}

vec3 lite_sunlight_to_add(vec3 color, vec3 albedo, float diffuse, float skyLight, float visibility, float facing) {
    float missing = (1.0 - visibility) * facing;
    float skyLevel = clamp(skyLight / 240.0, 0.0, 1.0);
    vec3 light = albedo * LiteAddedSun.rgb * (diffuse * skyLevel);
    vec3 unshaded = color / lite_shadow_share(missing);
    // Water is drawn darker than its colour in the light, and would take more light than land.
    vec3 inFullLight = max(unshaded, albedo * lite_sunlit_tint() * (skyLevel * LiteSunColor.a));
    return lite_realtime_sunlight(light, albedo, unshaded, missing, lite_sunlight_room(inFullLight));
}

vec3 lite_add_sunlight(vec3 color, vec3 albedo, float diffuse, float skyLight, float visibility, float facing) {
    return color + lite_sunlight_to_add(color, albedo, diffuse, skyLight, visibility, facing) * (1.0 - min(color, vec3(1.0)));
}

// The light of the sun in Realtime and Ray Traced, which is added as the world is drawn. albedo is the
// surface without any light, color what lite_world_light made of it. Light shines through glass and
// water, whichever side it is seen from, and what is left of it there loses the shade of the clouds,
// which is laid on the land before.
const int LITE_SUN_ON_LAND = 0;
const int LITE_SUN_ON_MOBS = 1;
const int LITE_SUN_ON_GLASS = 2;

vec3 lite_add_sun_in_first_draw(vec3 color, vec3 albedo, vec3 normal, float skyLight, float visibility, float facing, int surfaceKind, float cloudShade) {
    int leftOut = int(LiteAddedSun.w) - 1;
    if (LiteAddedSun.w <= 0.0 || skyLight <= 0.0 || !lite_world_pass() || (leftOut & surfaceKind) != 0) {
        return color;
    }
    float diffuse = dot(normal, LiteShadowLightDirection.xyz);
    if (surfaceKind == LITE_SUN_ON_GLASS) {
        return lite_add_sunlight(color, albedo, abs(diffuse) * cloudShade, skyLight, visibility, 1.0);
    }
    return diffuse > 0.0 ? lite_add_sunlight(color, albedo, diffuse, skyLight, visibility, facing) : color;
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
    vec3 tint = mix(lite_shade_tint(), LiteSunColor.rgb * (1.0 + 0.1 * strength), sunColourShare);
    vec3 left = (1.0 - shadowDepth * missing) * mix(vec3(1.0), tint, strength);
    return vec4(blockOnly + skyShare * min(left, vec3(1.0)) + lite_sun_gain(lightmap, lightCoord, skyShare, left), full.a);
}

vec4 lite_world_light(sampler2D lightmap, vec2 lightCoord, float visibility, float facing) {
    return lite_world_light(lightmap, lightCoord, visibility, facing, 1.0);
}

#endif
