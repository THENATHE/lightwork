#ifndef LITELIGHTS_SHADOW_MASK_GLSL
#define LITELIGHTS_SHADOW_MASK_GLSL

#include <litelights:frame.glsl>

// The sun's and the moon's grid rays, sent once the level is drawn and kept for the next frame (Reuse last frame, and
// always where soft edges come from a blur). post/shadow_mask.fsh goes through every pixel on screen, from where the
// depth says its surface is. With Shadow refresh only a part of the screen sends new rays in a frame; the rest takes
// over what the picture of the frame before has for the same place. The next frame's surfaces read the picture where
// they were on screen, in place of sending their own ray. What casts a shadow stands still from one frame to the
// next, or nearly, so what was true of a place a few frames ago still is.
//
// A pixel of the picture: red is how much of the sun gets there, green how many pixels wide the blur of a soft edge
// is there (post/shadow_mask_blur.fsh), blue how far in front of the camera its surface is, and alpha which way that
// surface faces (0 where there is none).

// 1 to 3 for a surface that faces along x, y or z, and 4 for any other, in eighths. A place only takes the answer of
// a surface of the same kind, which keeps a wall's shadow off the floor it stands on.
float lite_mask_facing(vec3 normal) {
    vec3 size = abs(normal);
    float most = max(size.x, max(size.y, size.z));
    if (most < 0.9) {
        return 4.0 / 8.0;
    }
    return (size.x == most ? 1.0 : (size.y == most ? 2.0 : 3.0)) / 8.0;
}

// Whether two surfaces are near enough in depth and face the same way.
bool lite_mask_same_surface(float depth, float facing, float otherDepth, float otherFacing) {
    return abs(otherFacing - facing) < 0.05 && abs(otherDepth - depth) < 0.02 * depth + 0.03;
}

// Where a place was on the screen of the frame before, as the picture of that frame has it: the level may have been
// drawn a part of a pixel aside then (LiteJitter). False where that was off screen. inFront is how far in front of
// that frame's camera the place was.
bool lite_mask_where(vec3 cameraRelative, out vec2 onScreen, out float inFront) {
    vec4 before = LiteViewProjectionPrev * vec4(cameraRelative, 1.0);
    inFront = before.w;
    onScreen = before.xy / max(before.w, 0.05) * 0.5 + 0.5 + LiteJitter.zw;
    return before.w > 0.05 && all(greaterThanEqual(onScreen, vec2(0.0))) && all(lessThanEqual(onScreen, vec2(1.0)));
}

// What the picture of the frame before has for a place, by where the place was on screen then. False where that
// was off screen or a surface other than this one was seen there.
bool lite_mask_before(sampler2D picture, vec3 cameraRelative, float facing, out vec4 kept) {
    kept = vec4(1.0, 0.0, 0.0, 0.0);
    vec2 onScreen;
    float inFront;
    if (!lite_mask_where(cameraRelative, onScreen, inFront)) {
        return false;
    }
    kept = textureLod(picture, onScreen, 0.0);
    if (kept.a > 0.0 && lite_mask_same_surface(inFront, facing, kept.b, kept.a)) {
        return true;
    }
    // At the edge of a leaf's texel or of a blade of grass, which of two surfaces a pixel shows can change from one
    // frame to the next while nothing moves (TAA and FSR 3 draw the level a part of a pixel aside in every frame),
    // and when the camera moves it does anyway. The surface is then a pixel aside in the picture.
    vec2 pixel = 1.0 / vec2(textureSize(picture, 0));
    for (int i = 0; i < 4; i++) {
        vec2 beside = (i < 2 ? vec2(pixel.x, 0.0) : vec2(0.0, pixel.y)) * float((i & 1) * 2 - 1);
        vec4 other = textureLod(picture, onScreen + beside, 0.0);
        if (other.a > 0.0 && lite_mask_same_surface(inFront, facing, other.b, other.a)) {
            kept = other;
            return true;
        }
    }
    return false;
}

// The same for whoever only asks how much of the sun gets there.
bool lite_mask_kept(sampler2D picture, vec3 cameraRelative, float facing, out float lit) {
    vec4 kept;
    bool isKept = lite_mask_before(picture, cameraRelative, facing, kept);
    lit = isKept ? kept.r : 1.0;
    return isKept;
}

#endif
