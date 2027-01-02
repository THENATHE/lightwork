package com.thenathe.lightwork.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.upscale.WorldScale;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The render scale's seam (render.feature.upscale.WorldScale): while the world draws at the render
 * size, everything that asks GameRenderer for its main target gets the render-size one. GameRenderer
 * itself reads its field, so the hand, the screen overlays and the HUD keep the window's target.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererScaleMixin {
    @ModifyReturnValue(method = "mainRenderTarget", at = @At("RETURN"))
    private RenderTarget lightwork$renderScaleTarget(RenderTarget original) {
        if (VulkanOnly.switchedOff()) {
            return original;
        }
        return WorldScale.mainTarget(original);
    }
}
