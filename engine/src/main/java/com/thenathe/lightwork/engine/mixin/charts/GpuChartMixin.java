package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartKeys;
import com.thenathe.lightwork.engine.charts.ChartRows;
import com.thenathe.lightwork.engine.charts.GpuChart;
import java.util.Collection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debugchart.ProfilerPieChart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The graphics card's chart is drawn beside the game's own, clear of the charts below them. */
@Mixin(DebugScreenOverlay.class)
abstract class GpuChartMixin {
    @Shadow
    @Final
    private Font font;

    @Unique
    private int lightwork$bottomOffset;

    @Shadow
    public abstract boolean showProfilerChart();

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debugchart/ProfilerPieChart;setBottomOffset(I)V"))
    private void lightwork$noteOffset(ProfilerPieChart chart, int bottomOffset, Operation<Void> original) {
        lightwork$bottomOffset = bottomOffset;
        original.call(chart, bottomOffset);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debugchart/ProfilerPieChart;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void lightwork$drawGpuChart(ProfilerPieChart chart, GuiGraphicsExtractor graphics, int screenWidth, int screenHeight, Operation<Void> original) {
        original.call(chart, graphics, screenWidth, screenHeight);
        if (GpuChart.INSTANCE.isShown()) {
            GpuChart.INSTANCE.extract(graphics, font, screenWidth, screenHeight, lightwork$bottomOffset, showProfilerChart());
        }
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;addToGroup(Lnet/minecraft/client/gui/components/debug/DebugGroup;Ljava/util/Collection;)V"))
    private void lightwork$nameKey(DebugScreenDisplayer displayer, DebugGroup group, Collection<String> lines, Operation<Void> original) {
        original.call(displayer, group, lines);
        if (ChartRows.GPU_BREAKDOWN.isActive()) {
            displayer.addToGroup(group, ChartKeys.gpuChartHelp());
        }
    }
}
