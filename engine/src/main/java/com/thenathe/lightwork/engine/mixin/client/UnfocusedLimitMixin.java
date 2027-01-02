package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.thenathe.lightwork.engine.client.FrameLimits;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FramerateLimitTracker.class)
abstract class UnfocusedLimitMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
    private int lightwork$limitWhileUnfocused(int limit) {
        return FrameLimits.whileUnfocused(minecraft, limit);
    }
}
