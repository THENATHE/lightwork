package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.charts.ChartControls;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lines with the keys that steer the charts below the game's own help, while a chart is shown. */
@Mixin(DebugScreenOverlay.class)
abstract class ChartHelpMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;addToGroup(Lnet/minecraft/client/gui/components/debug/DebugGroup;Ljava/util/Collection;)V"))
    private void lightwork$addHelp(DebugScreenDisplayer displayer, DebugGroup group, Collection<String> lines, Operation<Void> original) {
        original.call(displayer, group, lines);
        List<String> help = ChartControls.help();
        if (!help.isEmpty()) {
            displayer.addToGroup(group, help);
        }
    }
}
