#version 460
#extension GL_ARB_separate_shader_objects : require
#ifdef LIGHTWORK_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <lightwork:frame.glsl>
#include <lightwork:depth_surface.glsl>
#include <lightwork:shadow_mask.glsl>
#ifdef LIGHTWORK_TRACED_SUN
// With ray traced shadows and Grid rays first, a hardware ray says what a mob's shadow is shaped like.
#include <lightwork:shadow.glsl>
#endif

// The sun's and the moon's shadow rays once the level is drawn (shadow_mask.glsl): the ray of every pixel's surface,
// or what the frame before found for the same place.
//
// With Sun shadow resolution on Half or Quarter the picture is smaller than the screen, and a pixel of it answers for the
// surface of one of the pixels it covers. Everything that reads it goes by where a place is on screen and which surface
// was seen there, so nothing else has to know. A flat side asks for the middle of its texel, here and where the
// picture is read, and all of a texel gets one answer whatever the size of the picture.
//
// Where the picture goes by the window's size (Shadow resolution follows the window), one of its pixels covers 1.6 or 2.7
// of the screen's, and its middle lies somewhere within one of these. With LIGHTWORK_UNEVEN_PICTURE it then answers for that very
// place, on the side that the nearest pixel shows. Without, nothing of this is compiled in.

uniform sampler2D DepthSampler;
uniform sampler2D BeforeSampler;

// as many as render.gridrays.RecentChanges has room for
const int CHANGES = 4;

