#ifndef LIGHTWORK_CLOUDS_CLOUD_SHADE_GLSL
#define LIGHTWORK_CLOUDS_CLOUD_SHADE_GLSL

// The Layered clouds' shade on a surface drawn after them, and on the air the sunbeams light
// (render.feature.clouds.LayeredDraw.drawShadeMap, bound as LightworkCloudShadow on every pass; white, no
// shade, with the clouds or their shadows off): the map holds the shade on the plane at the camera's
// height, and a point below the clouds finds its own where the sun's line from it crosses that plane.
const float LIGHTWORK_CLOUD_SHADE_HALF = 4096.0;

#ifndef LIGHTWORK_CLOUD_SHADE_MAP_PASS
uniform sampler2D LightworkCloudShadow;

// r the shade as the land takes it (1 in full sun), g how much of the sun itself shows; at a
// camera-relative position under the clouds.
vec2 lightwork_cloud_shade(vec3 position) {
    vec3 sun = LightworkSunDirection.xyz;
    if (sun.y < 0.03) {
        return vec2(1.0);
    }
    vec2 place = position.xz - sun.xz * (position.y / sun.y);
    vec2 uv = place / (2.0 * LIGHTWORK_CLOUD_SHADE_HALF) + 0.5;
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
        return vec2(1.0);
    }
    return textureLod(LightworkCloudShadow, uv, 0.0).rg;
}
#endif

#endif
