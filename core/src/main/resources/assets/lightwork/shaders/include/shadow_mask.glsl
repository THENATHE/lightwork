#ifndef LIGHTWORK_SHADOW_MASK_GLSL
#define LIGHTWORK_SHADOW_MASK_GLSL

#include <lightwork:frame.glsl>

// The sun's and the moon's grid rays, sent once the level is drawn and kept for the next frame (Reuse last frame, and
// always where soft edges come from a blur). post/shadow_mask.fsh goes through every pixel on screen, from where the
// depth says its surface is. With Shadow refresh only a part of the screen sends new rays in a frame; the rest takes
// over what the picture of the frame before has for the same place. The next frame's surfaces read the picture where
// they were on screen, in place of sending their own ray. What casts a shadow stands still from one frame to the
// next, or nearly, so what was true of a place a few frames ago still is.
//
// A pixel of the picture: red is how much of the sun gets there, green how many pixels wide the blur of a soft edge
// is there (post/shadow_mask_blur.fsh), blue how far in front of the camera its surface is, and alpha which way that
// surface faces (0 where there is none), with a little more than that on top (lightwork_mask_with_count).
//
// Far away a pixel covers more than one texel of a block, and a single ray says little about it. What casts shadows
// is full of holes, steps and edges as small as that, so whether the ray gets through is a matter of chance, and another
// place to start from or a sun that has moved on by a hair turns it over: with every pixel doing that at its own time the
// shadows flicker, also with the camera still. So there the picture has what the rays to all a pixel covers find together
// over many frames (lightwork_mask_averages says from where on), and nearby it has one answer for each texel.

// 1 to 3 for a surface that faces along x, y or z, and 4 for any other, in eighths. A place only takes the answer of
// a surface of the same kind, which keeps a wall's shadow off the floor it stands on.
float lightwork_mask_facing(vec3 normal) {
    vec3 size = abs(normal);
    float most = max(size.x, max(size.y, size.z));
    if (most < 0.9) {
        return 4.0 / 8.0;
    }
    return (size.x == most ? 1.0 : (size.y == most ? 2.0 : 3.0)) / 8.0;
}

// The axis a surface of this kind faces along, 0 to 2, and 3 for one that faces along none.
int lightwork_mask_axis(float facing) {
    return int(facing * 8.0 + 0.5) - 1;
}

// How much longer than wide the piece of a surface is that a pixel covers, for how flat it is looked at.
float lightwork_mask_slant(vec3 cameraRelative, float facing) {
    int axis = lightwork_mask_axis(facing);
    return axis < 3 ? length(cameraRelative) / max(abs(cameraRelative[axis]), 0.05) : 1.0;
}

// How many blocks a pixel is wide, of a picture with that many pixels from top to bottom.
float lightwork_mask_blocks_to_a_pixel(float inFront, float height) {
    return 2.0 * inFront / (height * length(vec3(LightworkViewProjection[0][1], LightworkViewProjection[1][1], LightworkViewProjection[2][1])));
}

// How far a place is into the distance where the pixels of the screen are wider than the texels of blocks, from 0 to 1. At
// the usual angle of view and 1100 pixels from top to bottom that is from 30 to 65 blocks. It goes by the screen and not by
// the picture, so that shadows nearby are the same whatever size that has, and through a spyglass it is far away.
float lightwork_mask_distant(float inFront) {
    return smoothstep(0.6, 1.3, 16.0 * lightwork_mask_blocks_to_a_pixel(inFront, LightworkScreen.y));
}

// How much of the answer for a place is what many rays found together. Ground that is looked at from low above it gets there
// sooner, as a pixel covers several texels one behind another.
float lightwork_mask_averages(vec3 cameraRelative, float inFront, float facing, float height) {
    float slant = min(lightwork_mask_slant(cameraRelative, facing), 2.0);
    float onScreen = smoothstep(0.6, 1.3, 16.0 * slant * lightwork_mask_blocks_to_a_pixel(inFront, LightworkScreen.y));
    return height < LightworkScreen.y ? max(onScreen, smoothstep(1.0, 2.0, 16.0 * lightwork_mask_blocks_to_a_pixel(inFront, height))) : onScreen;
}

