layout(push_constant) uniform BlockLight {
    vec4 u_Origin; // terrain: region origin relative to the camera's block, w: light radius
    vec4 u_LightPosition; // terrain: relative to the region origin, entities: relative to the camera, w: flags and the place of its shadow map
    vec4 u_LightColor; // w: specular strength
    vec4 u_Surface; // terrain: age and id of the region, entities: y as in entity_layers.glsl, z: specular exponent, w: places of shadow maps, see shadow_term.glsl
#ifdef HELD
    vec4 u_Held; // x: which of the lights in held_lights.glsl it is, y: how much of it to draw, z: how much of it goes around things
#endif
#ifdef SHADOW_DATA
    uvec4 u_ShadowData; // whatever the shadow provider needs, such as buffer addresses
#endif
};
