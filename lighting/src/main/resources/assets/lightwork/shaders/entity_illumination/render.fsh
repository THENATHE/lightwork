#version 330
#extension GL_ARB_separate_shader_objects : require

// Bounced light on entities, from the side that each face looks to
#include <sodium:globals.glsl>
#include <lightwork:pixel_alignment.glsl>
#include <lightwork:light_fog.glsl>
#include <lightwork:bounce_fill.glsl>
#include <lightwork:smooth_gradients.glsl>
#ifdef LAYERS
#include <lightwork:entity_layers.glsl>
#endif

layout(push_constant) uniform EntityIllumination {
    vec4 u_Illumination; // x: row of the entity in the texture, y: strength, z: as in entity_layers.glsl
};

layout(location = 0) in vec3 v_ViewPosition;
layout(location = 1) in vec2 v_TexCoord;
layout(location = 2) in vec4 v_Color;
layout(location = 3) in vec2 v_LightCoord;

uniform sampler2D u_BlockTex;
uniform sampler2D u_LightTex;
uniform sampler2D u_EntityLightTex;

// same as ENTITY_SIDE_WIDTH in SurfaceTracer
const int SIDE_WIDTH = 4;

layout(location = 0) out vec4 fragColor;

// in the game's order of sides: down, up, north, south, west, east
vec4 sideLight(int side) {
    ivec2 first = ivec2(side * SIDE_WIDTH, int(u_Illumination.x));
    vec4 light = vec4(0.0);

    for (int part = 0; part < SIDE_WIDTH; part++) {
        light += texelFetch(u_EntityLightTex, first + ivec2(part, 0), 0);
    }

    return light;
}

void main() {
    vec4 color = texture(u_BlockTex, v_TexCoord) * v_Color;
    vec3 normal = faceNormal(dFdx(v_ViewPosition), dFdy(v_ViewPosition), v_ViewPosition);
#ifdef LAYERS
    if (isUnderLayer(u_Illumination.z)) {
        fragColor = vec4(0.0);
        return;
    }

    color = withLayersBelow(color, u_Illumination.z);
#endif

    vec3 share = normal * normal;
    vec4 light = sideLight(normal.y > 0.0 ? 1 : 0) * share.y + sideLight(normal.z > 0.0 ? 3 : 2) * share.z + sideLight(normal.x > 0.0 ? 5 : 4) * share.x;

    if (light.a < 0.01) {
        fragColor = vec4(0.0);
        return;
    }

    vec3 before = texture(u_LightTex, v_LightCoord).rgb;
    vec3 bounced = bounceFill(light.rgb / light.a * u_Illumination.y, before, 1.0);
    vec3 added = color.rgb * bounced * (color.a * lightFogFade(v_ViewPosition));
    fragColor = vec4(lightwork_smooth_gradient(added, 0.25), 0.0);
}
