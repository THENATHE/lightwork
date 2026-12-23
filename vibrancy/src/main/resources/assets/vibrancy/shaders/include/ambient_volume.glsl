layout(std140) uniform u_Ambient {
    vec4 u_AmbientOrigin; // the camera's block, repeating with the table, w: strength of bounced light
    vec4 u_AmbientRange; // where levels and bounced light have faded out, z: how fast they do
    uvec4 u_AmbientTraced; // xy: address of the sections for ray traced light, z: what turns that into a part of the brightest light in the volume, a float, w: how many of the following there are
    vec4 u_AmbientHeld[16]; // lights that move, relative to the camera, w: level of light, see HeldLight
};

// same as in AmbientAtlas and AmbientTile
const vec3 AMBIENT_TABLE = vec3(16.0, 12.0, 16.0);
const float AMBIENT_GRID = 20.0;
const float AMBIENT_MARGIN = 2.0;
const float AMBIENT_LAYERS_PER_ROW = 5.0;
// levels per block, same as in Glow
const float HELD_FALLOFF = 15.0 / 7.75;
const vec2 AMBIENT_TILE = vec2(100.0, 80.0);
