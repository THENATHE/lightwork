// The sides of grass are two faces in the same place: dirt with a green edge, and over it the edge again in the colour of
// the biome. Light is added to what is on screen, so it would count twice there. This leaves it out on the lower face where
// the upper one hides it. See CoveredSprite.
#ifndef TRANSLUCENT
layout(std140) uniform u_CoveredSprite {
    vec4 u_CoveredArea; // of the lower face's sprite in the block atlas, from u and v to u and v
    vec4 u_CoverArea; // the same for the upper face
};

bool isCovered(sampler2D blockTexture, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy) {
    if (any(lessThan(texCoord, u_CoveredArea.xy)) || any(greaterThan(texCoord, u_CoveredArea.zw))) {
        return false;
    }

    vec2 scale = (u_CoverArea.zw - u_CoverArea.xy) / (u_CoveredArea.zw - u_CoveredArea.xy);
    vec2 coverCoord = u_CoverArea.xy + (texCoord - u_CoveredArea.xy) * scale;
    return textureGrad(blockTexture, coverCoord, texCoordDx * scale, texCoordDy * scale).a >= 0.5;
}
#else
bool isCovered(sampler2D blockTexture, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy) {
    return false;
}
#endif
