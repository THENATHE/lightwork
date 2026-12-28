#version 460
#extension GL_ARB_separate_shader_objects : require
#ifdef LITE_TRACED_SUN
#extension GL_EXT_ray_query : require
#extension GL_EXT_buffer_reference : require
#extension GL_EXT_buffer_reference_uvec2 : require
#endif

#include <litelights:frame.glsl>
#include <litelights:depth_surface.glsl>
#include <litelights:shadow_mask.glsl>
#ifdef LITE_TRACED_SUN
// With ray traced shadows and Grid rays first, a hardware ray says what a mob's shadow is shaped like.
#include <litelights:shadow.glsl>
#endif

// The sun's and the moon's shadow rays once the level is drawn (shadow_mask.glsl): the ray of every pixel's surface,
// or what the frame before found for the same place.
//
// With Sun shadow resolution on Half or Quarter the picture is smaller than the screen, and a pixel of it answers for the
// surface of one of the pixels it covers. Everything that reads it goes by where a place is on screen and which surface
// was seen there, so nothing else has to know. A flat side asks for the middle of its texel, here and where the
// picture is read, and all of a texel gets one answer whatever the size of the picture.

uniform sampler2D DepthSampler;
uniform sampler2D BeforeSampler;

layout(push_constant) uniform ShadowMask {
    // x which squares of the screen send new rays in this frame, y how many frames it takes until all have, and
    // z how many pixels wide a square is. With x below 0 there is no frame before and every pixel sends its ray.
    ivec4 Turn;
    // For Soften shadow edges on Blur. x how wide the blur is everywhere, in blocks, y how much it grows for each block
    // between a shadow and what casts it, z the most it gets in blocks and w in pixels. All 0 without the blur.
    vec4 Blur;
    // x how many pixels a block is wide one block in front of the camera
    vec4 Screen;
    // Where a block has changed since every square last sent its rays: xyz the middle of those blocks, relative to
    // the corner of the camera's block, and w how far around it they lie. Below 0 where none has.
    vec4 Changed;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Whether a ray from a place towards the light passes the blocks that have changed, so that what it found before
// may no longer be true.
bool passesAChange(vec3 origin) {
    if (Changed.w < 0.0) {
        return false;
    }
    vec3 to = Changed.xyz - origin;
    float along = dot(to, LiteShadowLightDirection.xyz);
    vec3 beside = to - LiteShadowLightDirection.xyz * along;
    return along > -Changed.w && dot(beside, beside) < Changed.w * Changed.w;
}

void main() {
    // The middle of a pixel of the screen. On Half and Quarter the middle of a pixel here is a corner between four.
    vec2 onScreen = (floor(texCoord * LiteScreen.xy - 0.25) + 0.5) * LiteScreen.zw;
    float depth = texture(DepthSampler, onScreen).r;
    // reversed depth: nothing was drawn here but the sky
    if (depth <= 0.0) {
        fragColor = vec4(1.0, 0.0, 0.0, 0.0);
        return;
    }
    vec3 position = lite_drawn_position(onScreen, depth);
    LiteDepthSurface surface = lite_surface_at(DepthSampler, onScreen, position);
    vec3 normal = surface.normal;
    float facing = lite_mask_facing(normal);
    float inFront = (LiteViewProjection * vec4(position, 1.0)).w;

    // Squares take turns, so that neighbours do the same thing: a pixel that sends no ray only saves its time where
    // those around it send none either.
    ivec2 square = ivec2(gl_FragCoord.xy) / Turn.z;
    // A plant's blades are narrower than a pixel from a few blocks away and shade one another, so the answer a pixel
    // aside is another one. Kept for a few frames it would change whenever its square's turn comes, which shows as
    // a flicker where TAA or FSR 3 moves the picture a part of a pixel in every frame: such surfaces always ask anew.
    bool isDue = Turn.x < 0 || (square.x + square.y * 2) % Turn.y == Turn.x || !surface.isFlat;
    vec4 kept = vec4(1.0, 0.0, 0.0, 0.0);
    bool isKept = !isDue && lite_mask_before(BeforeSampler, position, facing, kept);

    vec3 start = surface.place;
    bool meetsMovers = lite_grid_sun_meets_movers(start + normal * GRID_LIFT);
    // The depth doesn't say what was drawn. Near a mob, a surface with no block behind it is the mob itself or
    // something else that moves, which the boxes of its own figure don't shade (lite_gridOnMover).
    lite_gridOnMover = meetsMovers && lite_block_at(start - normal * 0.02) >= GRID_FIRST_CLEAR;
    // Locked to texels, every pixel of a texel asks for the texel's middle, as the surfaces themselves do. Those are
    // the texels of blocks, which stay where they are: on a mob that walks through them, the edge of every shadow
    // would jump from one to the next.
    if (lite_locked(LITE_LOCK_SHADOWS) && surface.isFlat && !lite_gridOnMover) {
        start = lite_texel_centre(start, normal, 16.0);
    }
    // From the side that is seen, as the surface's own ray starts (lite_grid_sun): what is turned away from the light
    // and seen from behind only reads the answer where light gets through it (leaves, glass, water).
    vec3 origin = start + normal * GRID_LIFT;

    // Where a mob's shadow may fall, the answer is new in every frame, and so it is where a block has changed.
    vec2 found = kept.rg;
    if (!isKept || meetsMovers || passesAChange(origin)) {
        float reached;
#ifdef LITE_TRACED_SUN
        found.x = sunPastMobs(origin, reached);
#else
        found.x = lite_grid_sun_reaching(origin, reached);
#endif
        // The blur is as wide as the way from a shadow to what casts it makes it, and never narrower than Blur.x.
        float blocks = max(Blur.x, min(reached * Blur.y, Blur.z));
        found.y = min(blocks * Screen.x / max(inFront, 0.05), Blur.w);
    }
    fragColor = vec4(found, inFront, facing);
}
