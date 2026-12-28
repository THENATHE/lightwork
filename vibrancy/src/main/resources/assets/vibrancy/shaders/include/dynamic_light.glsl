layout(push_constant) uniform DynamicLight {
    vec4 u_Origin; // terrain: region origin relative to the camera's block, w: radius
    vec4 u_LightPosition; // where shadows come from. terrain: relative to the region origin, entities: relative to the camera, w: flags and the place of its shadow map
    vec4 u_Glow; // where it is brightest, relative to that, w: level of light there, 16 more where its carrier casts no shadow from it, and behind the comma half of how much of it goes around things
    vec4 u_Surface; // terrain: age and id of the region, entities: y as in entity_layers.glsl, z: row in the texture of LightFloor, w: places of shadow maps, see shadow_term.glsl
    vec4 u_Floor; // corner of what that texture has, relative to where shadows come from, w: how much of its shadows to draw
#ifdef SHADOW_DATA
    uvec4 u_ShadowData; // whatever the shadow provider needs, such as buffer addresses
#endif
};
