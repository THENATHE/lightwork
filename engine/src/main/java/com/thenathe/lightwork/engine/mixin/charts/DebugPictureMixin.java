package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.DebugPicture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debugchart.FpsDebugChart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The debug screen from a picture of it, but for the chart that has something new in every frame. */
@Mixin(DebugScreenOverlay.class)
abstract class DebugPictureMixin {
    @WrapMethod(method = "extractRenderState")
    private void lightwork$showPicture(GuiGraphicsExtractor graphics, Operation<Void> original) {
        DebugPicture.show(graphics, original::call);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debugchart/FpsDebugChart;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;III)V"))
    private void lightwork$keepLive(FpsDebugChart chart, GuiGraphicsExtractor graphics, int left, int width, int bottom, Operation<Void> original) {
        if (!DebugPicture.keepsLive(chart, graphics, left, width, bottom)) {
            original.call(chart, graphics, left, width, bottom);
        }
    }
}