// Whether two kinds of surface take each other's answers. In the distance grass and the ground between it do: each pixel
// of a meadow shows either, by chance and as the wind has it, and alone none of them would have a neighbour to go by.
bool lightwork_mask_same_kind(float facing, float otherFacing, float distant) {
    return abs(otherFacing - facing) < 0.05 || distant > 0.1 && otherFacing > 0.0 && max(facing, otherFacing) > 0.45;
}

// Whether two surfaces are near enough in depth and face the same way. A blur that reaches further than usual
// (Shadow blur reach) gives slack above 1: along the ground each pixel lies deeper than the one below it, and
// without that it would only get wider sideways.
bool lightwork_mask_same_depth(float depth, float otherDepth, float slack) {
    return abs(otherDepth - depth) < (0.02 * depth + 0.03) * slack;
}

bool lightwork_mask_same_surface(float depth, float facing, float otherDepth, float otherFacing, float slack) {
    return abs(otherFacing - facing) < 0.05 && lightwork_mask_same_depth(depth, otherDepth, slack);
}

bool lightwork_mask_same_surface(float depth, float facing, float otherDepth, float otherFacing) {
    return lightwork_mask_same_surface(depth, facing, otherDepth, otherFacing, 1.0);
}

// Where a place was on the screen of the frame before, as the picture of that frame has it: the level may have been
// drawn a part of a pixel aside then (LightworkJitter). False where that was off screen. inFront is how far in front of
// that frame's camera the place was.
bool lightwork_mask_where(vec3 cameraRelative, out vec2 onScreen, out float inFront) {
    vec4 before = LightworkViewProjectionPrev * vec4(cameraRelative, 1.0);
    inFront = before.w;
    onScreen = before.xy / max(before.w, 0.05) * 0.5 + 0.5 + LightworkJitter.zw;
    return before.w > 0.05 && all(greaterThanEqual(onScreen, vec2(0.0))) && all(lessThanEqual(onScreen, vec2(1.0)));
}

// What the picture of the frame before has for a place, by where the place was on screen then. False where that
// was off screen or a surface other than this one was seen there.
bool lightwork_mask_before(sampler2D picture, vec3 cameraRelative, float facing, out vec4 kept) {
    kept = vec4(1.0, 0.0, 0.0, 0.0);
    vec2 onScreen;
    float inFront;
    if (!lightwork_mask_where(cameraRelative, onScreen, inFront)) {
        return false;
    }
    kept = textureLod(picture, onScreen, 0.0);
    if (kept.a > 0.0 && lightwork_mask_same_surface(inFront, facing, kept.b, kept.a)) {
        return true;
    }
    // At the edge of a leaf's texel or of a blade of grass, which of two surfaces a pixel shows can change from one
    // frame to the next while nothing moves (TAA and FSR 3 draw the level a part of a pixel aside in every frame),
    // and when the camera moves it does anyway. The surface is then a pixel aside in the picture.
    vec2 pixel = 1.0 / vec2(textureSize(picture, 0));
    for (int i = 0; i < 4; i++) {
        vec2 beside = (i < 2 ? vec2(pixel.x, 0.0) : vec2(0.0, pixel.y)) * float((i & 1) * 2 - 1);
        vec4 other = textureLod(picture, onScreen + beside, 0.0);
        if (other.a > 0.0 && lightwork_mask_same_surface(inFront, facing, other.b, other.a)) {
            kept = other;
            return true;
        }
    }
    return false;
}

// How many frames' answers the one of a pixel is made of, up to 32, goes along with the way its surface faces: too little
// to be taken for another one.
float lightwork_mask_with_count(float facing, float count) {
    return facing + count / 1024.0;
}

float lightwork_mask_count(float facing) {
    return (facing * 8.0 - round(facing * 8.0)) * 128.0;
}

