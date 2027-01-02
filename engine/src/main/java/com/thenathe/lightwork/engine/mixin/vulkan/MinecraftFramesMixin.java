package com.thenathe.lightwork.engine.mixin.vulkan;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFramesMixin {
    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void lightwork$noteFirstFrames(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            SafeStart.frameShown();
        }
    }
}
