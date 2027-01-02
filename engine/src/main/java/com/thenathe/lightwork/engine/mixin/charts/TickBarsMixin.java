package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartBars;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.TpsDebugChart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chart of the server's ticks splits each bar into what the tick was spent on. */
@Mixin(TpsDebugChart.class)
abstract class TickBarsMixin {
    @WrapOperation(method = "extractAdditionalSampleBars", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void lightwork$addBar(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
        if (!ChartBars.add(x0, y0, x1, y1, color)) {
            original.call(graphics, x0, y0, x1, y1, color);
        }
    }
}
