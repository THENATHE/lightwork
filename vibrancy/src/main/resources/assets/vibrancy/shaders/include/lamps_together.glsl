// What a draw that is lit by many lamps at once knows about where it is. See LampsTogether.
layout(push_constant) uniform LampsTogether {
    // of the positions, relative to the camera's block: that of the region, or the camera itself for entities. w: how
    // many times a pixel's place is halved to find it in what the lamps' rays found (lamp_answers.glsl): 0, or 1 or 2
    // with Torch shadow resolution on Half or Quarter. For entities and lamps that move: a bit for each lamp that doesn't light them
    vec4 u_Origin;
    vec4 u_Surface; // terrain: age and id of the region, entities: y as in entity_layers.glsl, z: specular exponent, w: specular strength
    ivec4 u_LampGrid; // the camera's block, w: how far the hash of a cell is shifted
#ifdef TERRAIN
    uvec4 u_LitSections[2]; // a bit for each section of the region
#endif
#ifdef RAY_QUERY
    uvec4 u_TracedLamps; // the addresses of the scene and of the first TracedLight
#endif
};

#ifdef RAY_QUERY
// Of the lamp that is looked at, which shaders for a single one have as a push constant.
uvec4 u_ShadowData;

// place is which of the TracedLights is the lamp's.
uvec4 rayDataOf(int place) {
    const uint LIGHT_BYTES = 48u; // same as in LightRecord
    uint low = u_TracedLamps.z + uint(place) * LIGHT_BYTES;
    return uvec4(u_TracedLamps.xy, low, u_TracedLamps.w + uint(low < u_TracedLamps.z));
}
#endif
