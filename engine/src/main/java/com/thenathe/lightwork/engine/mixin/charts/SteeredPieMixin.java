package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartPlace;
import com.thenathe.lightwork.engine.charts.GamesChart;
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
    private ChartPlace.Panel lightwork$panel = new ChartPlace.Panel(0, 0, 0, 0);

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void lightwork$notePanel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color, Operation<Void> original) {
        original.call(graphics, left, top, right, bottom, color);
        lightwork$panel = new ChartPlace.Panel(left, top, right, bottom);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;profilerChart(Ljava/util/List;IIII)V"))
    private void lightwork$drawHighlight(GuiGraphicsExtractor graphics, List<ResultField> entries, int left, int top, int right, int bottom,
                                        Operation<Void> original) {
        original.call(graphics, entries, left, top, right, bottom);
        GamesChart.INSTANCE.drawn(graphics, entries, lightwork$panel, bottom);
    }

    @Override
    public @Nullable ProfileResults lightwork$results() {
        return profilerPieChartResults;
    }

    @Override
    public String lightwork$path() {
        return profilerTreePath;
    }

    @Override
    public void lightwork$goTo(String path) {
        profilerTreePath = path;
    }
}