layout(push_constant) uniform ShadowMask {
    // x which squares of the screen send new rays in this frame, y how many frames it takes until all have, and
    // z how many pixels wide a square is, and w counts the rays that a pixel has sent (acrossPixel). With x below 0 there is no frame before and every pixel sends its ray.
    ivec4 Turn;
    // For Soften shadow edges on Blur. x how wide the blur is everywhere, in blocks, y how much it grows for each block
    // between a shadow and what casts it, z the most it gets in blocks and w in pixels. All 0 without the blur.
    vec4 Blur;
    // x how many pixels a block is wide one block in front of the camera, yz how many pixels of the screen lie side by
    // side in one of the picture, across and down. Both are 1, 2 or 4 unless LIGHTWORK_UNEVEN_PICTURE is there.
    vec4 Screen;
    // Where blocks have changed since every square last sent its rays: xyz the middle of some of them, relative to
    // the corner of the camera's block, and w how far around it they lie. Below 0 where none has.
    vec4 Changed[CHANGES];
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Whether a ray from a place towards the light passes blocks that have changed, so that what it found before
// may no longer be true.
bool passesAChange(vec3 origin) {
    for (int i = 0; i < CHANGES; i++) {
        vec3 to = Changed[i].xyz - origin;
        float along = dot(to, LightworkShadowLightDirection.xyz);
        vec3 beside = to - LightworkShadowLightDirection.xyz * along;
        if (along > -Changed[i].w && dot(beside, beside) < Changed[i].w * abs(Changed[i].w)) {
            return true;
        }
    }
    return false;
}

// Where a side that faces along an axis is seen at another place on screen, as the way there from a place on it.
vec3 alongSide(vec2 onScreen, vec3 position, int axis) {
    vec3 near = lightwork_position_from_depth(onScreen, 1.0);
    vec3 sight = lightwork_view_direction(onScreen);
    // seen edge on it could be anywhere
    return abs(sight[axis]) > 0.01 ? near + sight * ((position[axis] - near[axis]) / sight[axis]) - position : vec3(0.0);
}

// From where in a pixel of the picture its next ray goes, in parts of the pixel from its middle. There are sixteen places,
// each at another height and as far across as no other, and one is far from the next. Neighbours are at different ones.
vec2 acrossPixel() {
    int turn = (Turn.w * 7 + int(gl_FragCoord.x) * 5 + int(gl_FragCoord.y) * 3) & 15;
    return (vec2(turn, bitfieldReverse(uint(turn)) >> 28) + 0.5) / 16.0 - 0.5;
}

void main() {
    // The middle of a pixel of the screen. On Half and Quarter the middle of a pixel here is a corner between four.
    vec2 onScreen = (floor(texCoord * LightworkScreen.xy - 0.25) + 0.5) * LightworkScreen.zw;
    // the place this pixel answers for
    vec2 middle = onScreen;
#ifdef LIGHTWORK_UNEVEN_PICTURE
    middle = texCoord - 0.5 * LightworkScreen.zw;
    onScreen = (floor(middle * LightworkScreen.xy) + 0.5) * LightworkScreen.zw;
#endif
    float depth = texture(DepthSampler, onScreen).r;
    // reversed depth: nothing was drawn here but the sky
    if (depth <= 0.0) {
        fragColor = vec4(1.0, 0.0, 0.0, 0.0);
        return;
    }
    vec3 position = lightwork_drawn_position(onScreen, depth);
    LightworkDepthSurface surface = lightwork_surface_at(DepthSampler, onScreen, position);
    vec3 normal = surface.normal;
    float facing = lightwork_mask_facing(normal);
    bool isSmaller = Screen.y > 1.0;
    int axis = lightwork_mask_axis(facing);
    float inFront = (LightworkViewProjection * vec4(position, 1.0)).w;
    // How much of the pixel its rays go to, one after another. Where that is any at all the answer is soon what they found
    // together, or a single ray would still show in it.
    float averages = lightwork_mask_averages(position, inFront, facing, float(textureSize(BeforeSampler, 0).y));
    if (surface.isFlat && (isSmaller || averages > 0.0)) {
        // TAA and FSR 3 draw the level a part of a pixel aside in every frame, and each pixel shows a place a little
        // further along its surface. Here a whole square of pixels would go light and dark with it.
        vec3 aside = alongSide(middle, position, axis);
        surface.place += aside;
        position += aside;
#ifdef LIGHTWORK_UNEVEN_PICTURE
        middle = aside == vec3(0.0) ? onScreen : middle;
#endif
        inFront = (LightworkViewProjection * vec4(position, 1.0)).w;
    }

    // Squares take turns, so that neighbours do the same thing: a pixel that sends no ray only saves its time where
    // those around it send none either.
    ivec2 square = ivec2(gl_FragCoord.xy) / Turn.z;
    // A plant's blades are narrower than a pixel from a few blocks away and shade one another, so the answer a pixel
    // aside is another one. Kept for a few frames it would change whenever its square's turn comes, which shows as
    // a flicker where TAA or FSR 3 moves the picture a part of a pixel in every frame: such surfaces ask anew until they
    // are so far away that the answers of many frames are put together.
    bool isDue = Turn.x < 0 || (square.x + square.y * 2) % Turn.y == Turn.x || !surface.isFlat && averages <= 0.0;
    vec4 kept = vec4(1.0, 0.0, 0.0, 0.0);
    bool isKept = false;
    // of how many rays the answer before is
    float count = 0.0;
    // how far the place has moved on screen since the last frame, in pixels of the picture
    vec2 moved = vec2(0.0);
    if (Turn.x >= 0 && (isSmaller ? !isDue || averages > 0.0 : averages > 0.0)) {
        // From there and not from where it is now: the pixels of the two only fit together where one is a whole number of
        // times as large as the other, and a small error made again in every frame would blur the answer more and more.
        vec2 was;
        float wasInFront;
        if (lightwork_mask_where(position, was, wasInFront)) {
            moved = was - LightworkJitter.zw - (surface.isFlat ? middle : onScreen - LightworkJitter.xy);
            moved *= LightworkScreen.xy / Screen.yz;
            vec3 before;
            isKept = lightwork_mask_between(BeforeSampler, gl_FragCoord.xy - 0.5 + moved, position, wasInFront, facing, before);
            kept.rg = before.xy;
            count = before.z;
        }
    } else if (!isDue) {
        isKept = lightwork_mask_before(BeforeSampler, position, facing, kept);
    }

    vec3 start = surface.place;
    if (isDue && averages > 0.0 && surface.isFlat) {
        vec2 other = middle + acrossPixel() * averages * Screen.yz * LightworkScreen.zw;
        vec2 pixel = (floor(other * LightworkScreen.xy) + 0.5) * LightworkScreen.zw;
        vec3 beside = lightwork_drawn_position(pixel, texture(DepthSampler, pixel).r);
        // only where that pixel shows the same side, and never from within what stands on it
        vec3 there = start + alongSide(other, position, axis);
        if (abs(beside[axis] - position[axis]) < 0.01 + 0.0005 * inFront && lightwork_block_at(there + normal * 0.02) != GRID_BLOCK_SOLID) {
            start = there;
        }
    }
    bool meetsMovers = lightwork_grid_sun_meets_movers(start + normal * GRID_LIFT);
    // The depth doesn't say what was drawn. Near a mob, a surface with no block behind it is the mob itself or
    // something else that moves, which the boxes of its own figure don't shade (lightwork_gridOnMover).
    lightwork_gridOnMover = meetsMovers && lightwork_block_at(start - normal * 0.02) >= GRID_FIRST_CLEAR;
    // Locked to texels, every pixel of a texel asks for the texel's middle, as the surfaces themselves do. Those are
    // the texels of blocks, which stay where they are: on a mob that walks through them, the edge of every shadow
    // would jump from one to the next.
    if (lightwork_locked(LIGHTWORK_LOCK_SHADOWS) && surface.isFlat && !lightwork_gridOnMover) {
        start = lightwork_texel_centre(start, normal, 16.0);
    }
    // From the side that is seen, as the surface's own ray starts (lightwork_grid_sun): what is turned away from the light
    // and seen from behind only reads the answer where light gets through it (leaves, glass, water).
    vec3 origin = start + normal * GRID_LIFT;

    // Where a mob's shadow may fall, the answer is new in every frame, and so it is where a block has changed. One
    // that is made of many rays follows within a few frames instead, as a single ray would show again until it has others.
    vec2 found = kept.rg;
    bool mayBeOld = lightwork_gridOnMover || meetsMovers && lightwork_grid_sun_passes_movers(origin, LightworkShadowLightDirection.xyz) || passesAChange(origin);
    bool isNew = !isKept || lightwork_gridOnMover || mayBeOld && averages <= 0.0;
    if (isDue || isNew || mayBeOld) {
        float reached;
#ifdef LIGHTWORK_TRACED_SUN
        found.x = sunPastMobs(origin, reached);
#else
        found.x = lightwork_grid_sun_reaching(origin, reached);
#endif
        // The blur is as wide as the way from a shadow to what casts it makes it, and never narrower than Blur.x.
        float blocks = max(Blur.x, min(reached * Blur.y, Blur.z));
        found.y = min(blocks * Screen.x / max(inFront, 0.05), Blur.w);
        if (isNew) {
            count = 1.0;
        } else {
            // With the camera still these are two rounds of the sixteen places, so that no single ray shows. While it moves they are
            // fewer, as what lies between four answers blurs a little every time.
            float most = mix(32.0, 4.0 + 4.0 / float(Turn.y), min(length(moved) * 8.0, 1.0));
            count = min(count + 1.0, mayBeOld ? min(most, 4.0) : most);
            found = mix(found, kept.rg, min(averages * 4.0, 1.0) * (1.0 - 1.0 / count));
        }
    }
    fragColor = vec4(found, inFront, lightwork_mask_with_count(facing, count));
}
