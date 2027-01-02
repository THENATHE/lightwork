package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.lightwork.engine.charts.ChartKeys;
import com.thenathe.lightwork.engine.charts.ChartRows;
import com.thenathe.lightwork.engine.charts.GpuChart;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyboardHandler.class)
abstract class GpuChartKeyMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private void debugFeedbackTranslated(String pattern) {
    }

    @ModifyReturnValue(method = "handleDebugKeys", at = @At("RETURN"))
    private boolean lightwork$toggleGpuChart(boolean isHandled, KeyEvent event) {
        if (isHandled || !ChartKeys.TOGGLE_GPU_CHART.matches(event)) {
            return isHandled;
        }
        if (ChartRows.GPU_BREAKDOWN.isActive()) {
            GpuChart.INSTANCE.toggle();
        } else {
            debugFeedbackTranslated("lightwork.engine.gpu_chart.off");
        }
        return true;
    }

    /** The digits are the game's chart's as long as that is shown. */
    @ModifyExpressionValue(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;showProfilerChart()Z"))
    private boolean lightwork$steerGpuChart(boolean isGamesChartShown, @Local(argsOnly = true) KeyEvent event) {
        if (!isGamesChartShown && !minecraft.options.keyDebugModifier.isDown() && GpuChart.INSTANCE.isShown()) {
            InputConstants.getKey(event).getNumericKeyValue().ifPresent(GpuChart.INSTANCE::press);
        }
        return isGamesChartShown;
    }
}
