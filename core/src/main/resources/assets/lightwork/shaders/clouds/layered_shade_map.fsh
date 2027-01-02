#version 330
#extension GL_ARB_separate_shader_objects : require

// The Layered clouds' shade for what is drawn after them, water and the sunbeams above all
// (render.feature.clouds.LayeredDraw): LIGHTWORK_CLOUD_SHADE_HALF blocks round the camera on the plane at
// its height, bound as LightworkCloudShadow (clouds/cloud_shade.glsl). Each texel follows the sun up to the low level's middle and reads the Layered build's shadow map there, as
// the land's shadows do (layered_shadow.fsh). r the shade as the land takes it, g how much of the
// sun itself shows.

#include <lightwork:post_common.glsl>
#define LIGHTWORK_CLOUD_SHADE_MAP_PASS
#include <lightwork:clouds/cloud_shade.glsl>

uniform sampler2D ShadowMap;

layout(push_constant) uniform LayeredShadowValues {
    vec4 MapPlace;      // xy the shadow map's corner, camera-relative; z its width in blocks; w how far shadows reach (blocks)
    vec4 ShadowShape;   // x the height the shadows are cast from (camera-relative y), y the deepest shade; z, w unused
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 sun = LightworkSunDirection.xyz;
    if (sun.y < 0.03 || ShadowShape.x <= 0.0) {
        fragColor = vec4(1.0);
        return;
    }
    vec2 place = (texCoord * 2.0 - 1.0) * LIGHTWORK_CLOUD_SHADE_HALF;
    vec2 under = place + sun.xz * (ShadowShape.x / sun.y);
    vec2 uv = (under - MapPlace.xy) / MapPlace.z;
    float through = 1.0;
    if (all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)))) {
        through = texture(ShadowMap, uv).r;
    }
    float lit = smoothstep(0.03, 0.25, sun.y) * LightworkSunColor.a * (1.0 - smoothstep(MapPlace.w * 0.75, MapPlace.w, length(under)));
    float shade = 1.0 - ShadowShape.y * lit * (1.0 - through);
    float sunShows = 1.0 - lit * (1.0 - through);
    fragColor = vec4(shade, sunShows, 1.0, 1.0);
}
