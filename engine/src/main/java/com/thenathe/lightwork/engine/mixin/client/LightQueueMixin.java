package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.LightBudget;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class LightQueueMixin {
    @Shadow
    @Final
    private Deque<Runnable> lightUpdateQueue;

    /** The game works out how many to take from this number, and takes all of them from 1,000 on. */
    @ModifyExpressionValue(method = "pollLightUpdates", at = @At(value = "INVOKE", target = "Ljava/util/Deque;size()I"))
    private int lightwork$takeFewer(int size) {
        return VulkanOnly.switchedOff() ? size : LightBudget.limit(size);
    }
}
