// The depth of terrain's textures (Surface relief: Deep), see SurfaceShading and SurfaceHeights. A face is a field of columns
// with flat tops, one for each texel of its texture. A line of sight, and then one to the light, is followed from column to
// column, so none is skipped and only those on the way are read. LiteLights' terrain shader has this too (its
// hooks/relief.glsl), so it uses nothing but the two uniforms below. For opaque terrain only.
layout(std140) uniform u_Relief {
    vec4 u_ReliefShape; // depth in blocks, where it starts to fade and where it is gone, how dark its shadows are
};

// Laid out like the block atlas: height, column and row in the sprite, and the powers of two of the sprite's width and height.
// All of the last is 0 where a texture is flat.
uniform sampler2D u_ReliefTex;

const int RELIEF_MOST_STEPS = 40;

struct Relief {
    float strength; // 0 if there is none here, or too little to be seen
    vec2 texCoord; // of the texel that is seen
    vec3 shift; // along the face, from the pixel to the middle of that texel
    vec3 normal; // of the top or side that is seen
    bool isSide;
    float depth; // in blocks

    // for the way to a light
    vec2 place; // in texels from the sprite's corner
    vec2 origin;
    vec2 size;
    vec3 alongU; // blocks for each texel
    vec3 alongV;
};

float reliefDepthAt(Relief relief, vec2 cell) {
    float height = texelFetch(u_ReliefTex, ivec2(relief.origin + mod(cell, relief.size)), 0).r;
    return (1.0 - height) * u_ReliefShape.x * relief.strength;
}

int reliefSteps(Relief relief) {
    return min(int(max(relief.size.x, 16.0) * 0.625), RELIEF_MOST_STEPS);
}

// How far a direction goes in texels along u and v, and below the face, for each block
vec3 reliefRate(Relief relief, vec3 direction, vec3 normal) {
    return vec3(
        dot(direction, relief.alongU) / dot(relief.alongU, relief.alongU),
        dot(direction, relief.alongV) / dot(relief.alongV, relief.alongV),
        -dot(direction, normal)
    );
}

// The way in blocks to the next column along u and along v
void reliefGrid(vec2 place, vec2 rate, out vec2 next, out vec2 between) {
    vec2 speed = max(abs(rate), vec2(1e-5));
    vec2 inCell = fract(place);
    next = mix(inCell, 1.0 - inCell, step(0.0, rate)) / speed;
    between = 1.0 / speed;
}

// What is seen at a pixel. The derivatives are the caller's, so that this can be used after an early return.
Relief findRelief(vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec3 view, vec3 viewDx, vec3 viewDy, vec3 normal) {
    vec2 atlas = vec2(textureSize(u_ReliefTex, 0));
    vec2 inAtlas = texCoord * atlas;
    Relief relief;
    relief.strength = 0.0;
    relief.texCoord = texCoord;
    relief.shift = vec3(0.0);
    relief.normal = normal;
    relief.isSide = false;
    relief.depth = 0.0;

    vec4 texel = floor(texelFetch(u_ReliefTex, ivec2(inAtlas), 0) * 255.0 + 0.5);
    float distanceToCamera = length(view);

    if (texel.a == 0.0 || u_ReliefShape.x <= 0.0 || distanceToCamera >= u_ReliefShape.z) {
        return relief;
    }

    // texels that get smaller than a pixel would only shimmer, and at a shallow angle a wall would show nothing but sides
    vec2 perPixel = vec2(length(vec2(texCoordDx.x, texCoordDy.x)), length(vec2(texCoordDx.y, texCoordDy.y))) * atlas;
    float cosine = -dot(view, normal) / distanceToCamera;
    relief.strength = (1.0 - smoothstep(u_ReliefShape.y, u_ReliefShape.z, distanceToCamera))
            * (1.0 - smoothstep(0.5, 1.0, max(perPixel.x, perPixel.y)))
            * smoothstep(0.04, 0.3, cosine);
    float det = texCoordDx.x * texCoordDy.y - texCoordDx.y * texCoordDy.x;

    if (relief.strength < 0.02 || abs(det) < 1e-16) {
        relief.strength = 0.0;
        return relief;
    }

    relief.origin = floor(inAtlas) - texel.gb;
    relief.size = exp2(vec2(floor(texel.a / 16.0), mod(texel.a, 16.0)));
    relief.place = inAtlas - relief.origin;
    relief.alongU = (viewDx * texCoordDy.y - viewDy * texCoordDx.y) / (det * atlas.x);
    relief.alongV = (viewDy * texCoordDx.x - viewDx * texCoordDy.x) / (det * atlas.y);

    vec3 rate = reliefRate(relief, view / distanceToCamera, normal);
    vec2 next;
    vec2 between;
    reliefGrid(relief.place, rate.xy, next, between);

    vec2 start = relief.place;
    vec2 cell = floor(start);
    float way = 0.0;
    bool isAcross = false; // whether the last step was along u
    int steps = reliefSteps(relief);
    float before = 0.0;
    float edge = 0.0; // how high the side is, in parts of the depth

    for (int i = 0; i < RELIEF_MOST_STEPS; i++) {
        float top = reliefDepthAt(relief, cell);

        if (top < rate.z * way - 1e-6) {
            relief.isSide = true;
            edge = (before - top) / (u_ReliefShape.x * relief.strength);
            break;
        }

        float toTop = top / rate.z;

        if (toTop <= min(next.x, next.y) || i >= steps) {
            way = min(toTop, min(next.x, next.y));
            break;
        }

        before = top;
        isAcross = next.x < next.y;

        if (isAcross) {
            way = next.x;
            next.x += between.x;
            cell.x += sign(rate.x);
        } else {
            way = next.y;
            next.y += between.y;
            cell.y += sign(rate.y);
        }
    }

    relief.depth = rate.z * way;
    // stays in the column, on whichever side of its edge rounding would put it
    relief.place = clamp(start + rate.xy * way, cell + 1e-3, cell + 0.999);

    if (relief.isSide) {
        vec3 side = isAcross ? -normalize(relief.alongU) * sign(rate.x) : -normalize(relief.alongV) * sign(rate.y);
        // small steps are how round shapes are made, and as hard edges they would be thin dark lines all over them
        relief.normal = normalize(mix(normal, side, smoothstep(0.1, 0.5, edge)));
    }

    relief.shift = relief.alongU * (cell.x + 0.5 - start.x) + relief.alongV * (cell.y + 0.5 - start.y);

    // the middle of the texel, so that nothing next to it is mixed in
    if (cell != floor(start)) {
        relief.texCoord = (relief.origin + mod(cell, relief.size) + 0.5) / atlas;
    }

    return relief;
}

