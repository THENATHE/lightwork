package com.thenathe.lightwork.mixin.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.pipeline.PipelineVariants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records every pipeline so derived variants can be made from its compiled form. Here rather than in
 * the builder, because the lighting module makes its versions of the game's entity pipelines without one: unrecorded,
 * they had no shadow-caster variant, and creatures drawn with them had no shadow in the sun.
 */
@Mixin(RenderPipeline.class)
abstract class RenderPipelineMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void lightwork$register(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            PipelineVariants.register((RenderPipeline) (Object) this);
        }
    }
}
