package com.thenathe.lightwork.engine.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.GraphicsMemory;
import com.thenathe.lightwork.engine.profiler.Profiler;
import com.thenathe.lightwork.engine.profiler.RenderCounts;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GameRenderer.class)
abstract class FrameMixin {
    @WrapMethod(method = "render")
    private void lightwork$timeFrame(Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call();
            return;
        }
        long begun = RenderCounts.FRAME.begin();
        try {
            original.call();
        } finally {
            RenderCounts.FRAME.end(begun);
            GraphicsMemory.frameDone();
            Profiler.tick();
        }
    }
}
