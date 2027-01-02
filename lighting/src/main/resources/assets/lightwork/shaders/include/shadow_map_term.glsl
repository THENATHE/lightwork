uniform sampler2D u_ShadowTex;
uniform sampler2D u_TranslucentColorTex;
uniform sampler2D u_TranslucentDepthTex;

const int FLAG_TRANSLUCENT = 2;

vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
    ShadowMapSample location = locateInShadowMap(lightToFrag, normal, radius, shadowMapOrigin(maps.solid));
    float past = 1.0 - coveredBy(u_ShadowTex, location, radius);

    if (past <= 0.0 || (maps.flags & FLAG_TRANSLUCENT) == 0) {
        return vec3(past);
    }

    location.origin = shadowMapOrigin(maps.tint);
    return past * tintBehind(u_TranslucentDepthTex, u_TranslucentColorTex, location, radius);
}
