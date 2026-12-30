package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.headroom.client.WorldOpening;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Both the loading screen and what tells the server that the player is there ask this. */
@Mixin(LevelLoadTracker.class)
abstract class LevelLoadTrackerMixin {
    @ModifyReturnValue(method = "isLevelReady", at = @At("RETURN"))
    private boolean headroom$waitForThePicture(boolean isReady) {
        return isReady && (VulkanOnly.switchedOff() || WorldOpening.mayOpen());
    }
}
