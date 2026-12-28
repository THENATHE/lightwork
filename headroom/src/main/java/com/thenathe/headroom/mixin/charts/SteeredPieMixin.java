package com.thenathe.headroom.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.charts.ChartPlace;
import com.thenathe.headroom.charts.GamesChart;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debugchart.ProfilerPieChart;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The highlight goes below the text of the entry that the arrow keys or the mouse picked. */
@Mixin(ProfilerPieChart.class)
abstract class SteeredPieMixin implements GamesChart.Inside {
    @Shadow
    private @Nullable ProfileResults profilerPieChartResults;
    @Shadow
    private String profilerTreePath;

    @Unique
    private ChartPlace.Panel headroom$panel = new ChartPlace.Panel(0, 0, 0, 0);

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void headroom$notePanel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color, Operation<Void> original) {
        original.call(graphics, left, top, right, bottom, color);
        headroom$panel = new ChartPlace.Panel(left, top, right, bottom);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;profilerChart(Ljava/util/List;IIII)V"))
    private void headroom$drawHighlight(GuiGraphicsExtractor graphics, List<ResultField> entries, int left, int top, int right, int bottom,
                                        Operation<Void> original) {
        original.call(graphics, entries, left, top, right, bottom);
        GamesChart.INSTANCE.drawn(graphics, entries, headroom$panel, bottom);
    }

    @Override
    public @Nullable ProfileResults headroom$results() {
        return profilerPieChartResults;
    }

    @Override
    public String headroom$path() {
        return profilerTreePath;
    }

    @Override
    public void headroom$goTo(String path) {
        profilerTreePath = path;
    }
}
