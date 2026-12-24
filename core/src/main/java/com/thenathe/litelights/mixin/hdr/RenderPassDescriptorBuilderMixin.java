package com.thenathe.litelights.mixin.hdr;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.hdr.FloatLayouts;
import com.thenathe.litelights.render.hdr.HdrOutput;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every pass's targets go through here, whoever opens it: the one place to fit its layout to the half-float picture. */
@Mixin(RenderPassDescriptor.Builder.class)
abstract class RenderPassDescriptorBuilderMixin {
    @Shadow
    @Final
    @Mutable
    private RenderPassLayout layout;

    @Shadow
    @Final
    private List<RenderPassDescriptor.Attachment> attachments;

    @Inject(method = "withAttachment(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor$Attachment;)V", at = @At("HEAD"))
    private void litelights$fitToPicture(RenderPassDescriptor.Attachment attachment, CallbackInfo callback) {
        if (VulkanOnly.switchedOff() || !HdrOutput.halfFloats()) {
            return;
        }
        layout = FloatLayouts.fitting(layout, attachments.size(), attachment.textureView().texture().getFormat());
    }
}