// How much of the light that comes from a direction gets to what is seen, from 1 down to what u_ReliefShape leaves of it
float reliefShadow(Relief relief, vec3 normal, vec3 toLight) {
    float cosine = dot(toLight, normal);

    if (relief.strength <= 0.0 || relief.depth <= 1e-5 || u_ReliefShape.w <= 0.0 || cosine <= 0.0) {
        return 1.0;
    }

    vec3 rate = reliefRate(relief, toLight, normal);
    vec2 next;
    vec2 between;
    reliefGrid(relief.place, rate.xy, next, between);

    vec2 cell = floor(relief.place);
    float depth = relief.depth - 1e-4;
    // a light that only just grazes the face leaves every joint in the dark, which is right but makes for black lines
    float darkness = u_ReliefShape.w * mix(0.6, 1.0, smoothstep(0.0, 0.4, cosine));
    int steps = reliefSteps(relief);

    for (int i = 0; i < RELIEF_MOST_STEPS && i < steps; i++) {
        float way;

        if (next.x < next.y) {
            way = next.x;
            next.x += between.x;
            cell.x += sign(rate.x);
        } else {
            way = next.y;
            next.y += between.y;
            cell.y += sign(rate.y);
        }

        float above = depth + rate.z * way;

        if (above <= 0.0) {
            return 1.0;
        }

        if (above > reliefDepthAt(relief, cell) + 1e-5) {
            // shallow parts, and those that are fading, have paler shadows
            float shallow = smoothstep(0.0, 0.6, relief.depth / u_ReliefShape.x);
            return 1.0 - darkness * mix(0.3, 1.0, shallow) * min(relief.strength * 2.0, 1.0);
        }
    }

    return 1.0;
}

// How much of the light that comes from everywhere gets to what is seen. The game shades the six directions of a block, and
// the sides of columns get the same. Hollows see less of the sky.
float reliefShade(Relief relief, vec3 normal) {
    if (relief.strength <= 0.0) {
        return 1.0;
    }

    float shade = 1.0 - 0.18 * min(relief.depth / max(u_ReliefShape.x, 1e-4), 1.0);

    if (relief.isSide) {
        vec3 own = relief.normal * relief.normal;
        vec3 face = normal * normal;
        float ownShade = own.x * 0.6 + own.y * (relief.normal.y > 0.0 ? 1.0 : 0.5) + own.z * 0.8;
        float faceShade = face.x * 0.6 + face.y * (normal.y > 0.0 ? 1.0 : 0.5) + face.z * 0.8;
        shade *= mix(1.0, clamp(ownShade / faceShade, 0.65, 1.15), min(relief.strength * 2.0, 1.0));
    }

    return shade;
}

// Takes the place of what was read from the block's texture, in a pass that draws terrain. tint is what that was multiplied by.
void showRelief(inout vec4 color, Relief relief, sampler2D blockTexture, vec2 texCoord, vec2 texCoordDx, vec2 texCoordDy, vec4 tint, vec3 normal) {
    if (relief.strength > 0.0) {
        // where nothing moved the edges of texels stay as smooth as the pass made them
        if (relief.texCoord != texCoord) {
            color = textureGrad(blockTexture, relief.texCoord, texCoordDx, texCoordDy) * tint;
        }

        color.rgb *= reliefShade(relief, normal);
    }
}
