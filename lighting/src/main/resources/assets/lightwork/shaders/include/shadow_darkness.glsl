// How dark the shadows of lamps are, held ones included: as dark as those of the sun. Lightwork's lightwork_shadow_share has the
// same step from light to shadow, by the same two settings.
#include <lightwork:frame.glsl>

// A face that is turned away from a lamp isn't in the shadow of anything. It counts as reached by this much, as for the sun.
const float TURNED_AWAY = 0.45;

// What a full shadow leaves of the light beside it, 0.54 with the usual settings
float leftInShadow() {
    return 1.0 - LightworkShadowParams.y * LightworkShadowParams.x;
}

// How much of a lamp gets to a face, by what is in its way and how the face is turned
float reachedFace(float shadow, float diffuse) {
    return mix(TURNED_AWAY, shadow, smoothstep(0.0, 0.1, diffuse));
}
