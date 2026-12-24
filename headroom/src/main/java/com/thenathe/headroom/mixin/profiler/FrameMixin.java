package com.thenathe.headroom.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.client.GraphicsMemory;
import com.thenathe.headroom.profiler.Profiler;
import com.thenathe.headroom.profiler.RenderCounts;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GameRenderer.class)
abstract class FrameMixin {
    @WrapMethod(method = "render")
    private void headroom$timeFrame(Operation<Void> original) {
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
