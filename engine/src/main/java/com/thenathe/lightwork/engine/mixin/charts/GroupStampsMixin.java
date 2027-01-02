package com.thenathe.lightwork.engine.mixin.charts;

import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.thenathe.lightwork.engine.charts.GpuStamps;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game names what it draws inside a pass, such as the layers of the terrain, for graphics debuggers. */
@Mixin(FrontendRenderPass.class)
abstract class GroupStampsMixin {
    @Inject(method = "pushDebugGroup", at = @At("RETURN"))
    private void lightwork$stampBegin(Supplier<String> label, CallbackInfo info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.beginGroup(label);
        }
    }

    @Inject(method = "popDebugGroup", at = @At("RETURN"))
    private void lightwork$stampEnd(CallbackInfo info) {
        if (GpuStamps.isRecording()) {
            GpuStamps.end();
        }
    }
}
