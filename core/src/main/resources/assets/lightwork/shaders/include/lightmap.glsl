#ifndef LIGHTWORK_LIGHTMAP_GLSL
#define LIGHTWORK_LIGHTMAP_GLSL

// Vanilla's lightmap as vanilla samples it. lightCoord is vanilla's UV2 attribute as floats (0..240
// for each of block and sky light). Needs nothing of Lightwork's, so the vanilla mains read it too.

vec4 lightwork_sample_lightmap(sampler2D lightmap, vec2 lightCoord) {
    return texture(lightmap, clamp((lightCoord / 256.0) + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}

// The same with what block light adds to the sky's light multiplied by blockGain (1 leaves it).
vec4 lightwork_sample_lightmap(sampler2D lightmap, vec2 lightCoord, float blockGain) {
    vec4 light = lightwork_sample_lightmap(lightmap, lightCoord);
    if (blockGain != 1.0) {
        vec3 withoutBlocks = lightwork_sample_lightmap(lightmap, vec2(0.0, lightCoord.y)).rgb;
        light.rgb = withoutBlocks + (light.rgb - withoutBlocks) * blockGain;
    }
    return light;
}

#endif
