package com.thenathe.lightwork.engine.mixin.charts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.charts.GpuStamps;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** All commands of a frame are handed to the graphics card at once, here. */
@Mixin(Minecraft.class)
abstract class FrameStampsMixin {
    @WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"))
    private void lightwork$stampFrame(CommandEncoder encoder, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(encoder);
            return;
        }
        GpuStamps.frameEnds();
        original.call(encoder);
        GpuStamps.frameBegins();
    }
}
