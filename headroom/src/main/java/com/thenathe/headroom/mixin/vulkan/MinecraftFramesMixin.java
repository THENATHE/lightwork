package com.thenathe.headroom.mixin.vulkan;

import com.thenathe.headroom.vulkan.OptionalFeatures;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFramesMixin {
    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void headroom$noteFirstFrames(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            OptionalFeatures.frameShown();
        }
    }
}
