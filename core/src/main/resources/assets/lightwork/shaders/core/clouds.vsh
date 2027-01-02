#version 330
#extension GL_ARB_separate_shader_objects : require

// Vanilla's cloud vertex shader with Lightwork shading. Same inputs, outputs and defines as
// minecraft:core/clouds. Vanilla's renderer gives three signed bytes per face; Lightwork's layers
// give a fourth, the cell's storm shade (0 to 127), and say so with a negative cell width.
// While Lightwork draws the clouds (LIGHTWORK_FEATURE_OWN_CLOUDS), faces are lit by the sun and
// fade into the haze; otherwise the output is vanilla's.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <lightwork:frame.glsl>
#include <lightwork:skyfog/atmosphere.glsl>

const int FLAG_MASK_DIR = 7;
const int FLAG_INSIDE_FACE = 1 << 4;
const int FLAG_USE_TOP_COLOR = 1 << 5;
const int FLAG_EXTRA_Z = 1 << 6;
const int FLAG_EXTRA_X = 1 << 7;

layout(std140) uniform CloudInfo {
    vec4 CloudColor;
    vec3 CloudOffset;
    vec3 CellSize;
};

uniform isamplerBuffer CloudFaces;

// The light left on cloud of the fullest storm shade, against fair-weather cloud in the same light.
const float STORM_CLOUD_DARKEST = 0.4;
const float MOST_SHADE = 127.0;

layout(location = 0) out float vertexDistance;
layout(location = 1) out vec4 vertexColor;

// Corners of the six faces (bottom, top, north, south, west, east), four per face, packed as bits.
const int packedX = 0xF03CC3;
const int packedY = 0x6666F0;
const int packedZ = 0xC3F066;

vec3 vertex(int index) {
    return vec3(float((packedX >> index) & 1), float((packedY >> index) & 1), float((packedZ >> index) & 1));
}

const vec4[] faceColors = vec4[](
    vec4(0.7, 0.7, 0.7, 1.0),
    vec4(1.0, 1.0, 1.0, 1.0),
    vec4(0.8, 0.8, 0.8, 1.0),
    vec4(0.8, 0.8, 0.8, 1.0),
    vec4(0.9, 0.9, 0.9, 1.0),
    vec4(0.9, 0.9, 0.9, 1.0)
);

const vec3[] faceNormals = vec3[](
    vec3(0.0, -1.0, 0.0),
    vec3(0.0, 1.0, 0.0),
    vec3(0.0, 0.0, -1.0),
    vec3(0.0, 0.0, 1.0),
    vec3(-1.0, 0.0, 0.0),
    vec3(1.0, 0.0, 0.0)
);

// Lightwork cloud light: tops take the sun's colour, undersides the sky's blue-grey, sides in
// between; low sun warms whatever faces it. The cloud colour from vanilla (CLOUD_COLOR, which
// follows the day and the weather) still sets the overall brightness.
vec3 lightwork_cloud_light(int direction) {
    vec3 normal = faceNormals[direction];
    float sunFacing = max(dot(normal, LightworkSunDirection.xyz), 0.0);
    float daylight = LightworkSunColor.a;
    vec3 sunlit = mix(vec3(1.0), LightworkSunColor.rgb, 0.6);
    vec3 shade = mix(vec3(0.74, 0.77, 0.84), LightworkHazeColor.rgb * 1.1, 0.35);
    float up = normal.y * 0.5 + 0.5;
    vec3 light = mix(shade, sunlit, mix(0.45, 1.0, up));
    light += LightworkSunGlow.rgb * 0.8 * sunFacing * (1.0 - daylight * 0.6);
    return light;
}

void main() {
    bool ownFaces = CellSize.x < 0.0;
    vec3 cellSize = abs(CellSize);
    int quadVertex = gl_VertexIndex % 4;
    int index = (gl_VertexIndex / 4) * (ownFaces ? 4 : 3);

    int cellX = texelFetch(CloudFaces, index).r;
    int cellZ = texelFetch(CloudFaces, index + 1).r;
    int dirAndFlags = texelFetch(CloudFaces, index + 2).r;
    float stormLight = ownFaces ? mix(1.0, STORM_CLOUD_DARKEST, float(texelFetch(CloudFaces, index + 3).r) / MOST_SHADE) : 1.0;
    int direction = dirAndFlags & FLAG_MASK_DIR;
    bool isInsideFace = (dirAndFlags & FLAG_INSIDE_FACE) == FLAG_INSIDE_FACE;
    bool useTopColor = (dirAndFlags & FLAG_USE_TOP_COLOR) == FLAG_USE_TOP_COLOR;
    cellX = (cellX << 1) | ((dirAndFlags & FLAG_EXTRA_X) >> 7);
    cellZ = (cellZ << 1) | ((dirAndFlags & FLAG_EXTRA_Z) >> 6);
    vec3 faceVertex = vertex((direction * 4) + (isInsideFace ? 3 - quadVertex : quadVertex));
    vec3 pos = (faceVertex * cellSize) + (vec3(cellX, 0, cellZ) * cellSize) + CloudOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_spherical_distance(pos);
    if (lightwork_feature(LIGHTWORK_FEATURE_OWN_CLOUDS)) {
        int lightDirection = useTopColor ? 1 : direction;
        vec3 light = lightwork_cloud_light(lightDirection);
        vec3 color = CloudColor.rgb * light * stormLight;
        // Distant clouds sink into the haze along the same line of sight as the land below.
        if (lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG)) {
            vec3 view = normalize(pos);
            float haze = lightwork_feature(LIGHTWORK_FEATURE_HAZE) ? 1.0 - exp(-LightworkHazeColor.a * 0.35 * length(pos)) : 0.0;
            color = mix(color, lightwork_horizon_color(view), clamp(haze, 0.0, 0.85));
            // A storm hides the clouds as much as the sky behind them.
            color = mix(color, LightworkStormFog.rgb, LightworkSkyInfo.w);
        }
        // Lightning lights the cloud from within: the undersides and sides most, the tops less.
        float within = lightDirection == 1 ? 0.55 : (lightDirection == 0 ? 1.0 : 0.85);
        color += lightwork_flash_cloud(pos) * within * 2.2;
        vertexColor = vec4(color, CloudColor.a);
    } else {
        vertexColor = (useTopColor ? faceColors[1] : faceColors[direction]) * CloudColor * vec4(vec3(stormLight), 1.0);
    }
}
