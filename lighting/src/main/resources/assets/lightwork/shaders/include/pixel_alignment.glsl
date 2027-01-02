// Moves pos to where the centre of the texel under it is. The derivatives are the caller's, so that this can be used
// after an early return. Lightwork has the same in lightwork_find_texel (lightwork:pixel_lock.glsl), which counts in texels,
// never moves further than a block and keeps what it found for the whole shader. The two differ in how far a move may go
// and in when a face counts as edge on, so one can't stand in for the other without pixels changing.
vec3 alignPixel(vec2 textureSize, vec2 texCoord, vec3 pos, vec2 texCoordDx, vec2 texCoordDy, vec3 posDx, vec3 posDy) {
    vec2 texelPos = texCoord * textureSize;
    vec2 d = (floor(texelPos) + 0.5 - texelPos) / textureSize;

    float det = texCoordDx.x * texCoordDy.y - texCoordDx.y * texCoordDy.x;

    // faces seen edge on, or with the whole texture in one pixel
    if (abs(det) < 1e-16) {
        return pos;
    }

    float a = (d.x * texCoordDy.y - d.y * texCoordDy.x) / det;
    float b = (-d.x * texCoordDx.y + d.y * texCoordDx.x) / det;

    return pos + posDx * a + posDy * b;
}

// How far the centre of the texel under a pixel is from the pixel, in pixels across and down the screen: what
// alignPixel moves a position by, for looking something up in a picture of the screen.
vec2 pixelsToTexel(vec2 textureSize, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy) {
    vec2 texelPos = texCoord * textureSize;
    vec2 d = (floor(texelPos) + 0.5 - texelPos) / textureSize;

    float det = texCoordDx.x * texCoordDy.y - texCoordDx.y * texCoordDy.x;

    if (abs(det) < 1e-16) {
        return vec2(0.0);
    }

    return vec2(d.x * texCoordDy.y - d.y * texCoordDy.x, -d.x * texCoordDx.y + d.y * texCoordDx.x) / det;
}

// The normal of the triangle being drawn, pointing towards the camera
vec3 faceNormal(vec3 viewPositionDx, vec3 viewPositionDy, vec3 viewPosition) {
    vec3 normal = normalize(cross(viewPositionDx, viewPositionDy));
    return dot(normal, viewPosition) > 0.0 ? -normal : normal;
}

// The same for terrain, by the derivatives of where it is without wind. Swaying tilts a face by a degree or two, which is enough
// to turn one that light only grazes to and from it. Which side is seen goes by where the face is now.
vec3 stillNormal(vec3 stillPositionDx, vec3 stillPositionDy, vec3 viewPositionDx, vec3 viewPositionDy, vec3 viewPosition) {
    vec3 normal = normalize(cross(stillPositionDx, stillPositionDy));
    return dot(cross(viewPositionDx, viewPositionDy), viewPosition) > 0.0 ? -normal : normal;
}
