#ifndef LIGHTWORK_HAND_ALPHA_GLSL
#define LIGHTWORK_HAND_ALPHA_GLSL

#include <lightwork:frame.glsl>

// The hand is drawn over the finished level, whose alpha still holds bloom's emissive marks
// (emissive.glsl), and its opaque draws write full alpha so a held item never carries a mark from
// what lies behind it (or a low texture alpha of its own) into the bloom. Opaque draws are those of
// pipelines that don't blend, which are built with LIGHTWORK_OPAQUE_OUTPUT
// (mixin.render.RenderPipelineBuilderMixin); nothing reads their alpha but bloom.
void lightwork_hand_alpha(inout vec4 color) {
    #ifdef LIGHTWORK_OPAQUE_OUTPUT
    if (LightworkFlags.z == LIGHTWORK_PASS_HAND) {
        color.a = 1.0;
    }
    #endif
}

#endif
