package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartBars;
import java.util.Locale;
import net.minecraft.client.gui.components.debugchart.FpsDebugChart;
import net.minecraft.client.gui.components.debugchart.TpsDebugChart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The least, average and longest time above the charts. */
@Mixin({FpsDebugChart.class, TpsDebugChart.class})
abstract class ChartTimesMixin {
    @WrapOperation(method = "toDisplayString", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/util/Locale;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;"))
    private String lightwork$rememberTime(Locale locale, String format, Object[] millis, Operation<String> original) {
        return ChartBars.time((Integer) millis[0], () -> original.call(locale, format, millis));
    }
}
