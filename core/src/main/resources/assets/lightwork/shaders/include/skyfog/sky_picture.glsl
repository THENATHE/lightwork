#ifndef LIGHTWORK_SKYFOG_SKY_PICTURE_GLSL
#define LIGHTWORK_SKYFOG_SKY_PICTURE_GLSL

// With Improved Fog vanilla draws the sky into a picture of its own and lays it in behind the land
// once the solid terrain is drawn, so the sky behind a pixel can be read before it shows. Only the
// fragment shaders that draw in the level's main passes ask for it: the Sodium terrain and far
// terrain through hooks/sky_fog.glsl (LIGHTWORK_SKY_PICTURE), and the far terrain pass, which reads it
// to take vanilla's fog back out of far land; the sky's own pass draws into it. Vanilla's terrain
// shader reads its own copy instead (LIGHTWORK_HOST_BACKGROUND, lightwork_background_color).

#include <lightwork:frame.glsl>

uniform sampler2D LightworkSkyPicture;

// Whether this frame has a sky picture (LightworkFeatureValuesA.z, SkyFogFeature).
bool lightwork_sky_picture_drawn() {
    return LightworkFeatureValuesA.z > 0.5;
}

// The sky behind this pixel, as vanilla's sky pass and Lightwork's drew it.
vec3 lightwork_sky_picture() {
    return texelFetch(LightworkSkyPicture, ivec2(gl_FragCoord.xy), 0).rgb;
}

#endif
