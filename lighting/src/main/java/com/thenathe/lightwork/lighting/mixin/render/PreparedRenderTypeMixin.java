package com.thenathe.lightwork.lighting.mixin.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.render.EntityFaceShading;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PreparedRenderType.class)
public class PreparedRenderTypeMixin {
    @ModifyVariable(
            method = "draw",
            at = @At("HEAD"),
            argsOnly = true
    )
    private RenderPipeline removeFaceShading(RenderPipeline pipeline) {
        return VulkanOnly.switchedOff() ? pipeline : EntityFaceShading.choose(pipeline);
    }
}