// The same as lightwork_mask_before for the distance and for a picture that is smaller than the screen: what lies between the
// four answers around the place, leaving out those of other surfaces. From one alone, each pixel of the picture would show
// as a square where it is larger than a block's texel, which is from some ten blocks away on. Nearer by, all of a texel
// asks for the same place and still gets one answer. at is where in the picture to look, in its pixels, a whole number in
// the middle of one.
//
// In the distance what none of the four knows is looked for among the twelve around those. The outline of a tree and the
// things narrower than a pixel of the picture are there in one frame and not in the next (LightworkJitter), and would show the
// answer of what is behind them every other time.
//
// found has the answer, how wide its blur is and how many frames' answers it is made of.
bool lightwork_mask_between(sampler2D picture, vec2 at, vec3 cameraRelative, float inFront, float facing, out vec3 found) {
    found = vec3(1.0, 0.0, 0.0);
    ivec2 size = textureSize(picture, 0);
    ivec2 first = ivec2(floor(at));
    vec2 part = at - vec2(first);

    // Along ground that is seen at a slant the next pixel of the picture lies blocks further away.
    float slack = 0.02 * inFront + 0.03 + lightwork_mask_blocks_to_a_pixel(inFront, float(size.y)) * min(lightwork_mask_slant(cameraRelative, facing), 50.0);
    float distant = lightwork_mask_distant(inFront);

    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 corner = ivec2(i & 1, i >> 1);
        vec4 other = texelFetch(picture, clamp(first + corner, ivec2(0), size - 1), 0);
        if (lightwork_mask_same_kind(facing, other.a, distant) && abs(other.b - inFront) < slack) {
            vec2 near = mix(1.0 - part, part, vec2(corner));
            sum += vec3(other.rg, lightwork_mask_count(other.a)) * near.x * near.y;
            total += near.x * near.y;
        }
    }
    vec4 around = vec4(0.0);
    for (int i = 0; i < 16 && total <= 0.01 && distant > 0.1; i++) {
        ivec2 corner = ivec2(i & 3, i >> 2) - 1;
        vec4 other = texelFetch(picture, clamp(first + corner, ivec2(0), size - 1), 0);
        if (lightwork_mask_same_kind(facing, other.a, distant) && abs(other.b - inFront) < slack) {
            vec2 near = max(2.0 - abs(vec2(corner) - part), 0.0);
            around += vec4(other.rg, lightwork_mask_count(other.a), 1.0) * near.x * near.y;
        }
    }
    if (around.a > 0.01) {
        sum = around.rgb;
        total = around.a;
    }
    found = total > 0.01 ? sum / total : found;
    return total > 0.01;
}

// The same for whoever only asks how much of the sun gets there.
bool lightwork_mask_kept(sampler2D picture, vec3 cameraRelative, float facing, out float lit) {
    lit = 1.0;
    vec2 onScreen;
    float inFront;
    if (!lightwork_mask_where(cameraRelative, onScreen, inFront)) {
        return false;
    }
    vec2 size = vec2(textureSize(picture, 0));
    bool isSmaller = size.x < LightworkScreen.x;
    if (isSmaller || lightwork_mask_averages(cameraRelative, inFront, facing, size.y) > 0.0) {
        // Each answer is for where the surface is seen with nothing drawn aside (post/shadow_mask.fsh), and that of a smaller
        // picture for a pixel of the screen half a pixel before the middle of the picture's own.
        vec2 at = (onScreen - LightworkJitter.zw + (isSmaller ? 0.5 : 0.0) * LightworkScreen.zw) * size - 0.5;
        vec3 found;
        bool isBetween = lightwork_mask_between(picture, at, cameraRelative, inFront, facing, found);
        lit = found.x;
        return isBetween;
    }
    vec4 kept;
    bool isKept = lightwork_mask_before(picture, cameraRelative, facing, kept);
    lit = isKept ? kept.r : 1.0;
    return isKept;
}

#endif
