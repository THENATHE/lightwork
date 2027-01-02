#version 330
#extension GL_ARB_separate_shader_objects : require

// The Layered clouds' fragments, lit per face in layered.vsh. The last of the reach and the boxes
// fading in or out over a build's change are dithered rather than blended, the same pattern in the
// depth pass and the colour pass, so both keep exactly the same pixels. What shows is blended over
// the picture with the level's opacity, as vanilla's clouds are. From under water they take the
// water's look on top.
//
// Close to the eye a face is no wall: it gives way to the cloud that the line of sight goes on into, so nothing jumps as
// the eye passes through it. Those pixels are left out of both passes, for what lies behind to show, and drawn on top by a
// third one, LIGHTWORK_CLOUD_NEAR. Where the cloud behind them is thick they still go into the depth (both defines), so that no
// other cloud shows through.

#include <minecraft:fog.glsl>
#ifdef LIGHTWORK_CLOUD_NEAR
#include <lightwork:clouds/near_clouds.glsl>
#endif

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec3 vertexShown;
layout(location = 2) in vec3 vertexPosition;
layout(location = 3) flat in float vertexWaterOverEye;
layout(location = 4) flat in vec4 vertexEye;

layout(location = 0) out vec4 fragColor;

// Seen from under water, how much of the water's colour the clouds take through the surface, and
// how much of their light comes through it, before any of the water's fog.
const float UNDERWATER_TINT = 0.3;
const float UNDERWATER_LIGHT = 0.8;

// The clouds seen from under water (underwater-132), as the land past the surface is: up to 1.3.1
// they were drawn as clean and bright as from the air, and past the near water's edge, where no
// surface lay over them, brighter still. The line of sight crosses the water up to the surface
// (the surface level, waterOverEye over the eye), and vanilla's water fog over that stretch fogs
// them as it fogs anything that far off; where it meets the surface past the render distance's
// fade, as the near water's surface does there, they are gone, so they never outlast its edge.
// Above that they are tinted and dimmed by the surface, and fade into what lies behind them as
// the fog thickens rather than standing out of it as fog-coloured shapes.
vec4 lightwork_underwater_cloud(vec4 color, vec3 position, float waterOverEye) {
    vec3 view = normalize(position);
    if (view.y <= 0.0) {
        // Level with the eye or under it: not up through the surface.
        return vec4(color.rgb, 0.0);
    }
    float throughWater = waterOverEye / view.y;
    float surfaceAcross = max(throughWater * length(view.xz), waterOverEye);
    float fog = max(linear_fog_value(throughWater, FogEnvironmentalStart, FogEnvironmentalEnd),
        linear_fog_value(surfaceAcross, FogRenderDistanceStart, FogRenderDistanceEnd)) * FogColor.a;
    vec3 seen = mix(color.rgb * UNDERWATER_LIGHT, FogColor.rgb, UNDERWATER_TINT);
    return vec4(mix(seen, FogColor.rgb, fog), color.a * (1.0 - fog));
}

// From how much a near face's cloud hides on, it starts to keep the clouds behind it out of the picture.
const float THICK_FROM = 0.5;

const float BAYER[16] = float[](
    0.0 / 16.0, 8.0 / 16.0, 2.0 / 16.0, 10.0 / 16.0,
    12.0 / 16.0, 4.0 / 16.0, 14.0 / 16.0, 6.0 / 16.0,
    3.0 / 16.0, 11.0 / 16.0, 1.0 / 16.0, 9.0 / 16.0,
    15.0 / 16.0, 7.0 / 16.0, 13.0 / 16.0, 5.0 / 16.0
);

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy) & 3;
    float pattern = BAYER[pixel.y * 4 + pixel.x] + 0.5 / 16.0;
    if (vertexShown.x < 1.0 && vertexShown.x <= pattern) {
        discard;
    }
    // An appearing box and a going one beside it show on complementary pixels.
    if (pattern >= vertexShown.y || pattern < vertexShown.z) {
        discard;
    }
    vec3 fromEye = vertexPosition - vertexEye.xyz;
    float distance = length(fromEye);
    bool near = distance < vertexEye.w * (1.0 + 0.5 * pattern);
#ifdef LIGHTWORK_CLOUD_NEAR
    if (!near) {
        discard;
    }
    vec3 direction = fromEye / max(distance, 1.0e-4);
    float wall = smoothstep(0.0, vertexEye.w, distance);
#ifdef LIGHTWORK_CLOUD_DEPTH
    // As much of the wall as still stands hides them by itself.
    float thick = THICK_FROM + (1.0 - THICK_FROM) * pattern;
    if (wall < thick && mix(lightwork_near_hides(vertexPosition, direction, NEAR_REACH, thick / NearCount.w), 1.0, wall) < thick) {
        discard;
    }
    fragColor = vec4(0.0);
#else
    float hides = wall < 1.0 ? lightwork_near_hides(vertexPosition, direction, NEAR_REACH, 1.0) : 1.0;
    fragColor = vec4(mix(lightwork_near_colour(direction), vertexColor.rgb, wall), mix(hides, vertexColor.a, wall));
#endif
#else
    if (near) {
        discard;
    }
#ifdef LIGHTWORK_CLOUD_DEPTH
    fragColor = vec4(0.0);
#else
    fragColor = vertexWaterOverEye > 0.0 ? lightwork_underwater_cloud(vertexColor, vertexPosition, vertexWaterOverEye) : vertexColor;
#endif
#endif
}
