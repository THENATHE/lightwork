// Which TracedLight of ray_query_term.glsl a lamp has, for a shader that looks at many lamps. Whoever includes it has u_TracedLamps as a
// push constant: the addresses of the scene and of the first TracedLight.

// Of the lamp that is looked at, which shaders for a single one have as a push constant.
uvec4 u_ShadowData;

// place is which of the TracedLights is the lamp's.
uvec4 rayDataOf(int place) {
    const uint LIGHT_BYTES = 48u; // same as in LightRecord
    uint low = u_TracedLamps.z + uint(place) * LIGHT_BYTES;
    return uvec4(u_TracedLamps.xy, low, u_TracedLamps.w + uint(low < u_TracedLamps.z));
}
