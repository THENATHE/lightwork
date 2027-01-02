package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.thenathe.lightwork.engine.charts.DebugPicture;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's own drawing of text and rectangles, onto the picture of the debug screen while that is made. */
@Mixin(GuiRenderer.class)
abstract class PictureTargetMixin {
    @ModifyExpressionValue(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private RenderTarget lightwork$drawOntoPicture(RenderTarget screen) {
        return DebugPicture.targetOr(screen);
    }
}
