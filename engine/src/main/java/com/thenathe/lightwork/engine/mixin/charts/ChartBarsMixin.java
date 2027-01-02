package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartBars;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.AbstractDebugChart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The bars are all drawn between a chart's background and its first line. */
@Mixin(AbstractDebugChart.class)
abstract class ChartBarsMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void lightwork$collectBars(CallbackInfo info) {
        ChartBars.begin();
    }

    @WrapOperation(method = "extractMainSampleBar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void lightwork$addBar(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
        if (!ChartBars.add(x0, y0, x1, y1, color)) {
            original.call(graphics, x0, y0, x1, y1, color);
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;horizontalLine(IIII)V"))
    private void lightwork$drawBars(GuiGraphicsExtractor graphics, int left, int width, int bottom, CallbackInfo info) {
        ChartBars.end(graphics);
    }
}
