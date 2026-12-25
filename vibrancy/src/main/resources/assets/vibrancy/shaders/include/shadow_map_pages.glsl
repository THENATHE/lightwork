// The same as shadow_map_term.glsl for lamps whose maps can be in any of the textures. See ShadowMapPages.
uniform sampler2D u_ShadowPage0;
uniform sampler2D u_ShadowPage1;
uniform sampler2D u_ShadowPage2;
uniform sampler2D u_ShadowPage3;
uniform sampler2D u_ShadowPage4;
uniform sampler2D u_ShadowPage5;
uniform sampler2D u_ShadowPage6;
uniform sampler2D u_ShadowPage7;

uniform sampler2D u_TintDepthPage0;
uniform sampler2D u_TintDepthPage1;
uniform sampler2D u_TintDepthPage2;
uniform sampler2D u_TintDepthPage3;
uniform sampler2D u_TintDepthPage4;
uniform sampler2D u_TintDepthPage5;
uniform sampler2D u_TintDepthPage6;
uniform sampler2D u_TintDepthPage7;

uniform sampler2D u_TintColorPage0;
uniform sampler2D u_TintColorPage1;
uniform sampler2D u_TintColorPage2;
uniform sampler2D u_TintColorPage3;
uniform sampler2D u_TintColorPage4;
uniform sampler2D u_TintColorPage5;
uniform sampler2D u_TintColorPage6;
uniform sampler2D u_TintColorPage7;

const int FLAG_TRANSLUCENT = 2;

float coveredBySolid(int page, ShadowMapSample location, float radius) {
    switch (page) {
        case 0: return coveredBy(u_ShadowPage0, location, radius);
        case 1: return coveredBy(u_ShadowPage1, location, radius);
        case 2: return coveredBy(u_ShadowPage2, location, radius);
        case 3: return coveredBy(u_ShadowPage3, location, radius);
        case 4: return coveredBy(u_ShadowPage4, location, radius);
        case 5: return coveredBy(u_ShadowPage5, location, radius);
        case 6: return coveredBy(u_ShadowPage6, location, radius);
        default: return coveredBy(u_ShadowPage7, location, radius);
    }
}

vec3 terrainShadow(vec3 lightToFrag, vec3 normal, float radius, float brightness, LightMaps maps) {
    ShadowMapSample location = locateInShadowMap(lightToFrag, normal, radius, shadowMapOrigin(maps.solid));

    float past = 1.0 - coveredBySolid(maps.solid & 7, location, radius);

    if (past <= 0.0 || (maps.flags & FLAG_TRANSLUCENT) == 0) {
        return vec3(past);
    }

    location.origin = shadowMapOrigin(maps.tint);

    switch (maps.tint & 7) {
        case 0: return past * tintBehind(u_TintDepthPage0, u_TintColorPage0, location, radius);
        case 1: return past * tintBehind(u_TintDepthPage1, u_TintColorPage1, location, radius);
        case 2: return past * tintBehind(u_TintDepthPage2, u_TintColorPage2, location, radius);
        case 3: return past * tintBehind(u_TintDepthPage3, u_TintColorPage3, location, radius);
        case 4: return past * tintBehind(u_TintDepthPage4, u_TintColorPage4, location, radius);
        case 5: return past * tintBehind(u_TintDepthPage5, u_TintColorPage5, location, radius);
        case 6: return past * tintBehind(u_TintDepthPage6, u_TintColorPage6, location, radius);
        default: return past * tintBehind(u_TintDepthPage7, u_TintColorPage7, location, radius);
    }
}
