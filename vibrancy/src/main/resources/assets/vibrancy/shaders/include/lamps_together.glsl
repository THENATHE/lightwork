// What a draw that is lit by many lamps at once knows about where it is. See LampsTogether.
layout(push_constant) uniform LampsTogether {
    vec4 u_Origin; // of the positions, relative to the camera's block: that of the region, or the camera itself for entities
    vec4 u_Surface; // terrain: age and id of the region, entities: y as in entity_layers.glsl, z: specular exponent, w: specular strength
    ivec4 u_LampGrid; // the camera's block, w: how far the hash of a cell is shifted
#ifdef TERRAIN
    uvec4 u_LitSections[2]; // a bit for each section of the region
#endif
};
