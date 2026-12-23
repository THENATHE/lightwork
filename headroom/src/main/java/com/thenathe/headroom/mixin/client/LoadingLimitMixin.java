package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.thenathe.headroom.client.FrameLimits;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FramerateLimitTracker.class)
abstract class LoadingLimitMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
    private int headroom$limitWhileLoading(int limit) {
        return FrameLimits.whileLoading(minecraft, limit);
    }
}
